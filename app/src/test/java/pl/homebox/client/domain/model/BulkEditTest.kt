// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BulkEditTest {
    private val current = mapOf(
        "a" to setOf("red", "blue"),
        "b" to setOf("red"),
    )

    @Test
    fun statesReflectSelection() {
        val states = tagStates(current, listOf("red", "blue", "green"))
        assertEquals(TagState.ALL, states["red"])
        assertEquals(TagState.SOME, states["blue"])
        assertEquals(TagState.NONE, states["green"])
    }

    @Test
    fun onlyChangedTagsAreApplied() {
        val before = tagStates(current, listOf("red", "blue", "green"))
        // „blue” zostaje „częściowo” (bez zmian), „green” dodany, „red” zdjęty.
        val after = before + mapOf("green" to TagState.ALL, "red" to TagState.NONE)
        val change = TagChange.between(before, after)
        assertEquals(setOf("green"), change.add)
        assertEquals(setOf("red"), change.remove)
        assertEquals(setOf("blue", "green"), change.applyTo(current.getValue("a")).toSet())
        assertEquals(setOf("green"), change.applyTo(current.getValue("b")).toSet())
    }

    @Test
    fun untouchedDialogIsEmptyChange() {
        val before = tagStates(current, listOf("red", "blue"))
        assertTrue(TagChange.between(before, before).isEmpty)
    }

    @Test
    fun partialTagSetForAllIsAdded() {
        val before = tagStates(current, listOf("blue"))
        val change = TagChange.between(before, mapOf("blue" to TagState.ALL))
        assertEquals(setOf("blue"), change.add)
        assertEquals(setOf("red", "blue"), change.applyTo(current.getValue("b")).toSet())
    }
}
