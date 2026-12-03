// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TreeTest {

    private fun item(id: String, name: String = id, children: List<TreeNode> = emptyList()) =
        TreeNode(id, name, isLocation = false, children = children,
            itemCount = children.sumOf { (if (it.isLocation) 0 else 1) + it.itemCount })

    private fun loc(id: String, name: String, children: List<TreeNode>) =
        TreeNode(id, name, isLocation = true, children = children,
            itemCount = children.sumOf { (if (it.isLocation) 0 else 1) + it.itemCount })

    // Garaż → Pudełko z kablami → Pudełko projektowe → 2 przedmioty; + 1 przedmiot luzem
    private val inner = item("box2", "Pudełko projektowe", listOf(item("a"), item("b")))
    private val outer = item("box1", "Pudełko z kablami", listOf(inner, item("c")))
    private val room = loc("room", "Garaż", listOf(outer, item("d")))
    private val tree = listOf(room)

    @Test
    fun countsIncludeNestedBoxes() {
        assertEquals(2, inner.itemCount)
        assertEquals(4, outer.itemCount)      // box2 + a + b + c
        assertEquals(6, room.itemCount)       // box1 + box2 + a + b + c + d
    }

    @Test
    fun onlyContainersAreShownInTree() {
        val rows = tree.visibleRows(expanded = setOf("room", "box1"))
        assertEquals(listOf("room", "box1", "box2"), rows.map { it.node.id })
        assertEquals(listOf(0, 1, 2), rows.map { it.depth })
    }

    @Test
    fun searchIgnoresPolishCharactersAndShowsPath() {
        val result = tree.searchContainers("pudelko projekt")
        assertEquals(listOf("box2"), result.map { it.node.id })
        assertEquals("Garaż › Pudełko z kablami", result.single().pathText)
        assertTrue(tree.searchContainers("GARAZ").isNotEmpty())
    }

    @Test
    fun subtreeContainerIdsForLocationFilter() {
        assertEquals(listOf("room", "box1", "box2"), room.containerIdsInSubtree())
        assertEquals(listOf("box2"), tree.findNode("box2")!!.containerIdsInSubtree())
    }

    @Test
    fun emptyBoxOfBoxTypeIsStillAContainer() {
        val emptyBox = TreeNode("empty", "Nowe pudełko", isLocation = false, children = emptyList(), itemCount = 0, isBoxType = true)
        val plainItem = item("x")
        val r = loc("r", "Pokój", listOf(emptyBox, plainItem))
        assertEquals(listOf("r", "empty"), listOf(r).visibleRows(setOf("r")).map { it.node.id })
        assertEquals(listOf("empty"), listOf(r).searchContainers("nowe").map { it.node.id })
    }
}
