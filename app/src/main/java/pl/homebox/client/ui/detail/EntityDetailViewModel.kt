// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.detail

import pl.homebox.client.data.files.DownloadsSaver
import pl.homebox.client.data.files.SavedFile
import pl.homebox.client.util.plural
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pl.homebox.client.di.ApplicationScope
import pl.homebox.client.data.remote.ActiveCollection
import pl.homebox.client.data.repository.SessionManager
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import android.net.Uri
import pl.homebox.client.data.repository.AttachmentRepository
import pl.homebox.client.data.repository.EntityRepository
import pl.homebox.client.data.repository.MaintenanceRepository
import pl.homebox.client.data.repository.OverviewRepository
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.offline.LocalIds
import pl.homebox.client.domain.model.MaintenanceEntry
import kotlinx.coroutines.flow.first
import pl.homebox.client.domain.model.Attachment
import pl.homebox.client.domain.model.AttachmentType
import pl.homebox.client.data.repository.EntityWithPath
import pl.homebox.client.ui.navigation.EntityDetailRoute
import pl.homebox.client.util.toUserMessage
import javax.inject.Inject

data class EntityDetailUiState(
    val data: EntityWithPath? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val isDeleting: Boolean = false,
    /** Krótki komunikat (np. błąd zmiany ilości) do pokazania w pasku na dole. */
    val message: String? = null,
    /** Postęp wysyłania zdjęć: (wysłane, wszystkie) albo null. */
    val upload: Pair<Int, Int>? = null,
    /** ID załącznika, który właśnie się pobiera/otwiera. */
    val openingAttachment: String? = null,
    /** Trwa wysyłanie dokumentu (PDF). */
    val uploadingDocument: Boolean = false,
    /** Zaznaczona zawartość (pudełko/lokalizacja) – do przeniesienia lub etykiet. */
    val selected: Set<String> = emptySet(),
    /** Tryb zaznaczania włączony (także gdy jeszcze nic nie zaznaczono). */
    val selecting: Boolean = false,
    /** Trwa przenoszenie czegoś tutaj („Przenieś tutaj”). */
    val isMoving: Boolean = false,
    /** Trwa archiwizacja / przywracanie. */
    val isArchiving: Boolean = false,
    /** Ile obiektów leży w środku na wszystkich poziomach (do okna usuwania); null = jeszcze nie policzono. */
    val contentsCount: Int? = null,
    /** Skrót dziennika konserwacji; null = sekcja ukryta (wyłączona, lokalizacja albo brak połączenia). */
    val maintenance: MaintenancePreview? = null,
    /** Waluta kolekcji (do ceny zakupu). */
    val currency: String? = null,
)

/** Najbliższy termin i ostatnio wykonana konserwacja. */
data class MaintenancePreview(val next: MaintenanceEntry?, val last: MaintenanceEntry?, val count: Int)

/** Co zrobić z zawartością usuwanego pudełka/lokalizacji. */
enum class DeleteMode { MOVE_UP, LEAVE, WITH_CONTENTS }

sealed interface DetailEvent {
    data object Deleted : DetailEvent
    data class OpenFile(val file: java.io.File, val mimeType: String?) : DetailEvent
    data class Saved(val file: SavedFile) : DetailEvent
}

