// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.edit

import pl.homebox.client.util.str
import pl.homebox.client.R
import android.net.Uri
import pl.homebox.client.ui.lab.*
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.homebox.client.data.repository.AttachmentRepository
import pl.homebox.client.data.repository.EntityRepository
import pl.homebox.client.data.repository.EntityRepository.WriteResult
import pl.homebox.client.domain.model.EntityForm
import pl.homebox.client.domain.model.EntityType
import pl.homebox.client.domain.model.FieldDraft
import pl.homebox.client.domain.model.Tag
import pl.homebox.client.domain.model.TreeNode
import pl.homebox.client.domain.model.findNode
import pl.homebox.client.domain.model.toForm
import pl.homebox.client.ui.navigation.EntityEditRoute
import pl.homebox.client.util.polishOrderBy
import pl.homebox.client.util.toUserMessage
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/** Ostatnio zapisany obiekt w serii „Zapisz i dodaj następny”. */
data class SeriesInfo(val lastName: String, val count: Int, val offline: Boolean)

data class EditUiState(
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val isSaving: Boolean = false,
    val saveError: String? = null,
    val form: EntityForm = EntityForm(),
    val initialForm: EntityForm = EntityForm(),
    val types: List<EntityType> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val tree: List<TreeNode> = emptyList(),
    /** Węzły, których nie wolno wybrać jako miejsca (edytowany obiekt i jego zawartość). */
    val forbiddenParents: Set<String> = emptySet(),
    val showErrors: Boolean = false,
    /** Zdjęcia wybrane w formularzu – wysyłane po zapisaniu przedmiotu. */
    val hint: String? = null,
    val pendingPhotos: List<Uri> = emptyList(),
    /** Postęp wysyłania zdjęć po zapisie: (wysłane, wszystkie). */
    val upload: Pair<Int, Int>? = null,
    /** Czy przedmiot ma już zdjęcie główne (przy edycji). */
    val hasPrimaryPhoto: Boolean = false,
    /** Edycja offline bez pełnej kopii szczegółów – zapisane będą tylko zmienione pola. */
    val isPartial: Boolean = false,
    /** Seria dodawania („Zapisz i dodaj następny”). */
    val series: SeriesInfo? = null,
    /** Zwiększany po „Zapisz i dodaj następny” – ekran wraca na górę i ustawia kursor w nazwie. */
    val resetCounter: Int = 0,
) {
    val isDirty: Boolean get() = form != initialForm || pendingPhotos.isNotEmpty()
    val selectedType: EntityType? get() = types.firstOrNull { it.id == form.typeId }
    val isLocationType: Boolean get() = selectedType?.isLocation == true

    val nameError: String?
        get() = when {
            form.name.isBlank() && hint == null -> str(R.string.edit_err_name)
            form.name.length > 255 -> str(R.string.edit_err_name_long)
            else -> null
        }
    val quantityError: String?
        get() = if (isLocationType) null else form.quantityValue.let {
            if (it == null || it < 0) str(R.string.edit_err_quantity) else null
        }
    val priceError: String?
        get() = if (form.priceValue == null) str(R.string.edit_err_price) else null
    val descriptionError: String?
        get() = if (form.description.length > 1000) str(R.string.edit_err_description) else null
    val isValid: Boolean
        get() = nameError == null && quantityError == null && priceError == null && descriptionError == null
}

sealed interface EditEvent {
    /** offline = zapisane w telefonie, wyśle się po powrocie połączenia. */
    data class Created(val id: String, val failedPhotos: Int, val offline: Boolean) : EditEvent
    data class Updated(val failedPhotos: Int, val offline: Boolean) : EditEvent
    data class SavedAndNext(val failedPhotos: Int) : EditEvent
}

