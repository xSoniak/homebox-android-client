// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import pl.homebox.client.data.local.ServerConfig
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.di.ApplicationScope
import javax.inject.Inject
import javax.inject.Singleton

/** Który z dwóch zapisanych adresów. */
enum class ServerSlot { PRIMARY, SECONDARY }

data class ServerCandidate(val slot: ServerSlot, val url: HttpUrl)

/**
 * Pamięta adresy serwera i to, który ostatnio odpowiedział.
 *
 * Zasada: najpierw próbujemy adresu, który ostatnio działał. Po zmianie sieci
 * (np. telefon wrócił do domowego Wi-Fi) znów zaczynamy od adresu głównego.
 */
@Singleton
class ServerManager @Inject constructor(
    @ApplicationContext context: Context,
    private val settings: SettingsRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    @Volatile
    private var config: ServerConfig? = null

    private val _activeSlot = MutableStateFlow(ServerSlot.PRIMARY)
    /** Adres, który ostatnio zadziałał (do wyświetlenia w ustawieniach). */
    val activeSlot: StateFlow<ServerSlot> = _activeSlot.asStateFlow()

    init {
        scope.launch {
            settings.serverConfig.collect { newConfig ->
                val changed = config != newConfig
                config = newConfig
                if (changed) _activeSlot.value = ServerSlot.PRIMARY
            }
        }
        val cm = context.getSystemService(ConnectivityManager::class.java)
        runCatching {
            cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _activeSlot.value = ServerSlot.PRIMARY
                }
            })
        }
    }

    private fun currentConfig(): ServerConfig =
        config ?: runBlocking { settings.currentServerConfig() }.also { config = it }

    /** Lista adresów do wypróbowania, w kolejności. */
    fun candidates(): List<ServerCandidate> {
        val cfg = currentConfig()
        val primary = cfg.primaryUrl?.let { ServerUrls.normalize(it) }?.let { ServerCandidate(ServerSlot.PRIMARY, it) }
        val secondary = cfg.secondaryUrl?.let { ServerUrls.normalize(it) }?.let { ServerCandidate(ServerSlot.SECONDARY, it) }
        val all = listOfNotNull(primary, secondary).distinctBy { it.url }
        return if (_activeSlot.value == ServerSlot.SECONDARY) all.sortedByDescending { it.slot == ServerSlot.SECONDARY } else all
    }

    fun urlFor(slot: ServerSlot): HttpUrl? = candidates().firstOrNull { it.slot == slot }?.url

    fun markSuccess(slot: ServerSlot) {
        if (_activeSlot.value != slot) _activeSlot.value = slot
    }

    fun hasAnyServer(): Boolean = candidates().isNotEmpty()
}
