// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import pl.homebox.client.di.SecureStore
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Dane sesji po zalogowaniu. token zawiera przedrostek "Bearer ". */
data class StoredSession(
    val token: String,
    val expiresAt: Instant?,
    val attachmentToken: String?,
    val username: String,
    /** Zalogowano kluczem API (token = klucz; nie wygasa w sposób znany aplikacji, nie da się go odświeżyć). */
    val apiKey: Boolean = false,
)

data class StoredCredentials(val username: String, val password: String)

/**
 * Przechowuje token i (opcjonalnie) hasło – każda wartość zaszyfrowana
 * kluczem z Android Keystore ([KeystoreCipher]) i zapisana w osobnym DataStore.
 */
@Singleton
class SecureSessionStore @Inject constructor(
    @SecureStore private val dataStore: DataStore<Preferences>,
    private val cipher: KeystoreCipher,
) {
    private object Keys {
        val TOKEN = stringPreferencesKey("token")
        val EXPIRES_AT = stringPreferencesKey("expires_at")
        val ATTACHMENT_TOKEN = stringPreferencesKey("attachment_token")
        val USERNAME = stringPreferencesKey("username")
        val PASSWORD = stringPreferencesKey("password")
        val AUTH_METHOD = stringPreferencesKey("auth_method")
    }

    suspend fun loadSession(): StoredSession? = withContext(Dispatchers.IO) {
        val prefs = runCatching { dataStore.data.first() }.getOrNull() ?: return@withContext null
        val token = prefs[Keys.TOKEN]?.let(cipher::decrypt) ?: return@withContext null
        StoredSession(
            token = token,
            expiresAt = prefs[Keys.EXPIRES_AT]?.let { runCatching { Instant.parse(it) }.getOrNull() },
            attachmentToken = prefs[Keys.ATTACHMENT_TOKEN]?.let(cipher::decrypt),
            username = prefs[Keys.USERNAME]?.let(cipher::decrypt).orEmpty(),
            apiKey = prefs[Keys.AUTH_METHOD] == AUTH_API_KEY,
        )
    }

    suspend fun saveSession(session: StoredSession) = withContext(Dispatchers.IO) {
        val token = cipher.encrypt(session.token)
        val attachment = session.attachmentToken?.let(cipher::encrypt)
        val username = cipher.encrypt(session.username)
        dataStore.edit {
            it[Keys.TOKEN] = token
            if (session.expiresAt != null) it[Keys.EXPIRES_AT] = session.expiresAt.toString() else it.remove(Keys.EXPIRES_AT)
            if (attachment != null) it[Keys.ATTACHMENT_TOKEN] = attachment else it.remove(Keys.ATTACHMENT_TOKEN)
            it[Keys.USERNAME] = username
            if (session.apiKey) it[Keys.AUTH_METHOD] = AUTH_API_KEY else it.remove(Keys.AUTH_METHOD)
        }
    }

    suspend fun loadCredentials(): StoredCredentials? = withContext(Dispatchers.IO) {
        val prefs = runCatching { dataStore.data.first() }.getOrNull() ?: return@withContext null
        val user = prefs[Keys.USERNAME]?.let(cipher::decrypt) ?: return@withContext null
        val pass = prefs[Keys.PASSWORD]?.let(cipher::decrypt) ?: return@withContext null
        StoredCredentials(user, pass)
    }

    suspend fun savePassword(password: String) = withContext(Dispatchers.IO) {
        val encrypted = cipher.encrypt(password)
        dataStore.edit { it[Keys.PASSWORD] = encrypted }
    }

    suspend fun clearPassword() {
        dataStore.edit { it.remove(Keys.PASSWORD) }
    }

    /** Wylogowanie: usuwa token i hasło. */
    suspend fun clearAll() {
        dataStore.edit { it.clear() }
    }

    private companion object {
        const val AUTH_API_KEY = "api_key"
    }
}
