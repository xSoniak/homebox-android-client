// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.lab

import org.junit.Assert.*
import org.junit.Test
import pl.homebox.client.domain.model.*

class BatchTest {
    @Test fun queuedItemsRequireTheirOwnReceipts() {
        val old = Candidate(Frame(0,0,8,8), progress = Progress.QUEUED)
        val item = old.copy(receipts = listOf("create:a", "photos:a"))
        assertEquals(old, old.confirmed { true })
        assertEquals(item, item.confirmed { it in setOf("create:a", "photos:b") })
        assertEquals(Progress.SAVED, item.confirmed { true }.progress)
        assertEquals(Progress.SAVED, item.copy(receipts = listOf("photos:a")).confirmed { true }.progress)
        assertEquals(Progress.PHOTO_ERROR, item.copy(progress = Progress.PHOTO_ERROR).confirmed { true }.progress)
    }
    @Test fun previousQueueRetainsFramesAndDestination() {
        val old = """{"photo":"a","cut":false,"sensitive":true,"parent":"box","ready":true,
            "frames":[{"frame":{"x":2,"y":3,"w":8,"h":10},"key":"b","title":"Test","progress":"QUEUED"}]}"""
        val batch = batchJson.decodeFromString<Batch>(old)
        assertEquals("box", batch.parent)
        assertEquals("Test", batch.frames.single().title)
        assertTrue(batch.complete)
    }

    @Test fun destinationsIncludeEmptyBoxesAndOrdinaryItems() {
        val box = TreeNode("b", "Pudełko", false, emptyList(), 0)
        val item = box.copy(id = "i", name = "Telefon")
        val tree = listOf(TreeNode("l", "Pokój", true, listOf(box, item), 2))
        assertEquals(listOf(0, 1, 1), tree.destinationRows("").map { it.depth })
        assertEquals("Pokój", tree.destinationRows("pudelko").single().pathText)
        assertEquals("b", tree.destinationRows("PUD").single().node.id)
        assertEquals(1, tree.allContainerRows().size)
    }

    @Test fun onlySuccessfulSessionsCanBeDiscardedAutomatically() {
        val item = Candidate(Frame(0, 0, 10, 10), progress = Progress.SAVED)
        val batch = Batch(ready = true)
        assertFalse(batch.complete)
        for (status in Progress.entries) {
            val current = batch.copy(frames = listOf(item, item.copy(progress = status)))
            assertEquals(status in setOf(Progress.SAVED, Progress.QUEUED), current.complete)
            assertFalse(current.copy(ready = false).complete)
        }
    }
}
