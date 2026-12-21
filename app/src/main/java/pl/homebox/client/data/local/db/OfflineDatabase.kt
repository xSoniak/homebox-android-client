// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.local.db

import pl.homebox.client.domain.model.FlatEntity
import pl.homebox.client.domain.model.ValueEntity
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/*
 * Lokalna kopia danych z serwera (do pracy bez internetu) i kolejka zmian
 * zrobionych offline, które czekają na wysłanie.
 */

/** Jeden przedmiot / pudełko / lokalizacja – to, co widać na listach i w drzewie. */
@Entity(tableName = "entities", indices = [Index("parentId"), Index("assetId")])
data class EntityRow(
    @PrimaryKey val id: String,
    val name: String,
    val parentId: String?,
    val typeId: String?,
    val isLocation: Boolean,
    val archived: Boolean,
    val quantity: Double,
    val assetId: String?,
    val description: String?,
    /** ID tagów rozdzielone przecinkami. */
    val tagIds: String,
    val thumbnailId: String?,
    val createdAt: String?,
    val updatedAt: String?,
    /** Utworzony w telefonie bez połączenia – jeszcze go nie ma na serwerze. */
    val localOnly: Boolean = false,
    /** Ma zmiany, które czekają na wysłanie. */
    val pending: Boolean = false,
    /** Cena zakupu (za sztukę) – do podsumowania wartości. */
    @ColumnInfo(defaultValue = "0")
    val purchasePrice: Double = 0.0,
) {
    val tagIdList: List<String> get() = tagIds.split(',').filter { it.isNotBlank() }
}

/** Pełne szczegóły encji (surowy JSON z GET /entities/{id}). */
@Entity(tableName = "details")
data class DetailRow(
    @PrimaryKey val id: String,
    val json: String,
    /** updatedAt encji w chwili pobrania – do wykrywania nieaktualnych kopii. */
    val updatedAt: String?,
)

/** Drobne dane: tagi, typy, czas ostatniej aktualizacji… */
@Entity(tableName = "kv")
data class KeyValueRow(
    @PrimaryKey val key: String,
    val value: String,
)

/** Zmiana zrobiona offline, czekająca na wysłanie na serwer (w kolejności id). */
@Entity(tableName = "pending_ops")
data class PendingOpRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    /** Opis dla użytkownika, np. „Nowy: Kabel HDMI”. */
    val label: String,
    /** JSON z [pl.homebox.client.data.offline.OfflineOp]. */
    val payload: String,
    /** Powód wstrzymania automatycznych prób, w tym brak potwierdzenia zapisu. */
    val error: String? = null,
    val attempts: Int = 0,
) {
    val failed: Boolean get() = error != null
}

data class ThumbnailTarget(val id: String, val thumbnailId: String)
data class EntityTags(val id: String, val tagIds: String)

@Dao
interface EntityDao {
    @Query("SELECT * FROM entities")
    suspend fun all(): List<EntityRow>

    @Query("SELECT id, name, parentId, isLocation, archived, typeId FROM entities")
    suspend fun treeRows(): List<FlatEntity>

    @Query("SELECT id, name, parentId, isLocation, archived, quantity, purchasePrice AS price FROM entities WHERE archived = 0")
    suspend fun values(): List<ValueEntity>

    @Query("SELECT id FROM entities WHERE pending = 1 OR localOnly = 1")
    suspend fun pendingIds(): List<String>

    @Query("SELECT id, tagIds FROM entities WHERE id IN (:ids)")
    suspend fun tagsFor(ids: List<String>): List<EntityTags>

    @Query("SELECT id, thumbnailId FROM entities WHERE localOnly = 0 AND thumbnailId IS NOT NULL")
    suspend fun thumbnails(): List<ThumbnailTarget>

    @Query("""
        SELECT e.id FROM entities e LEFT JOIN details d ON d.id = e.id
        WHERE e.localOnly = 0 AND e.pending = 0 AND e.archived = 0
        AND (d.id IS NULL OR d.updatedAt IS NOT e.updatedAt)
    """)
    suspend fun staleDetailIds(): List<String>

