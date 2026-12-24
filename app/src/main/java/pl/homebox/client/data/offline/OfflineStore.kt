// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.offline

import androidx.core.content.edit

import android.content.Context
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import pl.homebox.client.data.local.db.DetailRow
import pl.homebox.client.data.local.db.EntityRow
import pl.homebox.client.data.local.db.KeyValueRow
import pl.homebox.client.data.local.db.OfflineDatabase
import pl.homebox.client.data.local.db.PendingOpRow
import pl.homebox.client.data.remote.dto.CustomFieldDto
import pl.homebox.client.data.remote.dto.EntityDto
import pl.homebox.client.data.remote.dto.EntitySummaryDto
import pl.homebox.client.data.remote.dto.EntityTypeDto
import pl.homebox.client.data.remote.dto.TagDto
import pl.homebox.client.data.remote.toDomain
import pl.homebox.client.domain.model.EntityDetail
import pl.homebox.client.domain.model.EntityForm
import pl.homebox.client.domain.model.TagChange
import pl.homebox.client.domain.model.ValueSummary
import pl.homebox.client.domain.model.computeValueSummary
import pl.homebox.client.domain.model.EntitySummary
import pl.homebox.client.domain.model.EntityType
import pl.homebox.client.domain.model.FieldType
import pl.homebox.client.domain.model.ItemQuery
import pl.homebox.client.domain.model.PathItem
import pl.homebox.client.domain.model.SortOrder
import pl.homebox.client.domain.model.Tag
import pl.homebox.client.domain.model.TreeNode
import pl.homebox.client.domain.model.buildTree
import pl.homebox.client.domain.model.normalizedForSearch
import pl.homebox.client.util.polishOrderBy
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Szczegóły odczytane z kopii w telefonie. */
data class CachedEntity(
    val detail: EntityDetail,
    val path: List<PathItem>,
    /** Brak pełnych szczegółów w kopii – pokazujemy tylko to, co było na liście. */
    val isPartial: Boolean,
    /** Czeka na wysłanie (dodany albo zmieniony offline). */
    val isPendingSync: Boolean,
)

/** Obiekt, dla którego drukujemy etykietę (z kopii w telefonie). */
data class LabelSource(
    val id: String,
    val name: String,
    val assetId: String?,
    val isLocation: Boolean,
    val typeName: String?,
    /** Nazwy miejsc od najwyższego (np. „Garaż”, „Regał”). */
    val path: List<String>,
    /** Dodany offline – nie ma jeszcze ID na serwerze, więc kod QR byłby błędny. */
    val localOnly: Boolean,
)

data class OfflineStats(val entities: Int, val details: Int, val lastSnapshot: Instant?)

/**
 * Kopia danych z serwera w telefonie + kolejka zmian zrobionych offline.
 * Wszystko, co pokazują ekrany bez połączenia, pochodzi stąd.
 */
