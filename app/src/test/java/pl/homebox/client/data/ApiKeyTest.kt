// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.homebox.client.data.repository.SessionManager

class ApiKeyTest {
    @Test
    fun `wklejony klucz jest oczyszczany`() {
        assertEquals("hb_abc", SessionManager.normalizeApiKey("hb_abc"))
        assertEquals("hb_abc", SessionManager.normalizeApiKey("  hb_abc \n"))
        assertEquals("hb_abc", SessionManager.normalizeApiKey("Bearer hb_abc"))
        assertEquals("hb_abc", SessionManager.normalizeApiKey("bearer  hb_abc"))
    }
}
