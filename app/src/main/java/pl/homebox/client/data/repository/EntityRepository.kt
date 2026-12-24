// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.repository

import pl.homebox.client.util.plural
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.paging.PagingSource
import androidx.paging.PagingState
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pl.homebox.client.data.offline.LabelSource
import pl.homebox.client.data.offline.LocalIds
import pl.homebox.client.data.offline.NetworkStatus
import pl.homebox.client.data.offline.OfflineOp
import pl.homebox.client.data.offline.OfflineStore
import pl.homebox.client.data.offline.OfflineUnavailableException
import pl.homebox.client.data.offline.isConnectivityError
import pl.homebox.client.data.offline.isNotDelivered
import pl.homebox.client.data.remote.HomeBoxApi
import pl.homebox.client.data.remote.dto.CustomFieldDto
import pl.homebox.client.data.remote.dto.EntityCreateDto
import pl.homebox.client.data.remote.dto.EntityDto
import pl.homebox.client.data.remote.dto.EntityListDto
import pl.homebox.client.data.remote.dto.EntityPatchDto
import pl.homebox.client.data.remote.dto.EntitySummaryDto
import pl.homebox.client.data.remote.dto.EntityUpdateDto
import pl.homebox.client.data.remote.dto.TagCreateDto
import pl.homebox.client.data.remote.toDomain
import pl.homebox.client.domain.model.EntityDetail
import pl.homebox.client.domain.model.EntityForm
import pl.homebox.client.domain.model.EntitySummary
import pl.homebox.client.domain.model.EntityType
import pl.homebox.client.domain.model.FieldType
import pl.homebox.client.domain.model.ItemQuery
import pl.homebox.client.domain.model.PathItem
import pl.homebox.client.domain.model.ScanTarget
import pl.homebox.client.domain.model.Tag
import pl.homebox.client.domain.model.TagChange
import pl.homebox.client.domain.model.TreeNode
import pl.homebox.client.domain.model.containerIdsInSubtree
import pl.homebox.client.domain.model.findNode
import pl.homebox.client.domain.model.mergedWith
import pl.homebox.client.domain.model.toForm
import pl.homebox.client.util.polishOrderBy
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/** Szczegóły encji razem ze ścieżką „gdzie leży”. */
data class EntityWithPath(
    val entity: EntityDetail,
    val path: List<PathItem>,
    /** Można do niego coś włożyć: lokalizacja, pudełko (nawet puste) albo coś z zawartością. */
    val isContainer: Boolean = false,
    /** Dane z kopii w telefonie (brak połączenia z serwerem). */
    val fromCache: Boolean = false,
    /** W kopii są tylko podstawowe dane (pełne szczegóły nie zostały pobrane). */
    val isPartial: Boolean = false,
    /** Dodany lub zmieniony offline – czeka na wysłanie. */
    val isPendingSync: Boolean = false,
    /** Zdjęcia zrobione offline, które czekają na wysłanie. */
    val pendingPhotos: List<File> = emptyList(),
)

/** Dane do formularza edycji. */
data class EditSource(val entity: EntityDetail, val isPartial: Boolean)

/**
 * Dostęp do przedmiotów, pudełek i lokalizacji (encji).
 *
 * Z połączeniem – serwer (a kopia w telefonie jest przy okazji aktualizowana).
 * Bez połączenia – kopia w telefonie, a zmiany trafiają do kolejki ([OfflineStore])
 * i są wysyłane automatycznie, gdy serwer znów odpowiada (SyncManager).
 */
