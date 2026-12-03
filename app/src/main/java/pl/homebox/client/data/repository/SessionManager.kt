// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.repository

import pl.homebox.client.util.str
import pl.homebox.client.R
import dagger.Lazy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import pl.homebox.client.data.local.SecureSessionStore
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.local.StoredSession
import pl.homebox.client.data.offline.OfflineStore
import pl.homebox.client.data.remote.HomeBoxApi
import pl.homebox.client.data.remote.dto.LoginRequestDto
import pl.homebox.client.data.remote.dto.TokenResponseDto
import pl.homebox.client.di.ApplicationScope
import java.io.IOException
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SessionState {
    data object Loading : SessionState
    data class LoggedOut(val message: String? = null) : SessionState
    data class LoggedIn(val username: String, val apiKey: Boolean = false) : SessionState
}

/**
 * Pilnuje sesji użytkownika:
 *  - logowanie i zapis tokena (zaszyfrowanego),
 *  - automatyczne odnowienie tokena, gdy zbliża się jego wygaśnięcie,
 *  - ponowne zalogowanie po błędzie 401 (jeśli hasło jest zapamiętane),
 *  - wylogowanie.
 */
@Singleton
class SessionManager @Inject constructor(
    private val store: SecureSessionStore,
    private val settings: SettingsRepository,
    private val api: Lazy<HomeBoxApi>,
    private val offlineStore: Lazy<OfflineStore>,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    @Volatile
    private var session: StoredSession? = null

    private val refreshMutex = Mutex()
    private val reauthLock = Any()

    /** Aktualny token z przedrostkiem "Bearer " (lub null, gdy niezalogowany). */
    val currentToken: String? get() = session?.token

    init {
        scope.launch {
            val stored = store.loadSession()
            session = stored
            _state.value = if (stored != null) SessionState.LoggedIn(stored.username, stored.apiKey) else SessionState.LoggedOut()
            if (stored != null) refreshIfNeeded()
        }
    }

    /** Logowanie z ekranu logowania. Rzuca wyjątek (HttpException 401 = złe dane). */
    suspend fun login(username: String, password: String, rememberPassword: Boolean) {
        val user = username.trim()
        val response = api.get().login(LoginRequestDto(user, password, stayLoggedIn = true))
        // Inne konto niż poprzednio (np. po wygaśnięciu sesji albo „Wyloguj wszędzie”): wybrana kolekcja
        // i kopia offline należą do poprzedniego konta – zaczynamy od kolekcji domyślnej nowego.
        val previous = settings.lastUsername.first()
        if (previous != null && !previous.equals(user, ignoreCase = true)) forgetAccountData()
        saveLoggedIn(response, user)
        if (rememberPassword) store.savePassword(password) else store.clearPassword()
        settings.setRememberPassword(rememberPassword)
        settings.setLastUsername(user)
        settings.setLastLoginApiKey(false)
    }

    /**
     * Logowanie kluczem API (utworzonym na stronie HomeBoxa albo w Administracji → Konto).
     * Klucz sprawdzamy zapytaniem o konto; 401 = zły lub wygasły klucz (HttpException).
     */
    suspend fun loginWithApiKey(rawKey: String) {
        val key = normalizeApiKey(rawKey)
        val user = api.get().selfWith("Bearer $key").item.email.trim()
        val previous = settings.lastUsername.first()
        if (previous != null && !previous.equals(user, ignoreCase = true)) forgetAccountData()
        val newSession = StoredSession(token = "Bearer $key", expiresAt = null, attachmentToken = null, username = user, apiKey = true)
        store.clearPassword()
        store.saveSession(newSession)
        session = newSession
        settings.setLastUsername(user)
        settings.setLastLoginApiKey(true)
        _state.value = SessionState.LoggedIn(user, apiKey = true)
    }

    /**
     * Odnawia token, gdy do wygaśnięcia zostało mniej niż [REFRESH_THRESHOLD].
     * Z zapamiętanym hasłem logujemy się ponownie (token na 28 dni),
     * bez hasła używamy /users/refresh (serwer daje wtedy token na ok. 7 dni).
     */
    suspend fun refreshIfNeeded() = refreshMutex.withLock {
        val current = session ?: return@withLock
        if (current.apiKey) return@withLock
        val expiresAt = current.expiresAt ?: return@withLock
        if (Duration.between(Instant.now(), expiresAt) > REFRESH_THRESHOLD) return@withLock
        runCatching {
            val creds = store.loadCredentials()
            if (creds != null && settings.rememberPassword.first()) {
                val response = api.get().login(LoginRequestDto(creds.username, creds.password, true))
                saveLoggedIn(response, creds.username)
            } else {
                val r = api.get().refresh()
                saveLoggedIn(TokenResponseDto(r.raw, r.expiresAt, r.attachmentToken), current.username)
            }
        }
        // Błąd (np. brak sieci) ignorujemy – spróbujemy przy następnym uruchomieniu,
        // a w razie 401 zadziała TokenAuthenticator.
    }

    /**
     * Wywoływane przez [pl.homebox.client.data.remote.TokenAuthenticator] na wątku OkHttp
     * po odpowiedzi 401. Zwraca nowy token albo null (wtedy zapytanie kończy się błędem).
     */
    fun reauthenticateBlocking(failedToken: String?): String? = synchronized(reauthLock) {
        val current = session?.token
        // Brak sesji (np. sprawdzanie klucza API na ekranie logowania) – nie ma czego odnawiać.
        if (current == null) return null
        // Inny wątek właśnie odnowił token – użyj go.
        if (current != failedToken) return current
        // Klucza API nie da się odnowić – wygasł albo został usunięty.
        if (session?.apiKey == true) {
            expire(str(R.string.error_api_key_expired))
            return null
        }

        val (creds, remember) = runBlocking { store.loadCredentials() to settings.rememberPassword.first() }
        if (creds == null || !remember) {
            expire()
            return null
        }
        try {
            val response = api.get().loginCall(LoginRequestDto(creds.username, creds.password, true)).execute()
            if (response.isSuccessful) {
                val body = response.body() ?: return null
                runBlocking { saveLoggedIn(body, creds.username) }
                return session?.token
            }
            if (response.code() == 401) {
                // Hasło zmieniono na serwerze – trzeba zalogować się ręcznie.
                expire()
            }
            null
        } catch (_: IOException) {
            // Brak sieci – nie wylogowujemy, użytkownik zobaczy błąd połączenia.
            null
        }
    }

    // ------------------------------------------------------------------ administracja

    /**
     * Ponowne potwierdzenie hasłem (wejście do Administracji). Sprawdza hasło logowaniem
     * na serwerze – przy okazji sesja dostaje świeży token. Zwraca false przy złym haśle;
     * brak połączenia rzuca wyjątek.
     */
    suspend fun verifyPassword(password: String): Boolean {
        val current = session ?: return false
        val user = current.username
        if (current.apiKey) {
            // Sesja z kluczem: wystarczy ten sam klucz (konta bez hasła, np. SSO) albo hasło konta.
            // Hasło sprawdzamy logowaniem, ale nie podmieniamy klucza na token sesji.
            if (password.isNotBlank() && "Bearer ${normalizeApiKey(password)}" == current.token) return true
            return try {
                api.get().login(LoginRequestDto(user, password, stayLoggedIn = false))
                true
            } catch (e: retrofit2.HttpException) {
                if (e.code() == 401 || e.code() == 403) false else throw e
            }
        }
        return try {
            val response = api.get().login(LoginRequestDto(user, password, stayLoggedIn = true))
            saveLoggedIn(response, user)
            true
        } catch (e: retrofit2.HttpException) {
            if (e.code() == 401 || e.code() == 403) false else throw e
        }
    }

    /** Zmieniono e-mail konta – to on jest loginem, więc zapamiętujemy nowy. */
    suspend fun onEmailChanged(newEmail: String) {
        val current = session ?: return
        val updated = current.copy(username = newEmail)
        store.saveSession(updated)
        session = updated
        settings.setLastUsername(newEmail)
        _state.value = SessionState.LoggedIn(newEmail, updated.apiKey)
    }

    /** Zmieniono hasło – zapamiętane hasło (do automatycznego logowania) też trzeba podmienić. */
    suspend fun onPasswordChanged(newPassword: String) {
        if (settings.rememberPassword.first() && store.loadCredentials() != null) store.savePassword(newPassword)
    }

    /**
     * Po „Wyloguj ze wszystkich urządzeń” nasz token też przestał działać.
     * Z zapamiętanym hasłem logujemy się od razu ponownie, bez niego – ekran logowania.
     */
    suspend fun afterLogoutEverywhere() {
        // Klucze API nie są sesjami – serwer ich nie unieważnia, więc zostajemy zalogowani.
        if (session?.apiKey == true) return
        val creds = store.loadCredentials()
        if (creds != null && settings.rememberPassword.first()) {
            runCatching {
                saveLoggedIn(api.get().login(LoginRequestDto(creds.username, creds.password, stayLoggedIn = true)), creds.username)
            }.onSuccess { return }
        }
        session = null
        store.clearAll()
        forgetAccountData()
        _state.value = SessionState.LoggedOut(str(R.string.session_logged_out_everywhere))
    }

    /** Konto usunięte na serwerze – czyścimy wszystko w telefonie. */
    suspend fun onAccountDeleted() {
        session = null
        store.clearAll()
        forgetAccountData()
        _state.value = SessionState.LoggedOut(str(R.string.session_account_deleted))
    }

    suspend fun logout() {
        // Klucza API nie da się „wylogować” (serwer zwraca 400) – usuwa się go na stronie lub w Administracji.
        if (session?.apiKey != true) withTimeoutOrNull(3_000) { runCatching { api.get().logout() } }
        store.clearAll()
        settings.setActiveCollection(null)
        // Kopia danych i niewysłane zmiany należą do tego konta – usuwamy je z telefonu.
        runCatching { offlineStore.get().clearAll() }
        session = null
        _state.value = SessionState.LoggedOut()
    }

    /** Wyłączenie „Zapamiętaj hasło” w ustawieniach – od razu kasuje zapisane hasło. */
    suspend fun setRememberPassword(enabled: Boolean) {
        settings.setRememberPassword(enabled)
        if (!enabled) store.clearPassword()
    }

    /** Wybrana kolekcja i kopia offline konta – do usunięcia, gdy konto się zmienia albo znika. */
    private suspend fun forgetAccountData() {
        settings.setActiveCollection(null)
        runCatching { offlineStore.get().clearAll() }
    }

    private fun expire(message: String = str(R.string.error_session_expired)) {
        session = null
        runBlocking { store.clearAll() }
        _state.value = SessionState.LoggedOut(message)
    }

    private suspend fun saveLoggedIn(response: TokenResponseDto, username: String) {
        val token = response.token.trim().let { if (it.startsWith("Bearer ", ignoreCase = true)) it else "Bearer $it" }
        val newSession = StoredSession(
            token = token,
            expiresAt = response.expiresAt?.let { runCatching { Instant.parse(it) }.getOrNull() },
            attachmentToken = response.attachmentToken,
            username = username,
        )
        store.saveSession(newSession)
        session = newSession
        _state.value = SessionState.LoggedIn(username)
    }

    companion object {
        /** Klucz wklejony z „Bearer ” na początku albo ze spacjami – zostawiamy sam klucz. */
        fun normalizeApiKey(raw: String): String =
            raw.trim().removePrefix("Bearer ").removePrefix("bearer ").trim()

        private val REFRESH_THRESHOLD: Duration = Duration.ofDays(5)
    }
}
