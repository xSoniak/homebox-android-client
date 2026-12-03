// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TreeBuilderTest {

    private fun e(id: String, parent: String?, loc: Boolean = false, archived: Boolean = false, type: String? = if (loc) "L" else "I") =
        FlatEntity(id, id, parent, loc, archived, type)

    @Test
    fun buildsHierarchyAndCounts() {
        val tree = buildTree(
            listOf(
                e("room", null, loc = true),
                e("box", "room", type = "B"),
                e("a", "box"), e("b", "box"),
                e("c", "room"),
                e("loose", null),
            )
        )
        val room = tree.first { it.id == "room" }
        assertEquals(4, room.itemCount)            // box + a + b + c
        assertEquals(2, room.children.first { it.id == "box" }.itemCount)
        assertTrue(tree.any { it.id == "loose" })  // przedmiot bez miejsca – na najwyższym poziomie
    }

    @Test
    fun archivedAreSkippedAndChildrenLifted() {
        val tree = buildTree(
            listOf(
                e("room", null, loc = true),
                e("oldBox", "room", archived = true),
                e("x", "oldBox"),
            )
        )
        val room = tree.single()
        assertEquals(listOf("x"), room.children.map { it.id })
        assertEquals(1, room.itemCount)
    }

    @Test
    fun emptyBoxOfContainerTypeIsContainer() {
        val tree = buildTree(
            listOf(
                e("room", null, loc = true),
                e("box1", "room", type = "B"), e("i1", "box1"),
                e("emptyBox", "room", type = "B"),
                e("item", "room", type = "I"),
            )
        )
        val room = tree.single()
        assertTrue(room.children.first { it.id == "emptyBox" }.isContainer)
        assertEquals(false, room.children.first { it.id == "item" }.isContainer)
        // Kolejność: pudełka przed zwykłymi przedmiotami.
        assertEquals("item", room.children.last().id)
    }
}
