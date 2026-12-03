// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.admin

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmWordTest {
    @Test
    fun acceptsWordWithoutPolishLettersAndAnyCase() {
        assertTrue(confirmWordMatches("USUŃ", "USUŃ"))
        assertTrue(confirmWordMatches("usun", "USUŃ"))
        assertTrue(confirmWordMatches("  Usuń ", "USUŃ"))
        assertTrue(confirmWordMatches("delete", "DELETE"))
    }

    @Test
    fun rejectsOtherWords() {
        assertFalse(confirmWordMatches("", "USUŃ"))
        assertFalse(confirmWordMatches("USU", "USUŃ"))
        assertFalse(confirmWordMatches("USUNN", "USUŃ"))
    }
}
