// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import java.net.InetAddress
import java.net.UnknownHostException
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Only for LAN permission checks. DNS must never downgrade HTTPS or suppress HTTP warnings. */
internal object LocalServerCheck {
    private val workers = Dispatchers.IO.limitedParallelism(4).asExecutor()

    fun hosts(urls: Collection<String?>): Set<String> =
        urls.mapNotNull { it?.let(ServerUrls::normalize)?.host }.toSet()

    private fun localAddress(address: InetAddress): Boolean =
        address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress ||
            (address.address.size == 16 && (address.address[0].toInt() and 0xfe) == 0xfc)

    // The system resolver follows the active network. A slow native lookup must not
    // hold up the form or resume a cancelled action when its result finally arrives.
    private suspend fun resolve(host: String): List<InetAddress> = suspendCancellableCoroutine { result ->
        workers.execute {
            if (!result.isActive) return@execute
            val addresses = try {
                InetAddress.getAllByName(host).toList()
            } catch (_: UnknownHostException) {
                emptyList()
            } catch (_: SecurityException) {
                emptyList()
            }
            result.resume(addresses)
        }
    }

    suspend fun usesLocal(
        hosts: Set<String>,
        lookup: suspend (String) -> List<InetAddress> = ::resolve,
    ): Boolean {
        if (hosts.any(ServerUrls::looksLocal)) return true
        return coroutineScope {
            hosts.map { host ->
                async { withTimeoutOrNull(2500) { lookup(host).any(::localAddress) } ?: false }
            }.awaitAll().any { it }
        }
    }
}
