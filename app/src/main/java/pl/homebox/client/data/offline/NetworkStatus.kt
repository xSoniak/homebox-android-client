// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.offline

import pl.homebox.client.util.str
import pl.homebox.client.R
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Interceptor
import okhttp3.Response
import pl.homebox.client.data.remote.AllServersFailedException
import pl.homebox.client.data.remote.HomeBoxApi
import pl.homebox.client.data.remote.NoServerConfiguredException
import pl.homebox.client.data.remote.ServerUrls
import pl.homebox.client.data.remote.SessionExpiredException
import pl.homebox.client.di.ApplicationScope
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Czy serwer HomeBox jest teraz osiągalny.
 *
 * Stan ustalają prawdziwe zapytania (każda odpowiedź serwera = online, brak połączenia =
 * offline). Gdy jesteśmy offline, aplikacja nie czeka na serwer, tylko od razu pokazuje
 * kopię z telefonu, a w tle co [PROBE_INTERVAL_MS] sprawdza, czy serwer wrócił
 * (i od razu po zmianie sieci, np. po wejściu w zasięg Wi-Fi).
 */
@Singleton
class NetworkStatus @Inject constructor(
    @ApplicationContext context: Context,
    @ApplicationScope private val scope: CoroutineScope,
    private val api: Lazy<HomeBoxApi>,
) {
    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online.asStateFlow()
    val isOnline: Boolean get() = _online.value

    private val foreground = MutableStateFlow(false)
    /** Aplikacja jest na ekranie (któraś aktywność widoczna). */
    val isForeground: StateFlow<Boolean> = foreground.asStateFlow()
    private val probeMutex = Mutex()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    init {
        runCatching {
            connectivity?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scope.launch {
                        delay(1_500) // sieć potrzebuje chwili, zanim zacznie działać
                        if (!isOnline) probe()
                    }
                }

                override fun onLost(network: Network) {
                    if (connectivity.activeNetwork == null) _online.value = false
                }
            })
        }
        scope.launch(Dispatchers.Main) {
            ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    foreground.value = true
                }

                override fun onStop(owner: LifecycleOwner) {
                    foreground.value = false
                }
            })
        }
        // Offline i aplikacja na ekranie → co jakiś czas sprawdzaj, czy serwer już odpowiada.
        scope.launch {
            while (true) {
                combine(_online, foreground) { on, fg -> !on && fg }.first { it }
                delay(PROBE_INTERVAL_MS)
                if (!isOnline && foreground.value) probe()
            }
        }
    }

    fun reportReachable() {
        if (!_online.value) _online.value = true
    }

    fun reportUnreachable() {
        if (_online.value) _online.value = false
    }

    /** Sprawdza serwer teraz (np. przy „przeciągnij, aby odświeżyć”). Zwraca, czy odpowiada. */
    suspend fun probe(): Boolean = probeMutex.withLock {
        val ok = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
            runCatching { api.get().status() }.isSuccess
        } ?: false
        // Interceptor sam ustawia stan po odpowiedzi; tu tylko na wypadek przekroczenia czasu.
        if (!ok) reportUnreachable()
        ok
    }

    /** Sieć bez limitu danych (Wi-Fi) – wtedy pobieramy też miniatury zdjęć. */
    val isUnmetered: Boolean
        get() = runCatching {
            val caps = connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        }.getOrDefault(false)

    private companion object {
        const val PROBE_INTERVAL_MS = 15_000L
        const val PROBE_TIMEOUT_MS = 12_000L
    }
}

/**
 * Obserwuje wszystkie zapytania do serwera HomeBox i na tej podstawie ustawia [NetworkStatus].
 * Musi być pierwszym interceptorem (widzi wynik po próbie obu adresów).
 */
@Singleton
class ConnectivityTrackingInterceptor @Inject constructor(
    private val status: NetworkStatus,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != ServerUrls.PLACEHOLDER_HOST) return chain.proceed(request)
        try {
            val response = chain.proceed(request)
            status.reportReachable()
            return response
        } catch (e: IOException) {
            if (!chain.call().isCanceled() && e.isConnectivityError()) status.reportUnreachable()
            throw e
        }
    }
}

/** Błąd braku połączenia z serwerem (a nie np. błąd w danych albo wygasła sesja). */
fun Throwable.isConnectivityError(): Boolean =
    this is IOException && this !is SessionExpiredException && this !is NoServerConfiguredException

/**
 * Zapytanie NA PEWNO nie dotarło do serwera (nie udało się nawiązać połączenia).
 * Tylko wtedy wolno zapisać zmianę do kolejki – inaczej po powrocie sieci mogłaby
 * zostać wykonana drugi raz.
 */
fun Throwable.isNotDelivered(): Boolean = when (this) {
    is AllServersFailedException -> failures.isNotEmpty() && failures.all { it.second.isNotDelivered() }
    is UnknownHostException, is ConnectException, is NoRouteToHostException -> true
    is SocketTimeoutException -> message.orEmpty().contains("connect", ignoreCase = true)
    else -> false
}

/** Serwer niedostępny, a nie ma żadnej zapisanej kopii tych danych. */
class OfflineUnavailableException : IOException(str(R.string.error_offline_unavailable))
