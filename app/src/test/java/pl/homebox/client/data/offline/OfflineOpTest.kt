// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.offline

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.homebox.client.domain.model.EntityForm

class OfflineOpTest {

    @Test
    fun replacementOnlyForSameQuantityTarget() {
        val next = OfflineOp.Quantity("a", 7.0)
        assertTrue(next.supersedes(OfflineOp.Quantity("a", 6.0)))
        assertTrue(!next.supersedes(OfflineOp.Quantity("b", 6.0)))
        assertTrue(!next.supersedes(OfflineOp.Archive("a", true)))
        assertTrue(!next.supersedes(null))
    }

    @Test
    fun uncertainCreatesAndUploadsRequireConfirmation() {
        assertTrue(OfflineOp.Create("local-a", EntityForm(name = "A")).needsConfirmation())
        assertTrue(OfflineOp.CreateTag("local-b", "B").needsConfirmation())
        assertTrue(OfflineOp.Photos("id", emptyList(), false).needsConfirmation())
        assertTrue(!OfflineOp.Quantity("id", 1.0).needsConfirmation())
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun itemInsideOfflineBoxGetsRealParentId() {
        val box = LocalIds.new()
        val tag = LocalIds.new()
        val item = OfflineOp.Create(LocalIds.new(), EntityForm(name = "Kabel", parentId = box, tagIds = setOf(tag, "real-tag")))
        assertTrue(LocalIds.isLocal(item.referencedIds().first { it == box }))

        val afterBox = item.remap(box, "server-box")
        assertEquals("server-box", afterBox.form.parentId)
        val afterTag = afterBox.remap(tag, "server-tag")
        assertEquals(setOf("server-tag", "real-tag"), afterTag.form.tagIds)
        assertTrue(afterTag.referencedIds().none { LocalIds.isLocal(it) })
    }

    @Test
    fun deletedLocalBoxMovesContentUp() {
        val box = LocalIds.new()
        val op = OfflineOp.Create(LocalIds.new(), EntityForm(name = "x", parentId = box))
        assertEquals(null, op.remap(box, null).form.parentId)
    }

    @Test
    fun opsSurviveSerialization() {
        val ops: List<OfflineOp> = listOf(
            OfflineOp.Create("local-1", EntityForm(name = "Pudełko", quantity = "2")),
            OfflineOp.Update("id", EntityForm(name = "a"), EntityForm(name = "b")),
            OfflineOp.Quantity("id", 4.0),
            OfflineOp.Delete("id", "parent", true),
            OfflineOp.Photos("id", listOf(PendingPhoto("/p/1.jpg", "zdjecie.jpg", "image/jpeg")), true),
            OfflineOp.CreateTag("local-2", "Elektronika"),
            OfflineOp.Move(listOf("a", "b"), "box"),
            OfflineOp.Archive("id", archived = true),
        )
        ops.forEach { op ->
            val text = json.encodeToString(OfflineOp.serializer(), op)
            assertEquals(op, json.decodeFromString(OfflineOp.serializer(), text))
        }
    }

    @Test
    fun moveIntoOfflineBoxGetsRealTarget() {
        val box = LocalIds.new()
        val item = LocalIds.new()
        val op = OfflineOp.Move(listOf("real-1", item), box)
        assertEquals(setOf("real-1", item, box), op.referencedIds())

        val afterBox = op.remap(box, "server-box")
        assertEquals("server-box", afterBox.parentId)
        val afterItem = afterBox.remap(item, "server-item")
        assertEquals(listOf("real-1", "server-item"), afterItem.ids)
        assertTrue(afterItem.referencedIds().none { LocalIds.isLocal(it) })
    }

    @Test
    fun archiveFollowsRealId() {
        val local = LocalIds.new()
        val op = OfflineOp.Archive(local, archived = false).remap(local, "server")
        assertEquals("server", op.id)
        assertEquals(false, op.archived)
    }

    @Test
    fun bulkOpsSurviveSerializationAndRemap() {
        val local = LocalIds.new()
        val localTag = LocalIds.new()
        val ops = listOf<OfflineOp>(
            OfflineOp.Tags(listOf("a", local), add = setOf(localTag), remove = setOf("old")),
            OfflineOp.QuantityMany(listOf("a", local), 3.0),
            OfflineOp.ArchiveMany(listOf("a", local), archived = true),
        )
        for (op in ops) {
            val decoded = json.decodeFromString(OfflineOp.serializer(), json.encodeToString(OfflineOp.serializer(), op))
            assertEquals(op, decoded)
            assertTrue(local in decoded.referencedIds())
            val remapped = decoded.remap(local, "server")
            assertTrue("server" in remapped.referencedIds())
            assertTrue(local !in remapped.referencedIds())
        }
        val tags = (ops[0] as OfflineOp.Tags).remap(localTag, "server-tag")
        assertEquals(setOf("server-tag"), tags.add)
        // Usunięty obiekt (remap na null) wypada z listy.
        assertEquals(listOf("a"), (ops[1].remap(local, null) as OfflineOp.QuantityMany).ids)
    }
}
