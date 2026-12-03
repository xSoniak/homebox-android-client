// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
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

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val body = request.body ?: return chain.proceed(request)
        val type = body.contentType()
        if (type == null || type.type != "application" || type.subtype != "json" || type.charset() == null) {
            return chain.proceed(request)
        }
        val plainBody = object : RequestBody() {
            override fun contentType(): MediaType = PLAIN_JSON
            override fun contentLength(): Long = body.contentLength()
            override fun isOneShot(): Boolean = body.isOneShot()
            override fun writeTo(sink: BufferedSink) = body.writeTo(sink)
        }
        return chain.proceed(request.newBuilder().method(request.method, plainBody).build())
    }

    private companion object {
        val PLAIN_JSON = "application/json".toMediaType()
    }
}
