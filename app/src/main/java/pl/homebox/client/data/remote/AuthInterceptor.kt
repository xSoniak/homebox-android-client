// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import pl.homebox.client.data.repository.SessionManager
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Dodaje nagłówek "Authorization: Bearer ..." do zapytań do NASZEGO serwera.
 * Zapytania na inne adresy (np. test połączenia) nie dostają tokena.
 */
@Singleton
class AuthInterceptor @Inject constructor(
    private val sessionManager: Provider<SessionManager>,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.header(NO_AUTH_HEADER) != null) {
            return chain.proceed(request.newBuilder().removeHeader(NO_AUTH_HEADER).build())
        }
        if (request.url.host != ServerUrls.PLACEHOLDER_HOST || request.header(AUTHORIZATION) != null) {
            return chain.proceed(request)
        }
        val token = sessionManager.get().currentToken ?: return chain.proceed(request)
        return chain.proceed(request.newBuilder().header(AUTHORIZATION, token).build())
    }

    companion object {
        const val NO_AUTH_HEADER = "X-HomeBox-No-Auth"
        const val AUTHORIZATION = "Authorization"
    }
}

/**
 * Gdy serwer odpowie 401 (token wygasł lub unieważniony), próbuje zalogować się
 * ponownie zapamiętanym hasłem i powtarza zapytanie z nowym tokenem.
 */
@Singleton
class TokenAuthenticator @Inject constructor(
    private val sessionManager: Provider<SessionManager>,
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {
        val request = response.request
        if (request.tag(ServerCandidate::class.java) == null) return null
        if (request.url.encodedPath.endsWith("/users/login")) return null
        if (priorResponses(response) >= 1) return null

        val failedToken = request.header(AuthInterceptor.AUTHORIZATION)
        val newToken = sessionManager.get().reauthenticateBlocking(failedToken) ?: return null
        return request.newBuilder().header(AuthInterceptor.AUTHORIZATION, newToken).build()
    }

    private fun priorResponses(response: Response): Int {
        var count = 0
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
