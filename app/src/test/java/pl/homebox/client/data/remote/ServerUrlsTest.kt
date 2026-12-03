// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerUrlsTest {

    private fun norm(s: String) = ServerUrls.normalize(s)?.toString()

    @Test
    fun ipWithoutSchemeGetsHttp() {
        assertEquals("http://192.168.1.10:3100/", norm("192.168.1.10:3100"))
        assertEquals("http://192.168.1.10:3100/", norm(" http://192.168.1.10:3100/ "))
    }

    @Test
    fun domainWithoutSchemeGetsHttps() {
        assertEquals("https://box.example.pl/", norm("box.example.pl"))
    }

    @Test
    fun stripsApiAndFrontendPaths() {
        assertEquals("https://box.example.pl/", norm("https://box.example.pl/api/v1/status"))
        assertEquals("https://box.example.pl/", norm("https://box.example.pl/item/123?x=1#top"))
        assertEquals("http://nas.lan/homebox/", norm("nas.lan/homebox/items"))
    }

    @Test
    fun invalidInput() {
        assertNull(norm(""))
        assertNull(norm("   "))
    }

    @Test
    fun rewriteKeepsPathAndQuery() {
        val original = "http://homebox.invalid/api/v1/entities?q=a%20b&page=1".toHttpUrl()
        val base = "https://box.example.pl/sub/".toHttpUrl()
        assertEquals(
            "https://box.example.pl/sub/api/v1/entities?q=a%20b&page=1",
            ServerUrls.rewrite(original, base).toString(),
        )
    }

    @Test
    fun localDetection() {
        assertTrue(ServerUrls.looksLocal("192.168.1.5"))
        assertTrue(ServerUrls.looksLocal("10.0.0.2"))
        assertTrue(ServerUrls.looksLocal("nas.local"))
        assertFalse(ServerUrls.looksLocal("box.example.pl"))
        assertTrue(ServerUrls.isInsecurePublic("http://box.example.pl/".toHttpUrl()))
        assertFalse(ServerUrls.isInsecurePublic("http://192.168.1.5/".toHttpUrl()))
    }
}