@HiltViewModel
class EntityDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: EntityRepository,
    private val attachments: AttachmentRepository,
    private val maintenance: MaintenanceRepository,
    private val settings: SettingsRepository,
    private val overview: OverviewRepository,
    private val saver: DownloadsSaver,
    @ApplicationScope private val appScope: CoroutineScope,
    private val session: SessionManager,
    private val collection: ActiveCollection,
) : ViewModel() {

    val entityId: String = savedStateHandle.toRoute<EntityDetailRoute>().id

    private val _state = MutableStateFlow(EntityDetailUiState())
    val state: StateFlow<EntityDetailUiState> = _state.asStateFlow()

    private val _events = Channel<DetailEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var quantityWrites = 0
    private val quantityMutex = Mutex()
    private var quantityRevision = 0L
    private var deleted = false

    init {
        load()
        viewModelScope.launch { _state.update { it.copy(currency = overview.currency()) } }
        // Po każdej zmianie w aplikacji (edycja, dodanie, usunięcie) – wczytaj ponownie.
        viewModelScope.launch {
            repository.changes.drop(1).collect { if (!deleted) load(silent = true) }
        }
        viewModelScope.launch {
            maintenance.changes.drop(1).collect { if (!deleted) loadMaintenance() }
        }
    }

    private var maintenanceJob: Job? = null

    /** Skrót konserwacji – osobne zapytanie, nie opóźnia wyświetlenia szczegółów. */
    private fun loadMaintenance() {
        val entity = _state.value.data?.entity ?: return
        maintenanceJob?.cancel()
        maintenanceJob = viewModelScope.launch {
            val enabled = settings.showMaintenance.first()
            val preview = if (!enabled || entity.isLocation || LocalIds.isLocal(entity.id)) {
                null
            } else {
                runCatching { maintenance.entriesOf(entity.id) }.getOrNull()?.let { entries ->
                    MaintenancePreview(
                        next = entries.filter { it.completed == null }.minByOrNull { it.scheduled ?: java.time.LocalDate.MAX },
                        last = entries.filter { it.completed != null }.maxByOrNull { it.completed!! },
                        count = entries.size,
                    )
                }
            }
            _state.update { it.copy(maintenance = preview) }
        }
    }

    fun load(pullToRefresh: Boolean = false, silent: Boolean = false) {
        _state.update {
            it.copy(isLoading = it.data == null && !silent, isRefreshing = pullToRefresh, error = null)
        }
        val revision = quantityRevision
        viewModelScope.launch {
            try {
                val result = repository.getEntity(entityId)
                _state.update {
                    val local = it.data?.entity?.quantity
                    val data = if (local != null && (quantityWrites > 0 || revision != quantityRevision)) {
                        result.copy(entity = result.entity.copy(quantity = local))
                    } else result
                    it.copy(data = data, isLoading = false, isRefreshing = false)
                }
                loadMaintenance()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // Usunięty w międzyczasie (np. razem z pudełkiem) – nie pokazujemy starych danych.
                val gone = e is retrofit2.HttpException && e.code() == 404
                _state.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        data = if (gone) null else it.data,
                        error = if (gone) str(R.string.detail_gone) else e.toUserMessage(),
                    )
                }
            }
        }
    }

    /**
     * Szybka zmiana ilości przyciskami +/−. Ekran zmienia się od razu, a zapis
     * na serwer idzie po krótkiej przerwie (kilka kliknięć = jedno zapytanie).
     */
    fun changeQuantity(delta: Int) {
        val current = _state.value.data ?: return
        val newQty = (current.entity.quantity + delta).coerceAtLeast(0.0)
        if (newQty == current.entity.quantity) return
        _state.update { it.copy(data = current.copy(entity = current.entity.copy(quantity = newQty))) }
        val revision = ++quantityRevision
        val owner = session.state.value
        val tenant = collection.id.value
        quantityWrites++
        appScope.launch(Dispatchers.Main.immediate) {
            quantityMutex.withLock {
                try {
                    if (owner !== session.state.value || tenant != collection.id.value || deleted) return@launch
                    repository.setQuantity(entityId, newQty, current.entity.name)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    if (revision == quantityRevision) {
                        _state.update { it.copy(message = str(R.string.detail_qty_failed, e.toUserMessage())) }
                        load(silent = true)
                    }
                } finally {
                    quantityWrites--
                }
            }
        }
    }

    private var confirmedContents = emptySet<String>()
    private var countJob: Job? = null

    /** Liczy zawartość (z pudełkami w środku) przed pokazaniem okna usuwania. */
    fun countContents() {
        countJob?.cancel()
        _state.update { it.copy(contentsCount = null) }
        countJob = viewModelScope.launch {
            try {
                confirmedContents = repository.deletionContents(entityId).map { it.first }.toSet()
                _state.update { it.copy(contentsCount = confirmedContents.size) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(contentsCount = -1, message = e.toUserMessage()) }
            }
        }
    }

    /**
     * Usuwa. MOVE_UP – zawartość trafia tam, gdzie leżało usuwane pudełko (serwer sam nie przenosi
     * zawartości – zostawiłby ją „bez miejsca”); LEAVE – zostaje bez miejsca;
     * WITH_CONTENTS – usuwa też wszystko, co jest w środku.
     */
    fun delete(mode: DeleteMode) {
        val entity = _state.value.data?.entity ?: return
        _state.update { it.copy(isDeleting = true) }
        viewModelScope.launch {
            try {
                deleted = true
                when (mode) {
                    DeleteMode.WITH_CONTENTS -> repository.deleteWithContents(entity.id, entity.name, confirmedContents)
                    else -> repository.deleteEntity(
                        entity.id,
                        moveChildrenTo = entity.parent?.id,
                        moveChildren = mode == DeleteMode.MOVE_UP,
                        name = entity.name,
                    )
                }
                _events.send(DetailEvent.Deleted)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                deleted = false
                _state.update { it.copy(isDeleting = false, message = str(R.string.common_delete_failed, e.toUserMessage())) }
                load(silent = true)
            }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    fun showMessage(text: String) = _state.update { it.copy(message = text) }

    // ------------------------------------------------------------------ zaznaczanie, przenoszenie, archiwum

    fun startSelection() = _state.update { it.copy(selecting = true) }

    fun toggleSelected(id: String) = _state.update {
        it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id, selecting = true)
    }

    fun selectAllChildren() = _state.update { s ->
        s.copy(selected = s.selected + s.data?.entity?.children.orEmpty().map { it.id })
    }

    fun clearSelection() = _state.update { it.copy(selected = emptySet(), selecting = false) }

    /** „Przenieś tutaj”: wkłada obiekty [ids] do tego pudełka/lokalizacji. */
    fun moveHere(ids: List<String>, onDone: () -> Unit) {
        val entity = _state.value.data?.entity ?: return
        if (_state.value.isMoving) return
        _state.update { it.copy(isMoving = true) }
        viewModelScope.launch {
            try {
                val result = repository.moveEntities(ids, entity.id, entity.name)
                val count = ids.count { it != entity.id }
                _state.update {
                    it.copy(
                        isMoving = false,
                        message = if (result == EntityRepository.WriteResult.QUEUED) {
                            plural(R.plurals.move_done_queued, count, count, entity.name)
                        } else {
                            plural(R.plurals.move_done, count, count, entity.name)
                        },
                    )
                }
                onDone()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(isMoving = false, message = str(R.string.move_failed, e.toUserMessage())) }
            }
        }
    }

    /** Przenosi do archiwum albo przywraca z archiwum. */
    fun setArchived(archived: Boolean) {
        val entity = _state.value.data?.entity ?: return
        if (_state.value.isArchiving) return
        _state.update { it.copy(isArchiving = true) }
        viewModelScope.launch {
            try {
                val result = repository.setArchived(entity.id, archived, entity.name)
                val queued = result == EntityRepository.WriteResult.QUEUED
                _state.update {
                    it.copy(
                        isArchiving = false,
                        message = str(
                            when {
                                archived && queued -> R.string.archive_done_queued
                                archived -> R.string.archive_done
                                queued -> R.string.restore_done_queued
                                else -> R.string.restore_done
                            },
                        ),
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(isArchiving = false, message = str(R.string.common_failed, e.toUserMessage())) }
            }
        }
    }

    // ------------------------------------------------------------------ zdjęcia

    fun uploadPhotos(uris: List<Uri>) {
        val entity = _state.value.data?.entity ?: return
        if (uris.isEmpty() || _state.value.upload != null) return
        _state.update { it.copy(upload = 0 to uris.size) }
        viewModelScope.launch {
            val result = attachments.uploadPhotos(
                entityId = entityId,
                uris = uris,
                hasPrimaryPhoto = entity.photos.any { it.primary },
                onProgress = { done, total -> _state.update { it.copy(upload = done to total) } },
            )
            _state.update {
                it.copy(
                    upload = null,
                    message = when {
                        result.failed > 0 ->
                            str(R.string.detail_photos_failed, result.failed, uris.size, result.lastError?.toUserMessage().orEmpty())
                        result.queued > 0 -> str(R.string.detail_photos_queued)
                        else -> plural(R.plurals.detail_photos_added, uris.size)
                    },
                )
            }
        }
    }

    fun setPrimary(photo: Attachment) {
        viewModelScope.launch {
            try {
                attachments.setPrimary(entityId, photo)
                _state.update { it.copy(message = str(R.string.detail_primary_set)) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(message = str(R.string.common_failed, e.toUserMessage())) }
            }
        }
    }

    fun deleteAttachment(attachment: Attachment) {
        val entity = _state.value.data?.entity ?: return
        viewModelScope.launch {
            try {
                attachments.delete(entityId, attachment, remainingPhotos = entity.photos)
                _state.update { it.copy(message = str(R.string.common_deleted)) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(message = str(R.string.common_delete_failed, e.toUserMessage())) }
            }
        }
    }

    /** Wysyła dokument (PDF) wybrany z telefonu jako instrukcję, paragon, gwarancję lub inny załącznik. */
    fun uploadDocument(uri: Uri, type: AttachmentType, title: String) {
        if (_state.value.uploadingDocument) return
        _state.update { it.copy(uploadingDocument = true) }
        viewModelScope.launch {
            try {
                attachments.uploadDocument(entityId, uri, type, title)
                _state.update { it.copy(uploadingDocument = false, message = str(R.string.attachment_added)) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(uploadingDocument = false, message = str(R.string.common_failed, e.toUserMessage())) }
            }
        }
    }

    /** Nazwa wybranego pliku – podpowiedź w oknie dodawania. */
    fun fileName(uri: Uri): String? = attachments.displayName(uri)

    /** Zapisuje załącznik (np. instrukcję PDF) w folderze „Pobrane” telefonu. */
    fun saveAttachment(attachment: Attachment) {
        if (_state.value.openingAttachment != null) return
        _state.update { it.copy(openingAttachment = attachment.id) }
        viewModelScope.launch {
            try {
                val file = attachments.download(entityId, attachment)
                val mime = attachment.mimeType ?: "application/octet-stream"
                val saved = saver.saveCopy(file, downloadName(attachment.title, mime), mime)
                _events.send(DetailEvent.Saved(saved))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(message = str(R.string.detail_download_failed, e.toUserMessage())) }
            } finally {
                _state.update { it.copy(openingAttachment = null) }
            }
        }
    }

    /** Pobiera załącznik (np. PDF) i prosi ekran o otwarcie go w innej aplikacji. */
    fun openAttachment(attachment: Attachment) {
        if (_state.value.openingAttachment != null) return
        _state.update { it.copy(openingAttachment = attachment.id) }
        viewModelScope.launch {
            try {
                val file = attachments.download(entityId, attachment)
                _events.send(DetailEvent.OpenFile(file, attachment.mimeType))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(message = str(R.string.detail_download_failed, e.toUserMessage())) }
            } finally {
                _state.update { it.copy(openingAttachment = null) }
            }
        }
    }
}

/** Nazwa pliku w „Pobranych”: tytuł załącznika, z rozszerzeniem, gdy go brakuje („Instrukcja” → „Instrukcja.pdf”). */
internal fun downloadName(title: String, mimeType: String): String {
    val name = title.trim().ifBlank { "homebox-file" }
    if (Regex("\\.[A-Za-z0-9]{1,5}$").containsMatchIn(name)) return name
    val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
        ?: if (mimeType == "application/pdf") "pdf" else null
    return if (ext != null) "$name.$ext" else name
}
