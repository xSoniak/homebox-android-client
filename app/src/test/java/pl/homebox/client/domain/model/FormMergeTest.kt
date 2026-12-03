// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FormMergeTest {

    private val base = EntityForm(name = "Kabel", quantity = "1", description = "stary opis", parentId = "boxA", tagIds = setOf("t1"))

    @Test
    fun onlyChangedFieldsOverrideServer() {
        // Offline zmieniono tylko ilość; w międzyczasie ktoś zmienił opis na serwerze.
        val mine = base.copy(quantity = "3")
        val server = base.copy(description = "nowy opis z serwera")
        val merged = mine.mergedWith(base, server)
        assertEquals("3", merged.quantity)
        assertEquals("nowy opis z serwera", merged.description)
        assertEquals("boxA", merged.parentId)
    }

    @Test
    fun changedFieldsWin() {
        val mine = base.copy(parentId = "boxB", tagIds = setOf("t1", "t2"))
        val server = base.copy(parentId = "boxC", name = "Kabel HDMI")
        val merged = mine.mergedWith(base, server)
        assertEquals("boxB", merged.parentId)
        assertEquals(setOf("t1", "t2"), merged.tagIds)
        assertEquals("Kabel HDMI", merged.name)
    }

    @Test
    fun sameNumberWrittenDifferentlyIsNotAChange() {
        val mine = base.copy(quantity = "1.0")
        val server = base.copy(quantity = "5")
        assertEquals("5", mine.mergedWith(base, server).quantity)
    }
}
