// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.homebox.client.domain.model.Tag

class TagTreeTest {
    private fun tag(id: String, parent: String? = null) = Tag(id, id, null, parent)
    private val tree = TagTree(listOf(tag("Lamp", "Lighting"), tag("Art"), tag("Lighting", "Art"), tag("Other")))

    @Test fun collapseOnlyHidesDescendants() {
        assertEquals(listOf("Art", "Lighting", "Other"), tree.visible("", setOf("Lighting")).map { it.tag.id })
        assertEquals(listOf("Art", "Other"), tree.visible("", setOf("Art")).map { it.tag.id })
    }

    @Test fun searchRevealsPathThroughCollapsedBranches() {
        val result = tree.visible(" LAMP ", setOf("Art"))
        assertEquals(listOf("Art", "Lighting", "Lamp"), result.map { it.tag.id })
        assertEquals(listOf(0, 1, 2), result.map { it.depth })
        assertEquals(setOf("Art", "Lighting"), tree.ancestors(listOf("Lamp")))
    }

    @Test fun missingParentsAndCyclesRemainAccessible() {
        val tags = listOf(tag("A", "B"), tag("B", "A"), tag("C", "missing"), tag("D", "D"))
        val result = TagTree(tags).visible("", emptySet())
        assertEquals(tags.map { it.id }, result.map { it.tag.id }.sorted())
    }

    @Test fun deepPathsAreComplete() {
        val tags = (1..100).map { tag(it.toString(), (it - 1).toString()) }
        assertEquals(99, TagTree(tags).visible("100", emptySet()).last().depth)
    }
}