    @Query("SELECT * FROM entities WHERE id = :id")
    suspend fun get(id: String): EntityRow?

    @Query("SELECT * FROM entities WHERE parentId = :parentId")
    suspend fun children(parentId: String): List<EntityRow>

    @Query("SELECT * FROM entities WHERE assetId = :assetId LIMIT 1")
    suspend fun byAssetId(assetId: String): EntityRow?

    @Query("SELECT COUNT(*) FROM entities WHERE localOnly = 0")
    fun observeCount(): Flow<Int>

    @Upsert
    suspend fun upsert(row: EntityRow)

    @Upsert
    suspend fun upsertAll(rows: List<EntityRow>)

    @Query("DELETE FROM entities WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE entities SET parentId = :newParent WHERE parentId = :oldParent")
    suspend fun reparent(oldParent: String, newParent: String?)

    @Query("DELETE FROM entities WHERE localOnly = 0 AND pending = 0")
    suspend fun deleteSynced()

    /**
     * Podmienia kopię na świeżą z serwera. Wiersze z niewysłanymi zmianami zostają
     * (żeby nie zniknęło to, co użytkownik dodał lub zmienił offline).
     */
    @Transaction
    suspend fun replaceSynced(rows: List<EntityRow>, keepIds: Set<String>) {
        deleteSynced()
        upsertAll(rows.filter { it.id !in keepIds })
    }

    @Query("UPDATE entities SET pending = 0")
    suspend fun clearPendingFlags()
}

@Dao
interface DetailDao {
    @Query("SELECT * FROM details WHERE id = :id")
    suspend fun get(id: String): DetailRow?

    @Query("SELECT COUNT(*) FROM details")
    fun observeCount(): Flow<Int>

    @Upsert
    suspend fun upsert(row: DetailRow)

    @Query("DELETE FROM details WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM details WHERE id NOT IN (SELECT id FROM entities)")
    suspend fun deleteOrphans()
}

@Dao
interface KeyValueDao {
    @Query("SELECT value FROM kv WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Query("SELECT value FROM kv WHERE `key` = :key")
    fun observe(key: String): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: KeyValueRow)
}

@Dao
interface PendingOpDao {
    @Query("SELECT * FROM pending_ops ORDER BY id")
    suspend fun all(): List<PendingOpRow>

    @Query("SELECT * FROM pending_ops ORDER BY id")
    fun observeAll(): Flow<List<PendingOpRow>>

    @Query("SELECT COUNT(*) FROM pending_ops")
    suspend fun count(): Int

    /** Zmiany czekające na wysłanie (bez tych, które serwer odrzucił). */
    @Query("SELECT COUNT(*) FROM pending_ops WHERE error IS NULL")
    suspend fun countActive(): Int

    @Query("SELECT * FROM pending_ops WHERE id = :id")
    suspend fun get(id: Long): PendingOpRow?

    @Insert
    suspend fun insert(row: PendingOpRow): Long

    @Update
    suspend fun update(row: PendingOpRow)

    @Query("DELETE FROM pending_ops WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE pending_ops SET error = :message WHERE id = :id")
    suspend fun setError(id: Long, message: String?): Int

    @Query("SELECT * FROM pending_ops ORDER BY id DESC LIMIT 1")
    suspend fun last(): PendingOpRow?
}

@Database(
    entities = [EntityRow::class, DetailRow::class, KeyValueRow::class, PendingOpRow::class],
    version = 2,
    exportSchema = false,
)
abstract class OfflineDatabase : RoomDatabase() {
    abstract fun entities(): EntityDao
    abstract fun details(): DetailDao
    abstract fun keyValues(): KeyValueDao
    abstract fun pendingOps(): PendingOpDao

    companion object {
        /**
         * 1 → 2: cena zakupu w kopii encji. Migracja zamiast kasowania bazy – inaczej
         * aktualizacja aplikacji wyrzuciłaby zmiany czekające w kolejce offline.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entities ADD COLUMN purchasePrice REAL NOT NULL DEFAULT 0")
            }
        }
    }
}
