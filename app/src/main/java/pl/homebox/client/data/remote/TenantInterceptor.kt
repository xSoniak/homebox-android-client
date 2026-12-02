package pl.homebox.client.data.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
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
        return chain.proceed(request.newBuilder().header(HEADER, id).build())
    }

    companion object {
        const val HEADER = "X-Tenant"
    }
}
