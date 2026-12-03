// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException

/**
 * Podmienia adres zastępczy na prawdziwy serwer i – gdy pierwszy adres
 * nie odpowiada – automatycznie ponawia zapytanie na drugim.
 *
 * Przełączamy się TYLKO przy błędach połączenia (brak odpowiedzi),
 * nigdy przy błędach HTTP (np. 404/500), bo wtedy serwer działa.
 */
@Singleton
class ServerFailoverInterceptor @Inject constructor(
    private val serverManager: ServerManager,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.url.host != ServerUrls.PLACEHOLDER_HOST) {
            // Zapytanie na konkretny adres (np. "Testuj połączenie") – bez zmian.
            return chain.proceed(original)
        }

        val candidates = serverManager.candidates()
        if (candidates.isEmpty()) throw NoServerConfiguredException()

        val failures = mutableListOf<Pair<ServerCandidate, IOException>>()
        candidates.forEachIndexed { index, candidate ->
            val request = original.newBuilder()
                .url(ServerUrls.rewrite(original.url, candidate.url))
                .tag(ServerCandidate::class.java, candidate)
                .build()
            val hasFallback = index < candidates.lastIndex
            val attemptChain = if (hasFallback) {
                chain.withConnectTimeout(FAILOVER_CONNECT_TIMEOUT_S, TimeUnit.SECONDS)
            } else {
                chain
            }
            try {
                val response = attemptChain.proceed(request)
                serverManager.markSuccess(candidate.slot)
                return response
            } catch (e: IOException) {
                if (chain.call().isCanceled()) throw e
                failures += candidate to e
                if (!hasFallback || !canFailover(e, original.method)) {
                    throw if (failures.size > 1) AllServersFailedException(failures) else e
                }
            }
        }
        throw AllServersFailedException(failures)
    }

    /**
     * Czy po tym błędzie wolno spróbować drugiego adresu.
     * Dla GET – prawie zawsze. Dla zapisu (POST/PUT/DELETE) – tylko gdy na pewno
     * nie udało się nawiązać połączenia, żeby nie wykonać operacji dwa razy.
     */
    private fun canFailover(e: IOException, method: String): Boolean {
        val connectPhase = e is UnknownHostException ||
            e is ConnectException ||
            e is NoRouteToHostException ||
            (e is SocketTimeoutException && e.message.orEmpty().contains("connect", ignoreCase = true))
        if (connectPhase) return true
        if (method != "GET" && method != "HEAD") return false
        return e is SocketTimeoutException || e is SSLException || e !is InterruptedIOException
    }

    companion object {
        /** Krótki czas na połączenie z pierwszym adresem, zanim spróbujemy drugiego. */
        const val FAILOVER_CONNECT_TIMEOUT_S = 4
    }
}