@Singleton
class EntityRepository @Inject constructor(
    private val api: HomeBoxApi,
    private val store: OfflineStore,
    private val network: NetworkStatus,
) {
    private val _changes = MutableStateFlow(0L)

    /**
     * Licznik zmian danych wykonanych z aplikacji. Ekrany obserwują go
     * i odświeżają się po dodaniu, edycji lub usunięciu czegokolwiek.
     */
    val changes: StateFlow<Long> = _changes.asStateFlow()

    private val _snapshotRefreshed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Kopia listy encji została właśnie odświeżona – można dociągnąć szczegóły w tle. */
    val snapshotRefreshed: SharedFlow<Unit> = _snapshotRefreshed.asSharedFlow()

    private fun notifyChanged() {
        treeCache = null
        _changes.value = _changes.value + 1
    }

    /** Zmiana zrobiona poza tym repozytorium (np. dodane zdjęcie, wysłana kolejka) – ekrany się odświeżą. */
    fun notifyExternalChange() = notifyChanged()

    // ------------------------------------------------------------------ odczyt

    /** Najpierw serwer; przy braku połączenia – kopia w telefonie. */
    private suspend fun <T> onlineOr(cached: suspend () -> T?, online: suspend () -> T): T {
        if (network.isOnline) {
            try {
                return online()
            } catch (e: Exception) {
                if (e is CancellationException || !e.isConnectivityError()) throw e
                return cached() ?: throw e
            }
        }
        return cached() ?: throw OfflineUnavailableException()
    }

    /** Źródło stron dla listy przedmiotów (doładowywanie przy przewijaniu). */
    fun itemsPagingSource(query: ItemQuery): PagingSource<Int, EntitySummary> =
        ItemsPagingSource(api, query, network, store)

    /**
     * Szczegóły encji. UWAGA: HomeBox 0.27 nie zwraca pola "children" w GET /entities/{id},
     * więc zawartość pobieramy osobno przez parentIds – dwa zapytania, bo domyślnie
     * lista pomija lokalizacje (podlokalizacje trzeba pobrać z isLocation=true).
     */
    suspend fun getEntity(id: String): EntityWithPath {
        val realId = store.resolveId(id)
        val pendingPhotos = store.pendingPhotosFor(realId)
        val fromCache: suspend () -> EntityWithPath? = {
            store.entity(realId)?.let { c ->
                EntityWithPath(
                    entity = c.detail,
                    path = c.path,
                    isContainer = isContainer(c.detail, c.detail.children),
                    fromCache = true,
                    isPartial = c.isPartial,
                    isPendingSync = c.isPendingSync,
                    pendingPhotos = pendingPhotos,
                )
            }
        }
        if (LocalIds.isLocal(realId)) return fromCache() ?: throw OfflineUnavailableException()
        return onlineOr(fromCache) {
            coroutineScope {
                val entity = async { api.entity(realId) }
                val path = async { runCatching { api.entityPath(realId).map { it.toDomain() } }.getOrDefault(emptyList()) }
                val childItems = async { fetchAll(null, listOf(realId), includeArchived = null) }
                val childLocations = async { fetchAll(true, listOf(realId), includeArchived = null) }
                val dto = entity.await()
                if (!store.saveDetail(dto)) fromCache()?.let { return@coroutineScope it }
                val children = (childLocations.await() + childItems.await())
                    .distinctBy { it.id }
                    .map { it.toDomain() }
                    .sortedWith(compareByDescending<EntitySummary> { it.isLocation }.then(polishOrderBy { it.name }))
                val detail = dto.toDomain().copy(children = children)
                EntityWithPath(
                    entity = detail,
                    path = path.await(),
                    isContainer = isContainer(detail, children),
                    pendingPhotos = pendingPhotos,
                )
            }
        }
    }

    private suspend fun isContainer(entity: EntityDetail, children: List<EntitySummary>): Boolean =
        entity.isLocation || children.isNotEmpty() ||
            runCatching { store.tree().findNode(entity.id)?.isBoxType == true }.getOrDefault(false)

    suspend fun getEntityTypes(): List<EntityType> = onlineOr({ store.types().ifEmpty { null } }) {
        api.entityTypes().also { store.saveTypes(it) }.map { it.toDomain() }
    }

    suspend fun getTags(): List<Tag> = onlineOr({ store.tags().ifEmpty { null } }) { fetchTags() }

    // A collection without tags is valid. Optional suggestions must not block an offline save.
    suspend fun getTagsForForm(): List<Tag> = onlineOr({ store.tags() }) { fetchTags() }

    private suspend fun fetchTags(): List<Tag> =
        api.tags().also { store.saveTags(it) }.map { it.toDomain() }.sortedWith(polishOrderBy { it.name })

    private val treeMutex = Mutex()

    @Volatile
    private var treeCache: List<TreeNode>? = null

    /**
     * Drzewo lokalizacji z liczbą przedmiotów. Budowane z pełnej listy encji (ta sama lista
     * trafia do kopii offline). Trzymane w pamięci, bo używa go też filtr listy;
     * forceRefresh = pobierz od nowa (pull-to-refresh).
     */
    suspend fun getTree(forceRefresh: Boolean = false): List<TreeNode> = treeMutex.withLock {
        if (!forceRefresh) treeCache?.let { return@withLock it }
        if (forceRefresh && !network.isOnline) network.probe()
        val tree = onlineOr({ if (store.hasSnapshot()) store.tree() else null }) {
            downloadSnapshot()
            store.tree()
        }
        treeCache = tree
        tree
    }

    private val snapshotMutex = Mutex()
    @Volatile
    private var lastSnapshotAt = 0L

    /**
     * Pobiera pełną listę encji (z zarchiwizowanymi i lokalizacjami), tagi i typy,
     * i zapisuje je w kopii offline. Duże kolekcje pobieramy stronami.
     */
    private suspend fun downloadSnapshot(manual: Boolean = false) = snapshotMutex.withLock {
        coroutineScope {
            val items = async { fetchAll(isLocation = null) }
            val locations = async { fetchAll(isLocation = true) }
            val tags = async { if (manual) api.tags() else runCatching { api.tags() }.getOrNull() }
            val types = async { if (manual) api.entityTypes() else runCatching { api.entityTypes() }.getOrNull() }
            val all = (locations.await() + items.await()).distinctBy { it.id }
            store.saveSnapshot(all, tags.await(), types.await())
        }
        lastSnapshotAt = System.currentTimeMillis()
        if (!manual) _snapshotRefreshed.tryEmit(Unit)
    }

    /** Ręczne pobieranie musi zgłosić błąd zamiast zwrócić starą kopię jako nową. */
    suspend fun downloadForOffline() {
        downloadSnapshot(manual = true)
        treeCache = null
    }

    /** Odświeża kopię offline w tle (np. po powrocie sieci), nie częściej niż co [minIntervalMs]. */
    suspend fun refreshSnapshot(minIntervalMs: Long = 60_000) {
        if (!network.isOnline) return
        if (System.currentTimeMillis() - lastSnapshotAt < minIntervalMs) return
        runCatching { downloadSnapshot() }
        treeCache = null
    }

    /** Zmieniono kolekcję: zapomnij drzewo i pobierz od razu nową kopię. */
    suspend fun onCollectionChanged() {
        treeCache = null
        lastSnapshotAt = 0
        runCatching { downloadSnapshot() }
        notifyChanged()
    }

    private suspend fun fetchAll(
        isLocation: Boolean?,
        parents: List<String>? = null,
        includeArchived: Boolean? = true,
    ): List<EntitySummaryDto> = collectEntityPages { page ->
        api.entities(
            page = page,
            pageSize = if (parents == null) SNAPSHOT_PAGE else CHILDREN_LIMIT,
            parentIds = parents,
            isLocation = isLocation,
            includeArchived = includeArchived,
        )
    }

    /**
     * ID pojemników, których bezpośrednia zawartość tworzy „wszystko w tej lokalizacji”
     * (sama lokalizacja + pudełka w środku, na każdym poziomie).
     */
    suspend fun containerIdsUnder(id: String): List<String> {
        val tree = runCatching { getTree() }.getOrNull() ?: return listOf(id)
        return tree.findNode(id)?.containerIdsInSubtree() ?: listOf(id)
    }

    /**
     * Zamienia zeskanowany kod na ID encji. Zwraca null, gdy nie ma takiego
     * przedmiotu/lokalizacji (np. etykieta usuniętego przedmiotu albo z innego HomeBoxa).
     * Bez połączenia szuka w kopii w telefonie.
     */
    suspend fun resolveScan(target: ScanTarget): String? {
        val cached: suspend () -> String? = {
            when (target) {
                is ScanTarget.Entity -> target.id.takeIf { store.exists(it) }
                is ScanTarget.Asset -> store.idByAssetId(target.assetId)
                is ScanTarget.Unknown, is ScanTarget.Invite -> null
            }
        }
        if (!network.isOnline) return cached()
        return try {
            when (target) {
                is ScanTarget.Entity -> try {
                    api.entity(target.id).id
                } catch (e: retrofit2.HttpException) {
                    if (e.code() == 404 || e.code() == 400) null else throw e
                }
                is ScanTarget.Asset -> api.byAssetId(target.assetId).items.firstOrNull()?.id
                is ScanTarget.Unknown, is ScanTarget.Invite -> null
            }
        } catch (e: Exception) {
            if (e is CancellationException || !e.isConnectivityError()) throw e
            cached()
        }
    }

    /** Dane do formularza edycji (z serwera albo z kopii). */
    suspend fun getEntityForEdit(id: String): EditSource {
        val realId = store.resolveId(id)
        val cached: suspend () -> EditSource? = { store.entity(realId)?.let { EditSource(it.detail, it.isPartial) } }
        if (LocalIds.isLocal(realId)) return cached() ?: throw OfflineUnavailableException()
        return onlineOr(cached) {
            val dto = api.entity(realId)
            if (!store.saveDetail(dto)) cached()?.let { return@onlineOr it }
            EditSource(dto.toDomain(), isPartial = false)
        }
    }

    // ------------------------------------------------------------------ zapis

    /**
     * Czy zapisać od razu na serwerze. Nie – gdy nie ma połączenia, gdy w kolejce czekają
     * wcześniejsze zmiany (muszą dojść pierwsze) albo gdy zmiana dotyczy czegoś,
     * co samo jeszcze czeka na wysłanie.
     */
    private suspend fun canWriteDirectly(ids: Collection<String?>): Boolean =
        network.isOnline && ids.none { LocalIds.isLocal(it) } && !store.hasPending()

    /** Wynik zapisu: od razu na serwerze albo w kolejce offline. */
    enum class WriteResult { SAVED, QUEUED }

    /** Tworzy przedmiot/pudełko/lokalizację. Zwraca ID (tymczasowe „local-…”, gdy offline). */
    suspend fun createEntity(form: EntityForm, receipt: String? = null): Pair<String, WriteResult> = store.access.write {
        if (canWriteDirectly(listOf(form.parentId) + form.tagIds)) {
            try {
                val id = remoteCreate(form)
                notifyChanged()
                return@write id to WriteResult.SAVED
            } catch (e: Exception) {
                if (e is CancellationException || !e.isNotDelivered()) throw e
            }
        }
        val localId = LocalIds.new()
        store.enqueue(OfflineOp.Create(localId, form, receipt), str(R.string.queue_create, form.name.trim())) {
            store.applyCreate(localId, form)
        }
        notifyChanged()
        return@write localId to WriteResult.QUEUED
    }

    /**
     * Zapisuje zmiany. [base] to stan formularza po otwarciu – na serwer trafiają tylko
     * pola zmienione przez użytkownika, reszta zostaje taka, jaka jest teraz na serwerze.
     */
    suspend fun updateEntity(id: String, base: EntityForm, form: EntityForm): WriteResult = store.access.write {
        val realId = store.resolveId(id)
        if (canWriteDirectly(listOf(realId, form.parentId) + form.tagIds)) {
            try {
                remoteUpdate(realId, base, form)
                notifyChanged()
                return@write WriteResult.SAVED
            } catch (e: Exception) {
                if (e is CancellationException || !e.isNotDelivered()) throw e
            }
        }
        // Także dla obiektu dodanego offline: po jego utworzeniu na serwerze kolejka
        // podmieni tymczasowe ID i wyśle tę zmianę.
        store.enqueue(OfflineOp.Update(realId, base, form), str(R.string.queue_update, form.name.trim())) {
            store.applyUpdate(realId, form)
        }
        notifyChanged()
        return@write WriteResult.QUEUED
    }

    /** Szybka zmiana ilości (PATCH – nie dotyka innych pól). */
    suspend fun setQuantity(id: String, quantity: Double, name: String): WriteResult = store.access.write {
        val realId = store.resolveId(id)
        store.enqueue(OfflineOp.Quantity(realId, quantity), str(R.string.queue_quantity, name, quantity.formatPlain())) {
            store.applyQuantity(realId, quantity)
        }
        notifyChanged()
        return@write WriteResult.QUEUED
    }

    /**
     * Usuwa encję. Serwer NIE usuwa zawartości pudełka – zostaje ona bez miejsca.
     * Dlatego domyślnie przenosimy zawartość poziom wyżej (do rodzica usuwanego pudełka).
     */
    suspend fun deleteEntity(id: String, moveChildrenTo: String?, moveChildren: Boolean, name: String): WriteResult = store.access.write {
        val realId = store.resolveId(id)
        if (LocalIds.isLocal(realId)) {
            // Nie ma go jeszcze na serwerze – po prostu wycofujemy czekające zmiany.
            store.dropLocal(realId, if (moveChildren) moveChildrenTo else null)
            store.applyDelete(realId, moveChildrenTo, moveChildren)
            notifyChanged()
            return@write WriteResult.SAVED
        }
        if (canWriteDirectly(listOf(realId, moveChildrenTo))) {
            try {
                remoteDelete(realId, moveChildrenTo, moveChildren)
                store.applyDelete(realId, moveChildrenTo, moveChildren)
                notifyChanged()
                return@write WriteResult.SAVED
            } catch (e: Exception) {
                if (e is CancellationException || !e.isNotDelivered()) throw e
            }
        }
        store.enqueue(OfflineOp.Delete(realId, moveChildrenTo, moveChildren), str(R.string.queue_delete, name)) {
            store.applyDelete(realId, moveChildrenTo, moveChildren)
        }
        notifyChanged()
        return@write WriteResult.QUEUED
    }

    /**
     * Przenosi kilka obiektów do pudełka/lokalizacji [targetId]. Z połączeniem – od razu
     * (PATCH parentId po kolei); gdy sieć zniknie w trakcie, reszta trafia do kolejki.
     */
    suspend fun moveEntities(ids: List<String>, targetId: String, targetName: String): WriteResult = store.access.write {
        val target = store.resolveId(targetId)
        val toMove = ids.map { store.resolveId(it) }.distinct().filter { it != target }
        if (toMove.isEmpty()) return@write WriteResult.SAVED
        val queued = mutableListOf<String>()
        try {
            var direct = canWriteDirectly(toMove + target)
            for (id in toMove) {
                if (direct) {
                    try {
                        remoteMove(id, target)
                        store.applyMove(id, target, pending = false)
                        continue
                    } catch (e: Exception) {
                        if (e is CancellationException || !e.isNotDelivered()) throw e
                        direct = false
                    }
                }
                queued += id
            }
            if (queued.isNotEmpty()) {
                store.enqueue(
                    OfflineOp.Move(queued, target),
                    str(R.string.queue_move, plural(R.plurals.objects_count, queued.size), targetName),
                ) { queued.forEach { store.applyMove(it, target) } }
            }
        } finally {
            // Także po błędzie w połowie – część mogła już zostać przeniesiona.
            notifyChanged()
        }
        return@write if (queued.isEmpty()) WriteResult.SAVED else WriteResult.QUEUED
    }

    /** Przenosi do archiwum (archived = true) albo przywraca z archiwum. */
    suspend fun setArchived(id: String, archived: Boolean, name: String): WriteResult = store.access.write {
        val realId = store.resolveId(id)
        if (canWriteDirectly(listOf(realId))) {
            try {
                remoteSetArchived(realId, archived)
                store.applyArchived(realId, archived, pending = false)
                notifyChanged()
                return@write WriteResult.SAVED
            } catch (e: Exception) {
                if (e is CancellationException || !e.isNotDelivered()) throw e
            }
        }
        store.enqueue(
            OfflineOp.Archive(realId, archived),
            str(if (archived) R.string.queue_archive else R.string.queue_restore, name),
        ) { store.applyArchived(realId, archived) }
        notifyChanged()
        return@write WriteResult.QUEUED
    }

    // ------------------------------------------------------------------ zmiany hurtem

    /** Aktualne tagi zaznaczonych obiektów (do okna „Tagi” przy zaznaczeniu). */
    suspend fun tagIdsOf(ids: List<String>): Map<String, Set<String>> {
        val realIds = ids.map { store.resolveId(it) }.distinct()
        val cached = store.tagIdsOf(realIds)
        if (!network.isOnline || realIds.size > FRESH_TAGS_LIMIT) return cached
        // Z połączeniem – świeże dane (ktoś mógł zmienić tagi w przeglądarce).
        return coroutineScope {
            realIds.map { id ->
                async {
                    val fresh = if (LocalIds.isLocal(id)) null else runCatching { api.entity(id).tags.map { it.id }.toSet() }.getOrNull()
                    id to (fresh ?: cached[id].orEmpty())
                }
            }.map { it.await() }.toMap()
        }
    }

    /** Dopisuje/zdejmuje tagi kilku obiektom; pozostałe tagi każdego obiektu zostają. */
    suspend fun changeTags(ids: List<String>, change: TagChange): WriteResult {
        if (change.isEmpty) return WriteResult.SAVED
        return writeMany(
            ids = ids,
            extraRefs = change.add + change.remove,
            remote = { remoteChangeTags(it, change) },
            local = { id, pending -> store.applyTags(id, change, pending) },
            queue = { queued -> OfflineOp.Tags(queued, change.add, change.remove) to str(R.string.queue_tags, plural(R.plurals.objects_count, queued.size)) },
        )
    }

    /** Ta sama ilość dla kilku obiektów. */
    suspend fun setQuantities(ids: List<String>, quantity: Double): WriteResult = writeMany(
        ids = ids,
        remote = { remoteSetQuantity(it, quantity) },
        local = { id, pending -> store.applyQuantity(id, quantity, pending) },
        queue = { queued -> OfflineOp.QuantityMany(queued, quantity) to str(R.string.queue_quantity, plural(R.plurals.objects_count, queued.size), quantity.formatPlain()) },
    )

    /** Archiwizuje (albo przywraca) kilka obiektów. */
    suspend fun setArchivedMany(ids: List<String>, archived: Boolean): WriteResult = writeMany(
        ids = ids,
        remote = { remoteSetArchived(it, archived) },
        local = { id, pending -> store.applyArchived(id, archived, pending) },
        queue = { queued ->
            OfflineOp.ArchiveMany(queued, archived) to
                str(if (archived) R.string.queue_archive else R.string.queue_restore, plural(R.plurals.objects_count, queued.size))
        },
    )

    /**
     * Wspólny przebieg zmian hurtem: z połączeniem – obiekt po obiekcie od razu na serwerze;
     * gdy sieć zniknie w trakcie (albo jej nie ma), reszta trafia do kolejki jako jedna zmiana.
     * Obiekt usunięty w międzyczasie na serwerze (404) jest pomijany.
     */
    private suspend fun writeMany(
        ids: List<String>,
        extraRefs: Collection<String> = emptyList(),
        remote: suspend (String) -> Unit,
        local: suspend (id: String, pending: Boolean) -> Unit,
        queue: (List<String>) -> Pair<OfflineOp, String>,
    ): WriteResult = store.access.write {
        val targets = ids.map { store.resolveId(it) }.distinct()
        if (targets.isEmpty()) return@write WriteResult.SAVED
        val refs = extraRefs.map { store.resolveId(it) }
        val queued = mutableListOf<String>()
        try {
            var direct = canWriteDirectly(targets + refs)
            for (id in targets) {
                if (direct) {
                    try {
                        remote(id)
                        local(id, false)
                        continue
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        if (e is retrofit2.HttpException && e.code() == 404) continue
                        if (!e.isNotDelivered()) throw e
                        direct = false
                    }
                }
                queued += id
            }
            if (queued.isNotEmpty()) {
                val (op, label) = queue(queued)
                store.enqueue(op, label) { queued.forEach { local(it, true) } }
            }
        } finally {
            notifyChanged()
        }
        return@write if (queued.isEmpty()) WriteResult.SAVED else WriteResult.QUEUED
    }

    /** Zarchiwizowane obiekty (z kopii w telefonu – odświeżanej razem z drzewem lokalizacji). */
    suspend fun getArchived(): List<EntitySummary> = store.archived()

    /**
     * Dane do etykiet. Obiekty dodane przed chwilą mogą jeszcze nie być w kopii –
     * wtedy (z połączeniem) odświeżamy ją raz.
     */
    suspend fun labelSources(ids: List<String>): List<LabelSource> {
        val realIds = ids.map { store.resolveId(it) }.distinct()
        var result = store.labelSources(realIds)
        if (result.size < realIds.size && network.isOnline) {
            runCatching { downloadSnapshot() }
            result = store.labelSources(realIds)
        }
        return result
    }

    /** Ile obiektów leży w środku (na wszystkich poziomach) – do ostrzeżenia przed usunięciem. */
    suspend fun deletionContents(id: String): List<Pair<String, String>> {
        val realId = store.resolveId(id)
        return if (network.isOnline && !LocalIds.isLocal(realId)) {
            try {
                remoteDescendants(realId)
            } catch (e: Exception) {
                if (e is CancellationException || !e.isConnectivityError()) throw e
                store.descendants(realId)
            }
        } else store.descendants(realId)
    }

    /**
     * Usuwa pudełko/lokalizację RAZEM Z ZAWARTOŚCIĄ (także pudełkami w środku i ich zawartością).
     * Serwer tego nie umie – usuwamy po kolei od najgłębiej położonych, na końcu samo pudełko.
     * Bez połączenia wszystko trafia do kolejki.
     */
    suspend fun deleteWithContents(id: String, name: String, confirmed: Set<String>): WriteResult = store.access.write {
        val realId = store.resolveId(id)
        val contents = deletionContents(realId)
        verifyContents(confirmed, contents)
        var queued = false
        for ((childId, childName) in contents) {
            try {
                if (deleteEntity(childId, null, false, childName) == WriteResult.QUEUED) queued = true
            } catch (e: retrofit2.HttpException) {
                if (e.code() != 404) throw e // już usunięty – pomijamy
            }
        }
        if (deleteEntity(realId, null, false, name) == WriteResult.QUEUED) queued = true
        return@write if (queued) WriteResult.QUEUED else WriteResult.SAVED
    }

    /** Zawartość z serwera na wszystkich poziomach (z zarchiwizowanymi), najgłębsze najpierw. */
    private suspend fun remoteDescendants(id: String): List<Pair<String, String>> {
        val levels = mutableListOf<List<Pair<String, String>>>()
        val seen = mutableSetOf(id)
        var parents = listOf(id)
        while (parents.isNotEmpty()) {
            val found = parents.chunked(50).flatMap { chunk ->
                fetchAll(null, chunk) + fetchAll(true, chunk)
            }.filter { seen.add(it.id) }
            if (found.isEmpty()) break
            levels += found.map { it.id to it.name }
            parents = found.map { it.id }
        }
        return levels.asReversed().flatten()
    }

    suspend fun createTag(name: String): Tag = store.access.write {
        if (canWriteDirectly(emptyList())) {
            try {
                val tag = api.createTag(TagCreateDto(name = name.trim())).toDomain()
                runCatching { store.saveTags(api.tags()) }
                notifyChanged()
                return@write tag
            } catch (e: Exception) {
                if (e is CancellationException || !e.isNotDelivered()) throw e
            }
        }
        val localId = LocalIds.new()
        val tag = store.enqueue(OfflineOp.CreateTag(localId, name.trim()), str(R.string.queue_tag, name.trim())) {
            store.addLocalTag(localId, name)
        }
        notifyChanged()
        return@write tag
    }

    // ------------------------------------------------------------------ operacje na serwerze (też dla kolejki)

    suspend fun remoteCreate(form: EntityForm): String {
        val created = api.createEntity(
            EntityCreateDto(
                name = form.name.trim(),
                entityTypeId = form.typeId,
                parentId = form.parentId,
                description = form.description.trim().ifEmpty { null },
                quantity = form.quantityValue ?: 1.0,
                tagIds = form.tagIds.toList(),
                manufacturer = form.manufacturer.trim().ifEmpty { null },
                modelNumber = form.modelNumber.trim().ifEmpty { null },
            )
        )
        // Pola, których POST nie przyjmuje (nr seryjny, zakup, pola dodatkowe…) – dopisujemy PUT-em.
        if (form.needsFullUpdateAfterCreate()) {
            api.updateEntity(created.id, form.toUpdateDto(created))
        }
        return created.id
    }

    /**
     * Najpierw pobiera aktualny stan z serwera i łączy go ze zmianami użytkownika, żeby PUT
     * (pełna podmiana) nie skasował pól, których formularz nie pokazuje (np. dane sprzedaży),
     * ani zmian zrobionych w międzyczasie przez kogoś innego.
     */
    suspend fun remoteUpdate(id: String, base: EntityForm, form: EntityForm) {
        val current = api.entity(id)
        var key = 0L
        val merged = form.mergedWith(base, current.toDomain().toForm { key++ })
        api.updateEntity(id, merged.toUpdateDto(current))
    }

    suspend fun remoteSetQuantity(id: String, quantity: Double) {
        api.patchEntity(id, EntityPatchDto(id = id, quantity = quantity))
    }

    /** Tagi z aktualnego stanu serwera + zmiana (PATCH tagIds = pełna nowa lista). */
    suspend fun remoteChangeTags(id: String, change: TagChange) {
        val current = api.entity(id).tags.map { it.id }
        val updated = change.applyTo(current)
        if (updated.toSet() == current.toSet()) return
        api.patchEntity(id, EntityPatchDto(id = id, tagIds = updated))
    }

    suspend fun remoteDelete(id: String, moveChildrenTo: String?, moveChildren: Boolean) {
        if (moveChildren) {
            // Pobierz całą listę przed przenoszeniem — PATCH zmienia skład kolejnych stron.
            val children = fetchAll(null, listOf(id)) + fetchAll(true, listOf(id))
            children.distinctBy { it.id }.forEach { child ->
                api.patchEntity(child.id, EntityPatchDto(id = child.id, parentId = moveChildrenTo))
            }
        }
        val response = api.deleteEntity(id)
        if (!response.isSuccessful) throw retrofit2.HttpException(response)
    }

    suspend fun remoteMove(id: String, parentId: String) {
        api.patchEntity(id, EntityPatchDto(id = id, parentId = parentId))
    }

    /**
     * Archiwum to pole „archived” w pełnym obiekcie – PATCH go nie obsługuje, więc PUT
     * z aktualnym stanem z serwera (jak zapis formularza bez zmian), tylko z inną flagą.
     */
    suspend fun remoteSetArchived(id: String, archived: Boolean) {
        val current = api.entity(id)
        if (current.archived == archived) return
        var key = 0L
        val form = current.toDomain().toForm { key++ }
        api.updateEntity(id, form.toUpdateDto(current).copy(archived = archived))
    }

    suspend fun remoteCreateTag(name: String): String = api.createTag(TagCreateDto(name = name)).id

    /** Szczegóły do kopii offline (pobierane w tle). */
    suspend fun cacheDetail(id: String) {
        store.saveDetail(api.entity(id))
    }

    private companion object {
        const val CHILDREN_LIMIT = 500
        const val SNAPSHOT_PAGE = 1000
        /** Do tylu zaznaczonych obiektów okno tagów pobiera ich świeży stan z serwera. */
        const val FRESH_TAGS_LIMIT = 60
    }
}

