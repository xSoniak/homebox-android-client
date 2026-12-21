// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.di.ApplicationScope
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Która kolekcja HomeBox jest teraz wybrana (np. „Dom”, „Działka”, „Mieszkanie”).
 * null = kolekcja domyślna konta. Trzymana w pamięci, bo czyta ją każde zapytanie.
 */
@Singleton
class ActiveCollection @Inject constructor(
    private val settings: SettingsRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    @Volatile private var loaded = false
    private val _id = MutableStateFlow<String?>(null)
    val id: StateFlow<String?> = _id.asStateFlow()

    private val _accessLost = MutableStateFlow<String?>(null)
    val accessLost = _accessLost.asStateFlow()

    // Kolekcja i jej kolejka pozostają wybrane do świadomego przełączenia przez użytkownika.
    fun onAccessLost(id: String) {
        if (_id.value == id) _accessLost.value = id
    }

    init {
        scope.launch {
            settings.activeCollection.collect {
                if (_id.value != it) _accessLost.value = null
                _id.value = it
                loaded = true
            }
        }
    }

    /** Aktualne ID (przy pierwszym zapytaniu po starcie czeka na odczyt ustawień). */
    fun current(): String? {
        if (!loaded) runBlocking { _id.value = settings.currentActiveCollection(); loaded = true }
        return _id.value
    }

    suspend fun set(id: String?) {
        settings.setActiveCollection(id)
        _accessLost.value = null
        _id.value = id
        loaded = true
    }
}

/**
 * Dodaje nagłówek X-Tenant z wybraną kolekcją do zapytań do NASZEGO serwera
 * (tak samo robi strona HomeBox). Bez nagłówka serwer używa kolekcji domyślnej.
 */
@Singleton
class TenantInterceptor @Inject constructor(
    private val collection: ActiveCollection,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        send(chain.request(), collection::current, collection::onAccessLost, chain::proceed)

    companion object {
        const val HEADER = "X-Tenant"

        internal fun send(
            request: Request,
            current: () -> String?,
            onAccessLost: (String) -> Unit,
            proceed: (Request) -> Response,
        ): Response {
            if (request.url.host != ServerUrls.PLACEHOLDER_HOST || request.header(HEADER) != null) return proceed(request)
            // Lista kolekcji i dane konta muszą działać także po odebraniu członkostwa.
            if (request.method == "GET" && request.url.encodedPath in accountReads) return proceed(request)
            val id = current() ?: return proceed(request)
            val response = proceed(request.newBuilder().header(HEADER, id).build())
            // Nie ponawiaj nawet odczytu w innej kolekcji — wynik mógłby trafić do złej kopii offline.
            if (response.code == 403 && response.peekBody(1024).string().contains("requested tenant", ignoreCase = true)) {
                onAccessLost(id)
            }
            return response
        }

        private val accountReads = setOf("/api/v1/groups/all", "/api/v1/users/self")
    }
}
