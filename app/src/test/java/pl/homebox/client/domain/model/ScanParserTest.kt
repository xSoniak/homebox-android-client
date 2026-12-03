// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanParserTest {

    private val id = "58a626af-4269-4dc9-813b-3e5543120bc0"

    @Test
    fun labelsFromThisServer() {
        // Dokładnie to, co zwraca /labelmaker (bez ustawionego adresu bazowego etykiet).
        assertEquals(ScanTarget.Entity(id), ScanParser.parse("/item/$id"))
        assertEquals(ScanTarget.Entity(id), ScanParser.parse("/location/$id"))
        assertEquals(ScanTarget.Asset("000-123"), ScanParser.parse("/a/000-123"))
    }

    @Test
    fun fullUrlsAnyDomain() {
        assertEquals(ScanTarget.Entity(id), ScanParser.parse("https://box.example.org/item/$id"))
        assertEquals(ScanTarget.Entity(id), ScanParser.parse("http://192.168.1.10:3100/location/$id?x=1"))
        assertEquals(ScanTarget.Asset("000-123"), ScanParser.parse("https://box.example.com/a/000-123"))
        assertEquals(ScanTarget.Entity(id), ScanParser.parse("https://nas.lan/homebox/#/item/$id"))
        assertEquals(ScanTarget.Entity(id), ScanParser.parse("https://box.example.com/item/${id.uppercase()}"))
    }

    @Test
    fun plainValues() {
        assertEquals(ScanTarget.Asset("000-123"), ScanParser.parse("000-123"))
        assertEquals(ScanTarget.Asset("000-123"), ScanParser.parse(" #000-123 "))
        assertEquals(ScanTarget.Entity(id), ScanParser.parse(id))
    }

    @Test
    fun otherCodesAreUnknown() {
        assertEquals(ScanTarget.Unknown("5901234123457"), ScanParser.parse("5901234123457"))
        assertEquals(ScanTarget.Unknown("https://example.com/product/42"), ScanParser.parse("https://example.com/product/42"))
        assertEquals(ScanTarget.Unknown("hello"), ScanParser.parse("hello"))
    }
}
