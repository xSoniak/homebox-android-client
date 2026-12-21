// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import javax.inject.Inject
import javax.inject.Singleton

/**
 * HomeBox (v0.27) rozpoznaje JSON tylko przy nagłówku DOKŁADNIE
 * "Content-Type: application/json". OkHttp dopisuje "; charset=utf-8",
 * przez co serwer traktuje treść jak formularz i np. logowanie kończy się 401.
 * (Sprawdzone curl-em na żywym serwerze.) Ten interceptor usuwa dopisek charset.
 */
@Singleton
class JsonContentTypeInterceptor @Inject constructor() : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(prepare(chain.request()))

    internal fun prepare(request: Request): Request {
        val body = request.body ?: return request
        val type = body.contentType()
        val json = type?.type == "application" && type.subtype == "json" && type.charset() != null
        // Zdjęcie może już być na serwerze, nawet gdy zniknęła odpowiedź HTTP.
        val upload = request.method == "POST" && type?.type == "multipart"
        if (!json && !upload) return request
        val preparedBody = object : RequestBody() {
            override fun contentType(): MediaType? = if (json) PLAIN_JSON else type
            override fun contentLength(): Long = body.contentLength()
            override fun isOneShot(): Boolean = upload || body.isOneShot()
            override fun writeTo(sink: BufferedSink) = body.writeTo(sink)
        }
        return request.newBuilder().method(request.method, preparedBody).build()
    }

    private companion object {
        val PLAIN_JSON = "application/json".toMediaType()
    }
}
