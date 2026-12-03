// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteCodeTest {

    private val code = "ABCDEFGHJKMNPQRSTVWXYZ2345"

    @Test
    fun plainCodeIsAccepted() {
        assertEquals(code, InviteCode.extract("  $code \n"))
    }

    @Test
    fun codeIsTakenFromLink() {
        assertEquals(code, InviteCode.extract("https://box.example.com/?token=$code"))
        assertEquals(code, InviteCode.extract("http://192.168.1.10:3100/home?token=$code&x=1"))
        assertEquals(code, InviteCode.extract("Zaproszenie do kolekcji. Link: https://box.example.com/?token=$code"))
    }

    @Test
    fun garbageIsRejected() {
        assertNull(InviteCode.extract(""))
        assertNull(InviteCode.extract(null))
        assertNull(InviteCode.extract("ab"))
        assertNull(InviteCode.extract("to nie jest kod"))
        assertNull(InviteCode.extract("https://box.example.com/item/123"))
    }

    @Test
    fun linkIsBuiltForWebRegistration() {
        assertEquals("https://box.example.com/?token=$code", InviteCode.link("https://box.example.com/", code))
        assertEquals("http://192.168.1.10:3100/?token=$code", InviteCode.link("http://192.168.1.10:3100", code))
        assertTrue(InviteCode.isInviteLink(InviteCode.link("https://box.example.com/", code)))
        assertFalse(InviteCode.isInviteLink(code))
    }

    @Test
    fun scannerRecognizesInviteLinkButNotLabels() {
        assertEquals(ScanTarget.Invite(code), ScanParser.parse("https://box.example.com/?token=$code"))
        val id = "0b8f3d1e-2c4a-4f6b-9d7e-1a2b3c4d5e6f"
        assertEquals(ScanTarget.Entity(id), ScanParser.parse("https://box.example.com/item/$id"))
    }
}
