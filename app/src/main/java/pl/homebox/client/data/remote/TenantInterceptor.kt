// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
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

    init {
        scope.launch {
            settings.activeCollection.collect {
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

    private val _accessLost = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Serwer odmówił dostępu do wybranej kolekcji (usunięta, odebrano członkostwo, inne konto). */
    val accessLost: SharedFlow<Unit> = _accessLost.asSharedFlow()

    /** Wraca do kolekcji domyślnej konta, jeśli [id] nadal jest wybraną kolekcją. */
    fun onAccessLost(id: String) {
        synchronized(this) {
            if (_id.value != id) return
            runBlocking { settings.setActiveCollection(null) }
            _id.value = null
        }
        _accessLost.tryEmit(Unit)
    }

    suspend fun set(id: String?) {
        settings.setActiveCollection(id)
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
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != ServerUrls.PLACEHOLDER_HOST || request.header(HEADER) != null) return chain.proceed(request)
        val id = collection.current() ?: return chain.proceed(request)
        val response = chain.proceed(request.newBuilder().header(HEADER, id).build())
        // Brak dostępu do zapamiętanej kolekcji (np. właściciel usunął nas z niej) – zamiast
        // wiecznego „brak uprawnień” wracamy do kolekcji domyślnej i ponawiamy zapytanie.
        if (response.code == 403 && response.peekBody(1024).string().contains("requested tenant", ignoreCase = true)) {
            response.close()
            collection.onAccessLost(id)
            return chain.proceed(request)
        }
        return response
    }

    companion object {
        const val HEADER = "X-Tenant"
    }
}
