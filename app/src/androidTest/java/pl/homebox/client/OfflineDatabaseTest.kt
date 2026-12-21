// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client

import android.content.Context
import pl.homebox.client.data.remote.dto.EntityDto
import pl.homebox.client.data.remote.dto.EntitySummaryDto
import pl.homebox.client.data.remote.dto.EntityTypeDto
import pl.homebox.client.data.remote.dto.TagDto
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.homebox.client.data.local.db.OfflineDatabase
import pl.homebox.client.data.offline.OfflineOp
import pl.homebox.client.data.offline.OfflineStore
import pl.homebox.client.domain.model.EntityForm

class OfflineDatabaseTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun withStore(test: suspend (OfflineStore) -> Unit) = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, OfflineDatabase::class.java).build()
        try {
            test(OfflineStore(context, db, Json { encodeDefaults = true }))
        } finally {
            db.close()
        }
    }

    @Test
    fun detailLoadsAncestorsAndVisibleChildrenOnly() = withStore { store ->
        val room = EntitySummaryDto("room", name = "Room", entityType = EntityTypeDto("r", isLocation = true))
        val box = EntitySummaryDto("box", name = "Box", parent = room)
        val item = EntitySummaryDto("item", name = "Item", parent = box, thumbnailId = "image")
        store.saveSnapshot(
            listOf(room, box, item, item.copy(id = "archived", archived = true, thumbnailId = null)),
            emptyList(), emptyList(),
        )
        val cached = checkNotNull(store.entity("box"))
        assertEquals(listOf("room", "box"), cached.path.map { it.id })
        assertEquals("room", cached.detail.parent?.id)
        assertEquals(listOf("item"), cached.detail.children.map { it.id })
        assertEquals("Box", cached.detail.children.single().parentName)
        assertEquals(null, store.entity("room")?.detail?.parent)
        assertEquals(setOf("room", "box", "item"), store.staleDetailIds().toSet())
        assertEquals(listOf("item" to "image"), store.thumbnailTargets())
        store.enqueue(OfflineOp.Quantity("item", 5.0), "quantity") { store.applyQuantity("item", 5.0) }
        store.saveSnapshot(listOf(room, box, item), null, null)
        assertFalse("item" in store.staleDetailIds())
        assertEquals(5.0, checkNotNull(store.entity("item")).detail.quantity, 0.0)
    }

    @Test
    fun largeInventorySupportsBatchedLookupsAndTree() = withStore { store ->
        val room = EntitySummaryDto("room", name = "Room", entityType = EntityTypeDto("r", isLocation = true))
        val tag = TagDto("t", name = "Tag")
        val boxes = List(100) { EntitySummaryDto("b$it", name = "Box $it", parent = room) }
        val items = List(50_000) {
            EntitySummaryDto("i$it", name = "Item $it", parent = boxes[it % 100],
                quantity = 2.0, purchasePrice = 1.0, tags = listOf(tag))
        }
        store.saveSnapshot(listOf(room) + boxes + items, listOf(tag), emptyList())
        val tags = store.tagIdsOf(items.take(2000).map { it.id } + "missing")
        assertEquals(2001, tags.size)
        assertEquals(setOf("t"), tags["i1999"])
        assertEquals(emptySet<String>(), tags["missing"])
        assertEquals(50_100, store.tree().single().itemCount)
        assertEquals(100_000.0, store.valueSummary().total, 0.0)
        assertEquals(500, store.entity("b1")?.detail?.children?.size)
        assertEquals(listOf("room", "b99", "i49999"), store.entity("i49999")?.path?.map { it.id })
    }

    @Test
    fun migrationPreservesInventoryAndQueue() = runBlocking {
        val name = "migration-${java.util.UUID.randomUUID()}.db"
        try {
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
                // Schemat wersji 1 bez kolumny purchasePrice.
                db.execSQL(
                    """CREATE TABLE entities (
                        id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, parentId TEXT, typeId TEXT,
                        isLocation INTEGER NOT NULL, archived INTEGER NOT NULL, quantity REAL NOT NULL,
                        assetId TEXT, description TEXT, tagIds TEXT NOT NULL, thumbnailId TEXT,
                        createdAt TEXT, updatedAt TEXT, localOnly INTEGER NOT NULL, pending INTEGER NOT NULL
                    )"""
                )
                db.execSQL("CREATE INDEX index_entities_parentId ON entities(parentId)")
                db.execSQL("CREATE INDEX index_entities_assetId ON entities(assetId)")
                db.execSQL("CREATE TABLE details (id TEXT NOT NULL PRIMARY KEY, json TEXT NOT NULL, updatedAt TEXT)")
                db.execSQL("CREATE TABLE kv (key TEXT NOT NULL PRIMARY KEY, value TEXT NOT NULL)")
                db.execSQL(
                    """CREATE TABLE pending_ops (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, createdAt INTEGER NOT NULL,
                        label TEXT NOT NULL, payload TEXT NOT NULL, error TEXT, attempts INTEGER NOT NULL
                    )"""
                )
                db.execSQL("INSERT INTO entities VALUES ('a','A',NULL,NULL,0,0,7,NULL,NULL,'',NULL,NULL,NULL,0,1)")
                db.execSQL("INSERT INTO pending_ops VALUES (1,0,'quantity','original',NULL,0)")
                db.version = 1
            }
            val migrated = Room.databaseBuilder(context, OfflineDatabase::class.java, name)
                .addMigrations(OfflineDatabase.MIGRATION_1_2).build()
            try {
                val entity = checkNotNull(migrated.entities().get("a"))
                assertEquals(7.0, entity.quantity, 0.0)
                assertEquals(0.0, entity.purchasePrice, 0.0)
                assertTrue(entity.pending)
                assertEquals("original", migrated.pendingOps().all().single().payload)
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun completingPreviousPatchKeepsLatestQuantity() = withStore { store ->
        store.enqueue(OfflineOp.Quantity("id", 1.0), "first")
        val sending = store.pendingOpIds().single()
        store.enqueue(OfflineOp.Quantity("id", 2.0), "next")
        store.removeOp(sending)
        val next = store.pendingOpIds().single()
        assertNotEquals(sending, next)
        assertEquals(OfflineOp.Quantity("id", 2.0), store.pendingOp(next)?.second)
    }

    @Test
    fun failedLocalChangeRollsBackQueueAndSnapshot() = withStore { store ->
        val op = OfflineOp.Create("local-id", EntityForm(name = "Test"))
        val result = runCatching {
            store.enqueue(op, "create") {
                store.applyCreate(op.localId, op.form)
                error("rollback")
            }
        }
        assertEquals("rollback", result.exceptionOrNull()?.message)
        assertFalse(store.hasAnyOps())
        assertFalse(store.exists(op.localId))
    }

    @Test
    fun unconfirmedUploadIsPreservedButNotScheduled() = withStore { store ->
        store.enqueue(OfflineOp.CreateTag("local-tag", "Test"), "tag")
        val id = store.pendingOpIds().single()
        assertTrue(store.setError(id, "unconfirmed"))
        assertTrue(store.hasAnyOps())
        assertFalse(store.hasPending())
        assertTrue(store.setError(id, null))
        assertTrue(store.hasPending())
    }

    @Test
    fun serverDetailCannotOverwritePendingNotes() = withStore { store ->
        store.saveSnapshot(listOf(EntitySummaryDto("item", name = "Item")), null, null)
        val old = EntityDto("item", name = "Item", notes = "old")
        assertTrue(store.saveDetail(old))
        val form = EntityForm(name = "Item", notes = "edited")
        store.enqueue(OfflineOp.Update("item", form.copy(notes = "old"), form), "edit") {
            store.applyUpdate("item", form)
        }
        assertFalse(store.saveDetail(old))
        assertEquals("edited", store.entity("item")?.detail?.notes)
    }

    @Test
    fun discardingTagRemovesItFromQueueAndCacheAfterRefresh() = withStore { store ->
        val tag = "local-tag"
        store.enqueue(OfflineOp.CreateTag(tag, "Tag"), "tag") { store.addLocalTag(tag, "Tag") }
        val opId = store.pendingOpIds().single()
        val form = EntityForm(name = "Item", tagIds = setOf(tag))
        store.enqueue(OfflineOp.Create("local-item", form), "item") { store.applyCreate("local-item", form) }
        store.discardTag(tag, opId)
        store.saveTags(emptyList())
        assertTrue(store.tags().isEmpty())
        assertTrue(checkNotNull(store.entity("local-item")).detail.tags.isEmpty())
        val op = store.pendingOp(store.pendingOpIds().single())?.second as OfflineOp.Create
        assertTrue(op.form.tagIds.isEmpty())
    }

    @Test
    fun latestQuantitySurvivesReopeningDatabase() = runBlocking {
        val name = "quantity-${java.util.UUID.randomUUID()}"
        suspend fun withReopenedDatabase(block: suspend (OfflineDatabase) -> Unit) {
            val db = Room.databaseBuilder(context, OfflineDatabase::class.java, name).build()
            try { block(db) } finally { db.close() }
        }
        try {
            withReopenedDatabase { db ->
                val store = OfflineStore(context, db, Json)
                store.saveSnapshot(listOf(EntitySummaryDto("item", name = "Item")), null, null)
                for (qty in listOf(2.0, 3.0, 4.0)) {
                    store.enqueue(OfflineOp.Quantity("item", qty), "qty") { store.applyQuantity("item", qty) }
                }
            }
            withReopenedDatabase { db ->
                val store = OfflineStore(context, db, Json)
                assertEquals(4.0, store.entity("item")?.detail?.quantity)
                assertEquals(OfflineOp.Quantity("item", 4.0), store.pendingOp(store.pendingOpIds().single())?.second)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
