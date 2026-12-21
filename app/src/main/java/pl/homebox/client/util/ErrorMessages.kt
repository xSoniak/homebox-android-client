// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.util

import pl.homebox.client.util.str
import pl.homebox.client.R
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import pl.homebox.client.data.offline.OfflineUnavailableException
import pl.homebox.client.data.remote.AllServersFailedException
import pl.homebox.client.data.repository.AccountException
import pl.homebox.client.data.repository.RequiresConnectionException
import pl.homebox.client.data.remote.NoServerConfiguredException
import pl.homebox.client.data.remote.SessionExpiredException
import pl.homebox.client.data.repository.InvalidServerUrlException
import pl.homebox.client.data.repository.NotHomeBoxException
import pl.homebox.client.data.repository.ServerHttpException
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * Zamienia wyjątek na zrozumiały komunikat po polsku.
 */
fun Throwable.toUserMessage(): String = when (this) {
    is pl.homebox.client.data.repository.ContentsChangedException -> str(R.string.contents_changed)
    is pl.homebox.client.data.offline.CollectionBusyException -> str(R.string.collection_busy)
    is OfflineUnavailableException, is RequiresConnectionException, is AccountException -> message.orEmpty()
    is AllServersFailedException ->
        str(R.string.error_all_servers, lastError?.toUserMessage().orEmpty())
    is NoServerConfiguredException -> str(R.string.error_no_server)
    is InvalidServerUrlException -> str(R.string.error_invalid_url)
    is NotHomeBoxException -> str(R.string.error_not_homebox)
    is pl.homebox.client.data.repository.IncompleteEntityListException -> str(R.string.entities_incomplete)
    is ServerHttpException -> httpMessage(code, null)
    is SessionExpiredException -> str(R.string.error_session_expired)
    is UnknownHostException -> str(R.string.error_unknown_host)
    is ConnectException, is NoRouteToHostException ->
        str(R.string.error_connect)
    is SocketTimeoutException -> str(R.string.error_timeout)
    is SSLPeerUnverifiedException, is SSLHandshakeException ->
        str(R.string.error_ssl)
    is HttpException -> httpMessage(code(), serverError())
    is SerializationException -> str(R.string.error_serialization)
    is pl.homebox.client.data.offline.IncompleteOfflineCopyException -> str(R.string.offline_incomplete)
    is pl.homebox.client.data.files.IncompleteTransferException -> str(R.string.transfer_incomplete)
    is IOException -> str(R.string.error_network, message ?: javaClass.simpleName)
    else -> str(R.string.error_unexpected, message ?: javaClass.simpleName)
}

private fun httpMessage(code: Int, detail: String?): String {
    val base = when (code) {
        400 -> str(R.string.error_http_400)
        401 -> str(R.string.error_http_401)
        403 -> str(R.string.error_http_403)
        404 -> str(R.string.error_http_404)
        413 -> str(R.string.error_http_413)
        422 -> str(R.string.error_http_422)
        in 500..599 -> str(R.string.error_http_5xx, code)
        else -> str(R.string.error_http_other, code)
    }
    return if (detail.isNullOrBlank() || detail.equals("Not Found", true)) base else "$base ($detail)"
}

/** Odczytuje pole "error" z odpowiedzi serwera, np. {"error":"unauthorized"}. */
private fun HttpException.serverError(): String? = runCatching {
    val body = response()?.errorBody()?.string() ?: return null
    Json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.content
}.getOrNull()

/** Czy błąd to 401 (np. złe hasło przy logowaniu). */
fun Throwable.isUnauthorized(): Boolean = this is HttpException && code() == 401