@HiltViewModel
class EntityEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: EntityRepository,
    private val lab: LabStore,
    private val attachments: AttachmentRepository,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<EntityEditRoute>()
    val fromLab = route.candidate != null
    val isNew: Boolean = route.id == null
    val createsLocation: Boolean = route.location

    private val _state = MutableStateFlow(EditUiState())
    val state: StateFlow<EditUiState> = _state.asStateFlow()

    private val _events = Channel<EditEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var nextFieldKey = 1L

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            try {
                // Keep failures of parallel reads inside the form's error handler.
                val (types, tags, tree) = coroutineScope {
                    val typesD = async { repository.getEntityTypes() }
                    val tagsD = async { repository.getTagsForForm() }
                    val treeD = async {
                        try {
                            repository.getTree()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                    Triple(typesD.await(), tagsD.await(), treeD.await())
                }
                val source = route.id?.let { repository.getEntityForEdit(it) }
                val candidate = route.candidate?.let { lab.entry(it) }
                val form = source?.entity?.toForm { nextFieldKey++ } ?: EntityForm(
                    typeId = if (route.location) types.firstOrNull { it.isLocation }?.id
                    else types.firstOrNull { !it.isLocation }?.id,
                    parentId = route.parentId,
                    name = candidate?.title.orEmpty(),
                    quantity = candidate?.count?.toString() ?: "1",
                )
                // Nie można włożyć pudełka do niego samego ani do pudełka, które jest w środku.
                val forbidden = route.id?.let { id -> tree.findNode(id)?.allIds() ?: setOf(id) }.orEmpty()
                _state.update {
                    it.copy(
                        isLoading = false,
                        form = form,
                        initialForm = form,
                        hint = candidate?.suggestion(),
                        pendingPhotos = listOfNotNull(candidate?.let(lab::uri)),
                        types = types,
                        tags = tags,
                        tree = tree,
                        forbiddenParents = forbidden,
                        hasPrimaryPhoto = source?.entity?.photos?.any { p -> p.primary } == true,
                        isPartial = source?.isPartial == true,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(isLoading = false, loadError = e.toUserMessage()) }
            }
        }
    }

    fun update(transform: (EntityForm) -> EntityForm) = _state.update { it.copy(form = transform(it.form), saveError = null) }

    fun changeQuantity(delta: Int) = update { f ->
        val q = ((f.quantityValue ?: 0.0) + delta).coerceAtLeast(0.0)
        f.copy(quantity = if (q % 1.0 == 0.0) q.toLong().toString() else q.toString())
    }

    fun toggleTag(id: String) = update { f -> f.copy(tagIds = if (id in f.tagIds) f.tagIds - id else f.tagIds + id) }

    fun addField() = update { f -> f.copy(fields = f.fields + FieldDraft(key = nextFieldKey++)) }
    fun updateField(key: Long, transform: (FieldDraft) -> FieldDraft) =
        update { f -> f.copy(fields = f.fields.map { if (it.key == key) transform(it) else it }) }
    fun removeField(key: Long) = update { f -> f.copy(fields = f.fields.filterNot { it.key == key }) }

    /** Dodaje nowy tag (na serwerze albo offline – wtedy wyśle się później) i od razu go zaznacza. */
    fun createTag(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            try {
                val tag = repository.createTag(name)
                _state.update {
                    it.copy(
                        tags = (it.tags + tag).sortedWith(polishOrderBy { t -> t.name }),
                        form = it.form.copy(tagIds = it.form.tagIds + tag.id),
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(saveError = str(R.string.edit_tag_failed, e.toUserMessage())) }
            }
        }
    }

    fun addPhotos(uris: List<Uri>) = _state.update { it.copy(pendingPhotos = (it.pendingPhotos + uris).distinct()) }
    fun removePhoto(uri: Uri) = _state.update { it.copy(pendingPhotos = it.pendingPhotos - uri) }

    /**
     * Zapis. addNext = „Zapisz i dodaj następny”: po zapisie formularz czyści się,
     * ale zostaje miejsce, typ i tagi – wygodne przy katalogowaniu całego pudełka.
     */
    fun save(addNext: Boolean = false) {
        val s = _state.value
        if (s.isSaving) return
        if (!s.isValid) {
            _state.update { it.copy(showErrors = true) }
            return
        }
        _state.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            try {
                route.candidate?.let {
                    lab.entry(it)
                    lab.mark(it, Progress.VERIFY)
                }
                val createReceipt = route.candidate?.let { "create:$it" }
                val photoReceipt = route.candidate?.let { "photos:$it" }
                val (id, result) = if (route.id == null) {
                    repository.createEntity(s.form.copy(name = s.form.name.ifBlank { s.hint.orEmpty() }), createReceipt)
                } else {
                    route.id to repository.updateEntity(route.id, s.initialForm, s.form)
                }
                // Przedmiot zapisany – teraz zdjęcia (błąd zdjęcia nie cofa zapisu przedmiotu).
                var failed = 0
                var queuedPhotos = 0
                if (s.pendingPhotos.isNotEmpty()) {
                    val upload = attachments.uploadPhotos(
                        entityId = id,
                        uris = s.pendingPhotos,
                        receipt = photoReceipt,
                        hasPrimaryPhoto = s.hasPrimaryPhoto,
                        onProgress = { done, total -> _state.update { it.copy(upload = done to total) } },
                    )
                    failed = upload.failed
                    queuedPhotos = upload.queued
                }
                val offline = result == WriteResult.QUEUED || queuedPhotos > 0
                route.candidate?.let {
                    lab.mark(it, when {
                        failed > 0 -> Progress.PHOTO_ERROR
                        offline -> Progress.QUEUED
                        else -> Progress.SAVED
                    }, listOfNotNull(
                        createReceipt.takeIf { result == WriteResult.QUEUED },
                        photoReceipt.takeIf { queuedPhotos > 0 }
                    ))
                }
                if (addNext && route.id == null && !fromLab) {
                    val next = EntityForm(
                        typeId = s.form.typeId,
                        parentId = s.form.parentId,
                        tagIds = s.form.tagIds,
                        quantity = "1",
                    )
                    _state.update {
                        it.copy(
                            isSaving = false,
                            upload = null,
                            form = next,
                            initialForm = next,
                            pendingPhotos = emptyList(),
                            showErrors = false,
                            series = SeriesInfo(s.form.name.trim(), (it.series?.count ?: 0) + 1, offline),
                            resetCounter = it.resetCounter + 1,
                        )
                    }
                    _events.send(EditEvent.SavedAndNext(failed))
                } else {
                    _state.update { it.copy(isSaving = false, upload = null, initialForm = it.form, pendingPhotos = emptyList()) }
                    _events.send(
                        if (route.id == null) EditEvent.Created(id, failed, offline) else EditEvent.Updated(failed, offline)
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (fromLab) _state.update { it.copy(isSaving = false, upload = null, loadError = str(R.string.lab_verify)) }
                else _state.update { it.copy(isSaving = false, upload = null, saveError = e.toUserMessage()) }
            }
        }
    }

    private fun TreeNode.allIds(): Set<String> = buildSet {
        fun visit(n: TreeNode) {
            add(n.id)
            n.children.forEach(::visit)
        }
        visit(this@allIds)
    }
}