@Singleton
class OfflineStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: OfflineDatabase,
    private val json: Json,
) {
    internal val access = CollectionAccess()

    private val entities = db.entities()
    private val details = db.details()
    private val kv = db.keyValues()
    private val ops = db.pendingOps()

    private val _queueChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    /** Sygnał „w kolejce pojawiła się nowa zmiana” – SyncManager próbuje ją wysłać. */
    val queueChanged: SharedFlow<Unit> = _queueChanged.asSharedFlow()

    // ------------------------------------------------------------------ zapis kopii

    /** Zapisuje pełną listę encji, tagi i typy pobrane z serwera. */
    suspend fun saveSnapshot(
        all: List<EntitySummaryDto>,
        tags: List<TagDto>?,
        types: List<EntityTypeDto>?,
    ) {
        db.withTransaction {
            // Odczyt oczekujących ID i podmiana kopii muszą widzieć ten sam stan kolejki.
            entities.replaceSynced(all.map { it.toRow() }, entities.pendingIds().toSet())
            tags?.let { putJson(KEY_TAGS, ListSerializer(TagDto.serializer()), mergeLocalTags(it)) }
            types?.let { putJson(KEY_TYPES, ListSerializer(EntityTypeDto.serializer()), it) }
            kv.put(KeyValueRow(KEY_SNAPSHOT_AT, Instant.now().toString()))
        }
        details.deleteOrphans()
    }

    suspend fun saveDetail(dto: EntityDto): Boolean = db.withTransaction {
        val row = entities.get(dto.id)
        if (row?.pending == true || row?.localOnly == true) return@withTransaction false
        writeDetail(dto)
        true
    }

    private suspend fun writeDetail(dto: EntityDto) {
        details.upsert(DetailRow(dto.id, json.encodeToString(EntityDto.serializer(), dto), dto.updatedAt))
    }

    suspend fun saveTags(tags: List<TagDto>) = db.withTransaction {
        putJson(KEY_TAGS, ListSerializer(TagDto.serializer()), mergeLocalTags(tags))
    }

    suspend fun saveTypes(types: List<EntityTypeDto>) =
        putJson(KEY_TYPES, ListSerializer(EntityTypeDto.serializer()), types)

    /** Encje, których kopia szczegółów jest nieaktualna lub jej brak (do pobrania w tle). */
    suspend fun staleDetailIds(): List<String> = entities.staleDetailIds()

    suspend fun thumbnailTargets(): List<Pair<String, String>> =
        entities.thumbnails().map { it.id to it.thumbnailId }

    fun observeStats(): Flow<OfflineStats> = combine(
        entities.observeCount(),
        details.observeCount(),
        kv.observe(KEY_SNAPSHOT_AT),
    ) { e, d, at -> OfflineStats(e, d, at?.let { runCatching { Instant.parse(it) }.getOrNull() }) }

    suspend fun hasSnapshot(): Boolean = kv.get(KEY_SNAPSHOT_AT) != null

    /** Czas zapisu kopii offline – emituje przy każdym nowym pobraniu (także pierwszym po zalogowaniu). */
    fun observeSnapshotAt(): Flow<String?> = kv.observe(KEY_SNAPSHOT_AT)

    // ------------------------------------------------------------------ odczyt

    suspend fun types(): List<EntityType> = typeDtos().map { it.toDomain() }

    suspend fun tags(): List<Tag> = tagDtos().map { it.toDomain() }.sortedWith(polishOrderBy { it.name })

    suspend fun tree(): List<TreeNode> = withContext(Dispatchers.Default) {
        buildTree(entities.treeRows())
    }

    suspend fun exists(id: String): Boolean = entities.get(id) != null

    suspend fun idByAssetId(assetId: String): String? = entities.byAssetId(assetId)?.id

    suspend fun typeIdOf(id: String): String? = entities.get(id)?.typeId

    /**
     * Wszystko, co leży w [id] – na każdym poziomie, także zarchiwizowane.
     * Kolejność: najpierw najgłębiej położone (można je usuwać po kolei). Para = (ID, nazwa).
     */
    suspend fun descendants(id: String): List<Pair<String, String>> {
        val children = entities.treeRows().groupBy { it.parentId }
        val out = mutableListOf<Pair<String, String>>()
        val seen = mutableSetOf(id)
        fun visit(parent: String) {
            for (child in children[parent].orEmpty()) {
                if (!seen.add(child.id)) continue
                visit(child.id)
                out += child.id to child.name
            }
        }
        visit(id)
        return out
    }

    /** Zarchiwizowane przedmioty, pudełka i lokalizacje (zakładka „Archiwum”). */
    suspend fun archived(): List<EntitySummary> = withContext(Dispatchers.Default) {
        val all = entities.all()
        toSummaries(all.filter { it.archived }, all).sortedWith(polishOrderBy { it.name })
    }

    /** Dane do etykiet: nazwa, numer zasobu i ścieżka „gdzie leży” – wszystko z kopii w telefonie. */
    suspend fun labelSources(ids: List<String>): List<LabelSource> {
        val all = entities.all()
        val byId = all.associateBy { it.id }
        val types = typeDtos().associateBy { it.id }
        return ids.mapNotNull { id ->
            val row = byId[id] ?: return@mapNotNull null
            val path = buildList {
                var parent = row.parentId?.let { byId[it] }
                var guard = 0
                while (parent != null && guard++ < 64) {
                    add(0, parent.name)
                    parent = parent.parentId?.let { byId[it] }
                }
            }
            LabelSource(
                id = row.id,
                name = row.name,
                assetId = row.assetId,
                isLocation = row.isLocation,
                typeName = row.typeId?.let { types[it]?.name },
                path = path,
                localOnly = row.localOnly,
            )
        }
    }

    /** Lista przedmiotów bez serwera: wyszukiwanie, filtry i sortowanie w telefonie. */
    suspend fun searchItems(query: ItemQuery): List<EntitySummary> = withContext(Dispatchers.Default) {
        val all = entities.all()
        val tagsById = tagDtos().associateBy { it.id }
        val text = query.text.trim().removePrefix("#").normalizedForSearch()
        val parents = query.parentIds.toSet()
        val result = all.asSequence()
            .filter { !it.archived && !it.isLocation }
            .filter { parents.isEmpty() || it.parentId in parents }
            .filter { row ->
                if (query.tagIds.isEmpty()) true
                else if (query.matchAllTags) row.tagIdList.containsAll(query.tagIds)
                else row.tagIdList.any { it in query.tagIds }
            }
            .filter { row ->
                text.isEmpty() || listOfNotNull(row.name, row.description, row.assetId)
                    .plus(row.tagIdList.mapNotNull { tagsById[it]?.name })
                    .any { it.normalizedForSearch().contains(text) }
            }
            .toList()
        val summaries = toSummaries(result, all)
        when (query.sort) {
            SortOrder.NAME_ASC -> summaries.sortedWith(polishOrderBy { it.name })
            SortOrder.NAME_DESC -> summaries.sortedWith(polishOrderBy<EntitySummary> { it.name }.reversed())
            SortOrder.UPDATED_DESC -> summaries.sortedByDescending { it.updatedAt.orEmpty() }
            SortOrder.CREATED_DESC -> {
                val created = result.associate { it.id to it.createdAt.orEmpty() }
                summaries.sortedByDescending { created[it.id] }
            }
            SortOrder.ASSET_ID_ASC -> summaries.sortedBy { it.assetId ?: "~" }
        }
    }

    /** Szczegóły z kopii: pełne (jeśli były pobrane) albo podstawowe z listy. */
    suspend fun entity(id: String): CachedEntity? = withContext(Dispatchers.Default) {
        // Indeksy id i parentId ograniczają odczyt do ścieżki i bezpośredniej zawartości.
        val row = entities.get(id) ?: return@withContext null
        val pathRows = mutableListOf(row)
        val seen = mutableSetOf(id)
        while (pathRows.size < 64) {
            val parentId = pathRows.last().parentId ?: break
            if (!seen.add(parentId)) break
            pathRows += entities.get(parentId) ?: break
        }
        val children = entities.children(id).filterNot { it.archived }
        val summaries = toSummaries(children + listOfNotNull(pathRows.getOrNull(1)), pathRows)
        val dto = details.get(id)?.let { runCatching { json.decodeFromString(EntityDto.serializer(), it.json) }.getOrNull() }
        val types = typeDtos().associateBy { it.id }
        val tags = tagDtos().associateBy { it.id }
        val base: EntityDetail = dto?.toDomain() ?: EntityDto(id = id, name = row.name).toDomain()
        val detail = base.copy(
            name = row.name,
            quantity = row.quantity,
            description = row.description?.takeIf { it.isNotBlank() } ?: base.description,
            assetId = row.assetId ?: base.assetId,
            archived = row.archived,
            type = row.typeId?.let { types[it]?.toDomain() } ?: base.type,
            parent = summaries.getOrNull(children.size),
            tags = row.tagIdList.mapNotNull { tags[it]?.toDomain() },
            children = summaries.take(children.size)
                .sortedWith(compareByDescending<EntitySummary> { it.isLocation }.then(polishOrderBy { it.name })),
        )
        val path = pathRows.asReversed().map { PathItem(it.id, it.name) }
        CachedEntity(detail, path, isPartial = dto == null, isPendingSync = row.pending || row.localOnly)
    }

    // ------------------------------------------------------------------ zmiany offline

    /** Nowy obiekt dodany offline – od razu widoczny na listach, w drzewie i w szczegółach. */
    suspend fun applyCreate(localId: String, form: EntityForm) {
        val now = Instant.now().toString()
        val type = typeDtos().firstOrNull { it.id == form.typeId }
        entities.upsert(
            EntityRow(
                id = localId,
                name = form.name.trim(),
                parentId = form.parentId,
                typeId = form.typeId,
                isLocation = type?.isLocation == true,
                archived = false,
                quantity = form.quantityValue ?: 1.0,
                assetId = null,
                description = form.description.trim().ifEmpty { null },
                tagIds = form.tagIds.joinToString(","),
                thumbnailId = null,
                createdAt = now,
                updatedAt = now,
                localOnly = true,
                pending = true,
                purchasePrice = form.priceValue ?: 0.0,
            )
        )
        writeDetail(EntityDto(id = localId, name = form.name.trim(), createdAt = now, updatedAt = now).withForm(form))
    }

    suspend fun applyUpdate(id: String, form: EntityForm) {
        val row = entities.get(id) ?: return
        val type = typeDtos().firstOrNull { it.id == form.typeId }
        entities.upsert(
            row.copy(
                name = form.name.trim(),
                parentId = form.parentId,
                typeId = form.typeId ?: row.typeId,
                isLocation = type?.isLocation ?: row.isLocation,
                quantity = form.quantityValue ?: row.quantity,
                description = form.description.trim().ifEmpty { null },
                tagIds = form.tagIds.joinToString(","),
                pending = true,
                purchasePrice = form.priceValue ?: row.purchasePrice,
            )
        )
        val dto = details.get(id)?.let { runCatching { json.decodeFromString(EntityDto.serializer(), it.json) }.getOrNull() }
        if (dto != null) writeDetail(dto.withForm(form))
    }

    suspend fun applyQuantity(id: String, quantity: Double, pending: Boolean = true) {
        val row = entities.get(id) ?: return
        entities.upsert(row.copy(quantity = quantity, pending = row.pending || pending))
    }

    /** Nowe miejsce obiektu. pending = false, gdy zmiana jest już na serwerze. */
    suspend fun applyMove(id: String, parentId: String, pending: Boolean = true) {
        val row = entities.get(id) ?: return
        entities.upsert(row.copy(parentId = parentId, pending = row.pending || pending))
        val dto = details.get(id)?.let { runCatching { json.decodeFromString(EntityDto.serializer(), it.json) }.getOrNull() }
        val parent = entities.get(parentId)
        if (dto != null) writeDetail(dto.copy(parent = parent?.let { EntitySummaryDto(id = it.id, name = it.name) }))
    }

    /** Archiwum: zarchiwizowane znikają z list i drzewa, ale zostają w zakładce „Archiwum”. */
    suspend fun applyArchived(id: String, archived: Boolean, pending: Boolean = true) {
        val row = entities.get(id) ?: return
        entities.upsert(row.copy(archived = archived, pending = row.pending || pending))
        val dto = details.get(id)?.let { runCatching { json.decodeFromString(EntityDto.serializer(), it.json) }.getOrNull() }
        if (dto != null) writeDetail(dto.copy(archived = archived))
    }

    /** Wartość inwentarza z kopii w telefonie (działa też offline). */
    suspend fun valueSummary(): ValueSummary = withContext(Dispatchers.Default) {
        computeValueSummary(entities.values())
    }

    /** Waluta kolekcji (kod ISO, np. PLN) zapamiętana przy ostatnim połączeniu. */
    suspend fun currency(): String? = kv.get(KEY_CURRENCY)

    suspend fun saveCurrency(code: String) = kv.put(KeyValueRow(KEY_CURRENCY, code))

    /** Aktualne tagi obiektów z kopii w telefonie (ID obiektu → ID tagów). */
    suspend fun tagIdsOf(ids: Collection<String>): Map<String, Set<String>> {
        val tags = ids.associateWithTo(mutableMapOf()) { emptySet<String>() }
        // Zostaw zapas względem limitu parametrów SQLite na starszych urządzeniach.
        for (chunk in ids.distinct().chunked(900)) {
            for (row in entities.tagsFor(chunk)) {
                tags[row.id] = row.tagIds.split(',').filter { it.isNotBlank() }.toSet()
            }
        }
        return tags
    }

    /** Dopisuje/zdejmuje tagi. pending = false, gdy zmiana jest już na serwerze. */
    suspend fun applyTags(id: String, change: TagChange, pending: Boolean = true) {
        val row = entities.get(id) ?: return
        entities.upsert(row.copy(tagIds = change.applyTo(row.tagIdList).joinToString(","), pending = row.pending || pending))
        val dto = details.get(id)?.let { runCatching { json.decodeFromString(EntityDto.serializer(), it.json) }.getOrNull() }
        if (dto != null) {
            val tagsById = tagDtos().associateBy { it.id }
            writeDetail(dto.copy(tags = change.applyTo(dto.tags.map { it.id }).mapNotNull { tagsById[it] }))
        }
    }

    suspend fun applyDelete(id: String, moveChildrenTo: String?, moveChildren: Boolean) {
        if (moveChildren) entities.reparent(id, moveChildrenTo)
        entities.delete(id)
        details.delete(id)
    }

    /** Tag dodany offline (tymczasowe ID), od razu do wybrania w formularzu. */
    suspend fun addLocalTag(localId: String, name: String): Tag {
        val dto = TagDto(id = localId, name = name.trim())
        putJson(KEY_TAGS, ListSerializer(TagDto.serializer()), tagDtos() + dto)
        return dto.toDomain()
    }

    // ------------------------------------------------------------------ kolejka

    fun observeQueue(): Flow<List<QueuedOp>> = ops.observeAll().map { rows -> rows.map { it.toQueued() } }

    suspend fun queue(): List<QueuedOp> = ops.all().map { it.toQueued() }

    /** Czy w kolejce są zmiany do wysłania (nie licząc odrzuconych przez serwer). */
    suspend fun hasPending(): Boolean = ops.countActive() > 0

    suspend fun hasAnyOps(): Boolean = ops.count() > 0

    /** Kolejka w surowej postaci (dla SyncManagera). */
    suspend fun pendingOpIds(): List<Long> = ops.all().map { it.id }

    suspend fun pendingOp(id: Long): Pair<PendingOpRow, OfflineOp?>? = ops.get(id)?.let { it to decode(it) }

    suspend fun enqueue(op: OfflineOp, label: String) = enqueue(op, label) { Unit }

    /** Kopia i kolejka muszą zmienić się razem, również po anulowaniu lub błędzie zapisu. */
    suspend fun <T> enqueue(op: OfflineOp, label: String, applyLocal: suspend () -> T): T {
        val result = db.withTransaction {
            val previous = if (op is OfflineOp.Quantity) ops.last() else null
            // Nowy ID chroni nowszą ilość przed usunięciem po zakończeniu starszego PATCH.
            ops.insert(PendingOpRow(createdAt = System.currentTimeMillis(), label = label, payload = encode(op)))
            if (previous != null && !previous.failed && op.supersedes(decode(previous))) ops.delete(previous.id)
            applyLocal()
        }
        _queueChanged.tryEmit(Unit)
        return result
    }

    // Only successful execution confirms a batch entry. Discarding an op never does.
    suspend fun confirmReceipt(op: OfflineOp) {
        val key = when (op) {
            is OfflineOp.Create -> op.receipt
            is OfflineOp.Photos -> op.receipt
            else -> null
        } ?: return
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences("lab_queue", Context.MODE_PRIVATE)
            if (prefs.contains(key)) prefs.edit(commit = true) { putBoolean(key, true) }
        }
    }

    suspend fun removeOp(id: Long) {
        ops.get(id)?.let { row -> decode(row)?.let(::deleteFilesOf) }
        ops.delete(id)
    }

    suspend fun markFailed(id: Long, message: String) {
        val row = ops.get(id) ?: return
        ops.update(row.copy(error = message, attempts = row.attempts + 1))
    }

    suspend fun updateOp(id: Long, op: OfflineOp) {
        val row = ops.get(id) ?: return
        ops.update(row.copy(payload = encode(op)))
    }

    suspend fun setError(id: Long, message: String?): Boolean = ops.setError(id, message) == 1

    /**
     * Obiekt dodany offline dostał prawdziwe ID na serwerze – podmień je w kopii
     * i we wszystkich zmianach czekających w kolejce.
     */
    suspend fun remap(localId: String, serverId: String) {
        db.withTransaction {
            ops.all().forEach { row ->
                val op = decode(row) ?: return@forEach
                if (localId in op.referencedIds()) ops.update(row.copy(payload = encode(op.remap(localId, serverId))))
            }
            entities.get(localId)?.let { row ->
                entities.delete(localId)
                entities.upsert(row.copy(id = serverId, localOnly = false))
            }
            entities.reparent(localId, serverId)
            details.get(localId)?.let { d ->
                details.delete(localId)
                details.upsert(d.copy(id = serverId, json = d.json.replace(localId, serverId)))
            }
            val tags = tagDtos()
            if (tags.any { it.id == localId }) {
                putJson(KEY_TAGS, ListSerializer(TagDto.serializer()), tags.map { if (it.id == localId) it.copy(id = serverId) else it })
                entities.all().filter { localId in it.tagIdList }.forEach { r ->
                    entities.upsert(r.copy(tagIds = r.tagIdList.map { if (it == localId) serverId else it }.joinToString(",")))
                }
            }
            val map = idRemap() + (localId to serverId)
            putJson(KEY_ID_REMAP, MapSerializer(String.serializer(), String.serializer()), map)
        }
    }

    /**
     * Usunięto offline coś, czego jeszcze nie ma na serwerze – kasujemy jego zmiany
     * z kolejki (nie ma czego wysyłać), a rzeczy włożone do niego przenosimy.
     */
    suspend fun discardTag(id: String, opId: Long) = db.withTransaction {
        dropLocal(id, null)
        putJson(KEY_TAGS, ListSerializer(TagDto.serializer()), tagDtos().filterNot { it.id == id })
        val change = TagChange(emptySet(), setOf(id))
        entities.all().filter { id in it.tagIdList }.forEach { applyTags(it.id, change, pending = false) }
        ops.delete(opId)
    }

    suspend fun dropLocal(localId: String, moveChildrenTo: String?) {
        ops.all().forEach { row ->
            val op = decode(row) ?: return@forEach
            val multi: Pair<List<String>, (List<String>) -> OfflineOp>? = when (op) {
                is OfflineOp.Move -> op.ids to { ids -> op.copy(ids = ids) }
                is OfflineOp.Tags -> op.ids to { ids -> op.copy(ids = ids) }
                is OfflineOp.QuantityMany -> op.ids to { ids -> op.copy(ids = ids) }
                is OfflineOp.ArchiveMany -> op.ids to { ids -> op.copy(ids = ids) }
                else -> null
            }
            if (multi != null && localId in multi.first) {
                // Usunięty obiekt wypada z listy zmienianych; pusta lista = nic do wysłania.
                val rest = multi.first - localId
                if (rest.isEmpty()) ops.delete(row.id) else ops.update(row.copy(payload = encode(multi.second(rest))))
                return@forEach
            }
            val target = when (op) {
                is OfflineOp.Create -> op.localId
                is OfflineOp.Update -> op.id
                is OfflineOp.Quantity -> op.id
                is OfflineOp.Photos -> op.id
                is OfflineOp.Delete -> op.id
                is OfflineOp.Archive -> op.id
                is OfflineOp.Move, is OfflineOp.CreateTag, is OfflineOp.Tags,
                is OfflineOp.QuantityMany, is OfflineOp.ArchiveMany -> null
            }
            if (target == localId) {
                deleteFilesOf(op)
                ops.delete(row.id)
            } else if (localId in op.referencedIds() || (op is OfflineOp.Tags && localId in op.remove)) {
                val mapped = op.remap(localId, moveChildrenTo)
                if (mapped is OfflineOp.Tags && mapped.add.isEmpty() && mapped.remove.isEmpty()) {
                    ops.delete(row.id)
                } else {
                    ops.update(row.copy(payload = encode(mapped)))
                }
            }
        }
    }

    /** Prawdziwe ID dla tymczasowego (po wysłaniu) albo to samo ID. */
    suspend fun resolveId(id: String): String = if (LocalIds.isLocal(id)) idRemap()[id] ?: id else id

    /** Zdjęcia czekające na wysłanie dla danego obiektu. */
    suspend fun pendingPhotosFor(id: String): List<File> = ops.all().mapNotNull { decode(it) as? OfflineOp.Photos }
        .filter { it.id == id }
        .flatMap { op -> op.photos.map { File(it.path) } }
        .filter { it.exists() }

    /** Po udanym wysłaniu całej kolejki: znaczniki „czeka” nie są już potrzebne. */
    suspend fun clearPendingFlags() = entities.clearPendingFlags()

    /** Wylogowanie: usuń kopię, kolejkę i zdjęcia czekające na wysłanie. */
    suspend fun clearAll(clearLab: Boolean = true) = withContext(Dispatchers.IO) {
        BackgroundSync.cancel(context) // nie ma już czego wysyłać
        if (clearLab) {
            context.getSharedPreferences("lab_queue", Context.MODE_PRIVATE).edit { clear() }
            File(context.filesDir, "lab").deleteRecursively()
        }
        db.clearAllTables()
        photosDir().deleteRecursively()
    }

    fun photosDir(): File = File(context.filesDir, "pending_photos").apply { mkdirs() }

    fun decode(row: PendingOpRow): OfflineOp? =
        runCatching { json.decodeFromString(OfflineOp.serializer(), row.payload) }.getOrNull()

    // ------------------------------------------------------------------ pomocnicze

    private fun encode(op: OfflineOp): String = json.encodeToString(OfflineOp.serializer(), op)

    private fun PendingOpRow.toQueued() = QueuedOp(id, label, error, createdAt)

    private fun deleteFilesOf(op: OfflineOp) {
        if (op is OfflineOp.Photos) op.photos.forEach { runCatching { File(it.path).delete() } }
    }

    private suspend fun idRemap(): Map<String, String> =
        getJson(KEY_ID_REMAP, MapSerializer(String.serializer(), String.serializer())) ?: emptyMap()

    private suspend fun tagDtos(): List<TagDto> = getJson(KEY_TAGS, ListSerializer(TagDto.serializer())).orEmpty()

    private suspend fun typeDtos(): List<EntityTypeDto> = getJson(KEY_TYPES, ListSerializer(EntityTypeDto.serializer())).orEmpty()

    /** Tagi dodane offline (jeszcze nie na serwerze) zostają na liście do czasu wysłania. */
    private suspend fun mergeLocalTags(fromServer: List<TagDto>): List<TagDto> =
        fromServer + tagDtos().filter { LocalIds.isLocal(it.id) && fromServer.none { s -> s.id == it.id } }

    private suspend fun <T> getJson(key: String, serializer: kotlinx.serialization.KSerializer<T>): T? =
        kv.get(key)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

    private suspend fun <T> putJson(key: String, serializer: kotlinx.serialization.KSerializer<T>, value: T) =
        kv.put(KeyValueRow(key, json.encodeToString(serializer, value)))

    private suspend fun toSummaries(rows: List<EntityRow>, all: List<EntityRow>): List<EntitySummary> {
        val names = all.associate { it.id to it.name }
        val types = typeDtos().associateBy { it.id }
        val tags = tagDtos().associateBy { it.id }
        return rows.map { row ->
            EntitySummary(
                id = row.id,
                name = row.name,
                assetId = row.assetId,
                description = row.description,
                quantity = row.quantity,
                parentId = row.parentId,
                parentName = row.parentId?.let { names[it] },
                type = row.typeId?.let { types[it]?.toDomain() },
                tags = row.tagIdList.mapNotNull { tags[it]?.toDomain() },
                thumbnailAttachmentId = row.thumbnailId,
                updatedAt = row.updatedAt,
                pendingSync = row.pending || row.localOnly,
            )
        }
    }

    /** Nakłada formularz na szczegóły (kopia w telefonie po zmianie offline). */
    private suspend fun EntityDto.withForm(form: EntityForm): EntityDto {
        val typesById = typeDtos().associateBy { it.id }
        val tagsById = tagDtos().associateBy { it.id }
        val parent = form.parentId?.let { entities.get(it) }
        return copy(
            name = form.name.trim(),
            description = form.description.trim(),
            quantity = form.quantityValue ?: quantity,
            entityType = form.typeId?.let { typesById[it] } ?: entityType,
            parent = parent?.let { EntitySummaryDto(id = it.id, name = it.name) },
            tags = form.tagIds.mapNotNull { tagsById[it] },
            manufacturer = form.manufacturer.trim(),
            modelNumber = form.modelNumber.trim(),
            serialNumber = form.serialNumber.trim(),
            notes = form.notes.trim(),
            insured = form.insured,
            purchaseDate = form.purchaseDate,
            purchaseFrom = form.purchaseFrom.trim(),
            purchasePrice = form.priceValue ?: purchasePrice,
            lifetimeWarranty = form.lifetimeWarranty,
            warrantyExpires = form.warrantyExpires,
            warrantyDetails = form.warrantyDetails.trim(),
            fields = form.fields.filter { it.name.isNotBlank() }.map { f ->
                CustomFieldDto(
                    id = f.id,
                    name = f.name.trim(),
                    type = f.type.apiValue,
                    textValue = if (f.type == FieldType.TEXT) f.text else null,
                    numberValue = if (f.type == FieldType.NUMBER) f.text.trim().toLongOrNull() else null,
                    booleanValue = if (f.type == FieldType.BOOLEAN) f.bool else null,
                )
            },
        )
    }

    private companion object {
        const val KEY_TAGS = "tags"
        const val KEY_TYPES = "types"
        const val KEY_SNAPSHOT_AT = "snapshot_at"
        const val KEY_ID_REMAP = "id_remap"
        const val KEY_CURRENCY = "currency"
    }
}

/** Pozycja kolejki do pokazania użytkownikowi. */
data class QueuedOp(val id: Long, val label: String, val error: String?, val createdAt: Long) {
    val failed: Boolean get() = error != null
}

private const val EMPTY_UUID = "00000000-0000-0000-0000-000000000000"

private fun String?.realId(): String? = this?.takeIf { it.isNotBlank() && it != EMPTY_UUID }

internal fun EntitySummaryDto.toRow() = EntityRow(
    id = id,
    name = name,
    parentId = parent?.id.realId(),
    typeId = entityType?.id,
    isLocation = entityType?.isLocation == true,
    archived = archived,
    quantity = quantity,
    assetId = assetId.realId(),
    description = description?.takeIf { it.isNotBlank() },
    tagIds = tags.joinToString(",") { it.id },
    thumbnailId = thumbnailId.realId() ?: imageId.realId(),
    createdAt = createdAt,
    updatedAt = updatedAt,
    purchasePrice = purchasePrice,
)
