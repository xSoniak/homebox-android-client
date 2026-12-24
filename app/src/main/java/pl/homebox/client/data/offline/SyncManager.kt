// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.offline

import pl.homebox.client.util.str
import pl.homebox.client.R
import android.content.Context
import coil3.ImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.remote.ServerUrls
import pl.homebox.client.data.repository.AttachmentRepository
import pl.homebox.client.data.repository.EntityRepository
import pl.homebox.client.data.repository.SessionManager
import pl.homebox.client.data.repository.SessionState
import pl.homebox.client.di.ApplicationScope
import pl.homebox.client.domain.model.TagChange
import pl.homebox.client.util.toUserMessage
import retrofit2.HttpException
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/** Postęp pobierania kopii offline (Ustawienia → „Pobierz teraz”). */
data class DownloadProgress(val done: Int, val total: Int, val stage: String)

/**
 * Wysyła kolejkę zmian zrobionych offline i dba o aktualność kopii w telefonie.
 *
 *  - Po powrocie połączenia (i po każdej nowej zmianie, gdy jest sieć) wysyła kolejkę
 *    w kolejności, w jakiej zmiany powstały.
 *  - Błąd serwera (np. przedmiot usunięty w międzyczasie) nie blokuje reszty –
 *    taka zmiana zostaje oznaczona jako nieudana i można ją ponowić albo odrzucić.
 *  - Po odświeżeniu listy encji dociąga w tle brakujące szczegóły (i miniatury na Wi-Fi),
 *    żeby wszystko dało się obejrzeć także bez zasięgu.
 */
