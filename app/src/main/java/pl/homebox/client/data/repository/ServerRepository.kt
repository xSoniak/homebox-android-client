// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.repository

import pl.homebox.client.util.str
import pl.homebox.client.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import pl.homebox.client.data.local.ServerConfig
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.remote.ServerManager
import pl.homebox.client.data.remote.ServerSlot
import pl.homebox.client.data.remote.ServerUrls
import pl.homebox.client.data.remote.dto.StatusDto
import pl.homebox.client.domain.model.ServerInfo
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

class InvalidServerUrlException : IOException(str(R.string.error_invalid_url_short))
class NotHomeBoxException : IOException(str(R.string.error_not_homebox_short))
class ServerHttpException(val code: Int) : IOException("HTTP $code")

/** Adresy serwera: zapis, sprawdzanie połączenia, informacja, który jest aktywny. */
@Singleton
class ServerRepository @Inject constructor(
    private val settings: SettingsRepository,
    private val serverManager: ServerManager,
    private val client: OkHttpClient,
    private val json: Json,
) {
    val serverConfig = settings.serverConfig
    val activeSlot = serverManager.activeSlot

    /** Zapisuje adresy w postaci znormalizowanej (np. dodaje http:// i końcowy "/"). */
    suspend fun saveServerUrls(primary: String, secondary: String?) {
        val p = ServerUrls.normalize(primary) ?: throw InvalidServerUrlException()
        val s = secondary?.takeIf { it.isNotBlank() }?.let { ServerUrls.normalize(it) ?: throw InvalidServerUrlException() }
        settings.setServerUrls(p.toString(), s?.toString())
    }

    suspend fun currentConfig(): ServerConfig = settings.currentServerConfig()

    fun activeUrl(slot: ServerSlot): String? = serverManager.urlFor(slot)?.toString()

    /**
     * Sprawdza, czy pod danym adresem działa HomeBox (GET /api/v1/status).
     * Bez tokena i bez przełączania – testujemy dokładnie ten adres.
     */
    suspend fun testConnection(rawUrl: String): ServerInfo = withContext(Dispatchers.IO) {
        val base = ServerUrls.normalize(rawUrl) ?: throw InvalidServerUrlException()
        val testClient = client.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder().url(base.resolve("api/v1/status")!!).get().build()
        testClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                if (response.code == 404) throw NotHomeBoxException()
                throw ServerHttpException(response.code)
            }
            val body = response.body.string()
            val status = try {
                json.decodeFromString<StatusDto>(body)
            } catch (_: SerializationException) {
                throw NotHomeBoxException()
            } catch (_: IllegalArgumentException) {
                throw NotHomeBoxException()
            }
            if (status.build == null && status.title == null) throw NotHomeBoxException()
            ServerInfo(title = status.title ?: "HomeBox", version = status.build?.version, allowRegistration = status.allowRegistration)
        }
    }
}