private fun Double.formatPlain(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

private fun EntityForm.needsFullUpdateAfterCreate(): Boolean =
    serialNumber.isNotBlank() || notes.isNotBlank() || insured || purchaseDate.isNotBlank() ||
        purchaseFrom.isNotBlank() || (priceValue ?: 0.0) > 0 || lifetimeWarranty ||
        warrantyExpires.isNotBlank() || warrantyDetails.isNotBlank() || fields.any { it.name.isNotBlank() }

/** Łączy formularz z aktualnym stanem z serwera w pełny obiekt do PUT. */
private fun EntityForm.toUpdateDto(current: EntityDto) = EntityUpdateDto(
    id = current.id,
    name = name.trim(),
    entityTypeId = typeId ?: current.entityType?.id,
    parentId = parentId,
    description = description.trim(),
    quantity = quantityValue ?: current.quantity,
    tagIds = tagIds.toList(),
    insured = insured,
    archived = current.archived,
    assetId = current.assetId,
    serialNumber = serialNumber.trim(),
    modelNumber = modelNumber.trim(),
    manufacturer = manufacturer.trim(),
    lifetimeWarranty = lifetimeWarranty,
    warrantyExpires = warrantyExpires,
    warrantyDetails = warrantyDetails.trim(),
    purchaseDate = purchaseDate,
    purchaseFrom = purchaseFrom.trim(),
    purchasePrice = priceValue ?: current.purchasePrice,
    soldDate = current.soldDate.orEmpty(),
    soldTo = current.soldTo.orEmpty(),
    soldPrice = current.soldPrice,
    soldNotes = current.soldNotes.orEmpty(),
    notes = notes.trim(),
    syncChildEntityLocations = current.syncChildEntityLocations,
    fields = fields.filter { it.name.isNotBlank() }.map { f ->
        CustomFieldDto(
            id = f.id,
            name = f.name.trim(),
            type = f.type.apiValue,
            textValue = if (f.type == FieldType.TEXT) f.text else "",
            numberValue = if (f.type == FieldType.NUMBER) f.text.trim().toLongOrNull() ?: 0 else 0,
            booleanValue = f.type == FieldType.BOOLEAN && f.bool,
        )
    },
)

/**
 * Strony listy przedmiotów. Z połączeniem – serwer (strona po stronie);
 * bez połączenia – cała lista z kopii w telefonie naraz.
 */
class ItemsPagingSource(
    private val api: HomeBoxApi,
    private val query: ItemQuery,
    private val network: NetworkStatus,
    private val store: OfflineStore,
) : PagingSource<Int, EntitySummary>() {

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, EntitySummary> {
        val page = params.key ?: 1
        if (!network.isOnline) return offline(page)
        return try {
            val result = api.entities(
                query = query.text.trim().takeIf { it.isNotEmpty() },
                page = page,
                pageSize = PAGE_SIZE,
                tagIds = query.tagIds.takeIf { it.isNotEmpty() },
                matchAllTags = if (query.tagIds.size > 1) query.matchAllTags else null,
                parentIds = query.parentIds.takeIf { it.isNotEmpty() },
                orderBy = query.sort.apiField,
                orderDirection = query.sort.direction,
            )
            val items = result.items.map { it.toDomain() }
            val loadedSoFar = (page - 1) * PAGE_SIZE + items.size
            LoadResult.Page(
                data = items,
                prevKey = if (page == 1) null else page - 1,
                nextKey = if (items.isEmpty() || loadedSoFar >= result.total) null else page + 1,
                itemsBefore = LoadResult.Page.COUNT_UNDEFINED,
                itemsAfter = LoadResult.Page.COUNT_UNDEFINED,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.isConnectivityError() && page == 1) offline(page) else LoadResult.Error(e)
        }
    }

    private suspend fun offline(page: Int): LoadResult<Int, EntitySummary> {
        if (page != 1) return LoadResult.Page(emptyList(), prevKey = null, nextKey = null)
        if (!store.hasSnapshot()) return LoadResult.Error(OfflineUnavailableException())
        return LoadResult.Page(store.searchItems(query), prevKey = null, nextKey = null)
    }

    override fun getRefreshKey(state: PagingState<Int, EntitySummary>): Int? = null

    companion object {
        /** Rozmiar strony; PagingConfig musi mieć ten sam pageSize i initialLoadSize. */
        const val PAGE_SIZE = 40
    }
}

/** Serwer może ograniczyć rozmiar strony. Nie usuwaj rodzica po niepełnym odczycie dzieci. */
internal suspend fun collectEntityPages(fetch: suspend (Int) -> EntityListDto): List<EntitySummaryDto> {
    val items = mutableListOf<EntitySummaryDto>()
    val seen = mutableSetOf<String>()
    var page = 1
    while (true) {
        val batch = fetch(page++)
        if (batch.items.any { !seen.add(it.id) } || (batch.items.isEmpty() && items.size < batch.total)) {
            throw IncompleteEntityListException()
        }
        items += batch.items
        if (items.size >= batch.total) return items
    }
}

internal class IncompleteEntityListException : IllegalStateException()

internal fun verifyContents(confirmed: Set<String>, current: List<Pair<String, String>>) {
    if (current.map { it.first }.toSet() != confirmed) throw ContentsChangedException()
}

internal class ContentsChangedException : Exception()
