// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import java.net.InetAddress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LocalServerCheckTest {
    private val hosts = LocalServerCheck.hosts(listOf("https://homebox.example.com:8443/path?q=test", null, ""))

    @Test fun splitDnsFollowsCurrentAnswers() = runBlocking {
        assertEquals(setOf("homebox.example.com"), hosts)
        val public = InetAddress.getByName("203.0.113.1")
        assertFalse(LocalServerCheck.usesLocal(hosts) { listOf(public) })
        assertTrue(LocalServerCheck.usesLocal(hosts) { listOf(public, InetAddress.getByName("192.168.1.10")) })
        assertFalse(LocalServerCheck.usesLocal(hosts) { emptyList() })
    }

    @Test fun secondaryMayBeTheOnlyLocalHost() = runBlocking {
        val both = hosts + "secondary.example.com"
        assertTrue(LocalServerCheck.usesLocal(both) {
            if (it in hosts) emptyList() else listOf(InetAddress.getByName("10.0.0.9"))
        })
    }

    @Test fun localIpv6AndLinkLocal() = runBlocking {
        for (ip in listOf("fd12::1", "fe80::1", "169.254.1.1", "172.20.1.2")) {
            assertTrue(ip, LocalServerCheck.usesLocal(hosts) { listOf(InetAddress.getByName(ip)) })
        }
        assertFalse(LocalServerCheck.usesLocal(hosts) { listOf(InetAddress.getByName("2001:db8::1")) })
    }

    @Test fun obviousLocalAddressesSkipLookup() = runBlocking {
        for (host in listOf("192.168.1.10", "nas.lan", "host.local", "box.internal")) {
            assertTrue(LocalServerCheck.usesLocal(hosts + host) { error("unexpected lookup") })
        }
        assertFalse(LocalServerCheck.usesLocal(emptySet()) { error("unexpected lookup") })
    }
}