@Singleton
class SyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: OfflineStore,
    private val entities: EntityRepository,
    private val attachments: AttachmentRepository,
    private val network: NetworkStatus,
    private val session: SessionManager,
    private val imageLoader: ImageLoader,
    private val settings: SettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val syncMutex = Mutex()
    private val prefetchMutex = Mutex()

    private val _syncProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    /** (wysłane, wszystkie) w trakcie wysyłania kolejki, inaczej null. */
    val syncProgress: StateFlow<Pair<Int, Int>?> = _syncProgress.asStateFlow()

    private val _download = MutableStateFlow<DownloadProgress?>(null)
    val download: StateFlow<DownloadProgress?> = _download.asStateFlow()

    val queue: Flow<List<QueuedOp>> = store.observeQueue()
    val stats: Flow<OfflineStats> = store.observeStats()

    private var prefetchJob: Job? = null

    init {
        // Użytkownik wyłączył wysyłanie w tle – odwołaj zaplanowane zadanie; włączył – zaplanuj zaległe.
        scope.launch {
            settings.backgroundSync.drop(1).collect { enabled ->
                if (!enabled) BackgroundSync.cancel(context) else if (store.hasPending()) BackgroundSync.schedule(context)
            }
        }
        // Serwer znów odpowiada → wyślij kolejkę i odśwież kopię (gdy wolno działać w tle,
        // albo aplikacja jest na ekranie).
        scope.launch {
            network.online.drop(1).distinctUntilChanged().filter { it }.collect {
                if (!mayWorkNow()) return@collect
                syncNow()
                entities.refreshSnapshot(minIntervalMs = 0)
                entities.notifyExternalChange()
            }
        }
        // Powrót do aplikacji – wyślij to, co czekało (np. gdy wysyłanie w tle jest wyłączone).
        scope.launch {
            network.isForeground.drop(1).filter { it }.collect {
                if (store.hasPending()) syncNow()
            }
        }
        // Nowa zmiana w kolejce: sieć jest → wyślij od razu; w każdym razie zaplanuj wysłanie
        // w tle, gdyby aplikacja została zamknięta, zanim wróci zasięg.
        scope.launch {
            store.queueChanged.conflate().collect {
                kotlinx.coroutines.delay(250) // Łącz szybkie kliknięcia dopiero po trwałym zapisie.
                scheduleBackground()
                if (network.isOnline && mayWorkNow()) syncNow()
            }
        }
        // Świeża lista encji → dociągnij w tle brakujące szczegóły.
        scope.launch {
            entities.snapshotRefreshed.collect { startPrefetch(thumbnails = network.isUnmetered) }
        }
        // Aktualna kopia offline, gdy tylko jest sesja: przy starcie aplikacji (sesja odtworzona)
        // i zaraz po zalogowaniu (też innym kontem) – wcześniej kopia pobierała się dopiero
        // przy następnym uruchomieniu aplikacji.
        scope.launch {
            session.state.map { it is SessionState.LoggedIn }.distinctUntilChanged().filter { it }.collect {
                // Najpierw zaległa kolejka, żeby kopia zawierała już wysłane zmiany.
                if (store.hasPending()) syncNow()
                entities.refreshSnapshot(minIntervalMs = 0)
            }
        }
        // Start aplikacji (zalogowany i z siecią) – zaległa kolejka (kopię pobiera blok wyżej).
        scope.launch {
            if (session.state.value !is SessionState.LoggedIn) return@launch
            if (store.hasPending()) scheduleBackground()
            syncNow()
        }
    }

    /** Aplikacja jest na ekranie albo użytkownik pozwolił na pracę w tle. */
    private suspend fun mayWorkNow(): Boolean = network.isForeground.value || settings.backgroundSync.first()

    /** Planuje wysłanie kolejki przy zamkniętej aplikacji – tylko, gdy użytkownik na to pozwala. */
    private suspend fun scheduleBackground() {
        if (settings.backgroundSync.first()) BackgroundSync.schedule(context)
    }

    /** Wysyła kolejkę. retryFailed = użytkownik potwierdził ponowienie wstrzymanych zmian. */
    suspend fun syncNow(retryFailed: Boolean = false) = syncMutex.withLock {
        if (session.state.value !is SessionState.LoggedIn) return@withLock
        if (!network.isOnline && !network.probe()) return@withLock

        val ids = store.pendingOpIds()
        if (ids.isEmpty()) return@withLock
        val blocked = mutableSetOf<String>()
        var processed = 0
        _syncProgress.value = 0 to ids.size
        try {
            for ((index, opId) in ids.withIndex()) {
                // Czytamy na bieżąco – wcześniejsze kroki mogły podmienić ID w tej zmianie.
                val (row, op) = store.pendingOp(opId) ?: continue
                if (row.failed && !retryFailed) continue
                if (op == null) {
                    store.markFailed(opId, str(R.string.queue_unreadable))
                    continue
                }
                val createdId = (op as? OfflineOp.Create)?.localId ?: (op as? OfflineOp.CreateTag)?.localId
                if (op.referencedIds().any { LocalIds.isLocal(it) || it in blocked }) {
                    // Zależy od czegoś, co się nie utworzyło – czeka.
                    createdId?.let(blocked::add)
                    continue
                }
                // Znacznik zapisujemy PRZED wysłaniem. Po zamknięciu procesu nie powtórzymy
                // automatycznie operacji, którą serwer mógł już wykonać.
                val uncertain = op.needsConfirmation()
                if (uncertain && !store.setError(opId, str(R.string.queue_uncertain))) continue
                if (!uncertain && row.failed && !store.setError(opId, null)) continue
                try {
                    execute(opId, op)
                    store.confirmReceipt(op)
                    store.removeOp(opId)
                    processed++
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    if (e.isConnectivityError()) {
                        if (uncertain && e.isNotDelivered()) store.setError(opId, null)
                        break
                    }
                    if ((op is OfflineOp.Delete || op is OfflineOp.Archive) && e is HttpException && e.code() == 404) {
                        store.removeOp(opId) // już usunięty na serwerze – nie ma czego zmieniać
                        processed++
                    } else {
                        store.markFailed(opId, e.toUserMessage())
                        createdId?.let(blocked::add)
                    }
                }
                _syncProgress.value = (index + 1) to ids.size
            }
        } finally {
            _syncProgress.value = null
        }
        if (processed > 0) {
            if (!store.hasAnyOps()) store.clearPendingFlags()
            entities.refreshSnapshot(minIntervalMs = 0)
            entities.notifyExternalChange()
        }
    }

    private suspend fun execute(opId: Long, op: OfflineOp) {
        when (op) {
            is OfflineOp.Create -> {
                val serverId = entities.remoteCreate(op.form)
                store.remap(op.localId, serverId)
            }
            is OfflineOp.Update -> entities.remoteUpdate(op.id, op.base, op.form)
            is OfflineOp.Quantity -> entities.remoteSetQuantity(op.id, op.quantity)
            is OfflineOp.Delete -> entities.remoteDelete(op.id, op.moveChildrenTo, op.moveChildren)
            is OfflineOp.CreateTag -> {
                val serverId = entities.remoteCreateTag(op.name)
                store.remap(op.localId, serverId)
            }
            is OfflineOp.Move -> {
                var remaining = op.ids
                for (id in op.ids) {
                    try {
                        entities.remoteMove(id, op.parentId)
                    } catch (e: HttpException) {
                        // Przedmiot usunięty w międzyczasie na serwerze – pomijamy go.
                        if (e.code() != 404) throw e
                    }
                    remaining = remaining - id
                    store.updateOp(opId, op.copy(ids = remaining))
                }
            }
            is OfflineOp.Archive -> entities.remoteSetArchived(op.id, op.archived)
            is OfflineOp.Tags -> eachWithProgress(opId, op.ids, { op.copy(ids = it) }) { entities.remoteChangeTags(it, TagChange(op.add, op.remove)) }
            is OfflineOp.QuantityMany -> eachWithProgress(opId, op.ids, { op.copy(ids = it) }) { entities.remoteSetQuantity(it, op.quantity) }
            is OfflineOp.ArchiveMany -> eachWithProgress(opId, op.ids, { op.copy(ids = it) }) { entities.remoteSetArchived(it, op.archived) }
            is OfflineOp.Photos -> {
                var remaining = op.photos
                var primary = op.firstIsPrimary
                for (photo in op.photos) {
                    check(File(photo.path).isFile) { str(R.string.queue_photo_missing) }
                    attachments.remoteUploadPending(op.id, photo, primary)
                    primary = false
                    remaining = remaining - photo
                    // Po każdym zdjęciu zapisz postęp – przerwanie nie wyśle zdjęcia dwa razy.
                    store.updateOp(opId, op.copy(photos = remaining, firstIsPrimary = false))
                    runCatching { File(photo.path).delete() }
                }
            }
        }
    }

    /**
     * Zmiana wielu obiektów: po każdym obiekcie zapisuje postęp (przerwanie nie powtarza pracy).
     * Obiekt usunięty w międzyczasie na serwerze (404) jest pomijany.
     */
    private suspend fun eachWithProgress(
        opId: Long,
        ids: List<String>,
        withIds: (List<String>) -> OfflineOp,
        action: suspend (String) -> Unit,
    ) {
        var remaining = ids
        for (id in ids) {
            try {
                action(id)
            } catch (e: HttpException) {
                if (e.code() != 404) throw e
            }
            remaining = remaining - id
            store.updateOp(opId, withIds(remaining))
        }
    }

    /** Odrzuca zmianę z kolejki (nie zostanie wysłana). */
    suspend fun discard(opId: Long) = syncMutex.withLock {
        val (_, op) = store.pendingOp(opId) ?: return@withLock
        when (op) {
            is OfflineOp.Create -> {
                // Wycofanie dodania: usuwa też dalsze zmiany tego obiektu; rzeczy włożone do niego zostają bez miejsca.
                store.dropLocal(op.localId, null)
                store.applyDelete(op.localId, null, moveChildren = true)
            }
            is OfflineOp.CreateTag -> store.discardTag(op.localId, opId)
            else -> Unit
        }
        store.removeOp(opId)
        if (!store.hasAnyOps()) store.clearPendingFlags()
        // Przywróć prawdziwy stan z serwera (jeśli jest połączenie).
        entities.refreshSnapshot(minIntervalMs = 0)
        entities.notifyExternalChange()
    }

    fun syncInBackground(retryFailed: Boolean = false) {
        scope.launch { syncNow(retryFailed) }
    }

    private fun startPrefetch(thumbnails: Boolean) {
        if (prefetchJob?.isActive == true) return
        prefetchJob = scope.launch { runCatching { prefetch(thumbnails, report = false) } }
    }

    /** Ustawienia → „Pobierz teraz”: pełna kopia ze szczegółami i miniaturami. */
    suspend fun downloadAll(): Result<Unit> = runCatching {
        _download.value = DownloadProgress(0, 0, str(R.string.offline_stage_list))
        try {
            if (!network.isOnline && !network.probe()) throw OfflineUnavailableException()
            entities.downloadForOffline()
            prefetchJob?.cancel()
            prefetch(thumbnails = true, report = true)
        } finally {
            _download.value = null
        }
    }

    private suspend fun prefetch(thumbnails: Boolean, report: Boolean) = prefetchMutex.withLock {
        var failed = false
        val ids = store.staleDetailIds()
        var done = 0
        coroutineScope {
            ids.chunked(PREFETCH_PARALLEL).forEach { chunk ->
                if (!network.isOnline) {
                    if (report) throw OfflineUnavailableException()
                    return@coroutineScope
                }
                val results = chunk.map { id -> async { runCatching { entities.cacheDetail(id) } } }.awaitAll()
                if (results.any { it.isFailure }) failed = true
                done += chunk.size
                if (report) _download.value = DownloadProgress(done, ids.size, str(R.string.offline_stage_details))
            }
        }
        if (report && !network.isOnline) throw OfflineUnavailableException()
        if (!thumbnails || !network.isOnline) return@withLock
        val targets = store.thumbnailTargets()
        val disk = imageLoader.diskCache
        val missing = targets.filter { (entityId, attId) ->
            val key = ServerUrls.attachmentUrl(entityId, attId)
            disk?.openSnapshot(key)?.use { true } != true
        }
        done = 0
        coroutineScope {
            missing.chunked(PREFETCH_PARALLEL).forEach { chunk ->
                if (!network.isOnline) {
                    if (report) throw OfflineUnavailableException()
                    return@coroutineScope
                }
                val results = chunk.map { (entityId, attId) ->
                    async {
                        val request = ImageRequest.Builder(context)
                            .data(ServerUrls.attachmentUrl(entityId, attId))
                            .memoryCachePolicy(CachePolicy.DISABLED)
                            .build()
                        runCatching { imageLoader.execute(request) }
                    }
                }.awaitAll()
                if (results.any { it.getOrNull() !is SuccessResult }) failed = true
                done += chunk.size
                if (report) _download.value = DownloadProgress(done, missing.size, str(R.string.offline_stage_thumbnails))
            }
        }
        if (report && failed) throw IncompleteOfflineCopyException()
    }

    private companion object {
        const val PREFETCH_PARALLEL = 4
    }
}

internal class IncompleteOfflineCopyException : Exception()
