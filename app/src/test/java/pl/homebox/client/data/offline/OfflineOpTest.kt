package pl.homebox.client.data.offline

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.homebox.client.domain.model.EntityForm

class OfflineOpTest {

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
}
