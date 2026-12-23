// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.bulk

import pl.homebox.client.ui.components.TagBrowser
import pl.homebox.client.ui.components.TagDot
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.homebox.client.R
import pl.homebox.client.data.repository.EntityRepository
import pl.homebox.client.data.repository.EntityRepository.WriteResult
import pl.homebox.client.domain.model.Tag
import pl.homebox.client.domain.model.TagChange
import pl.homebox.client.domain.model.TagState
import pl.homebox.client.domain.model.tagStates
import pl.homebox.client.util.plural
import pl.homebox.client.util.str
import pl.homebox.client.util.toUserMessage

/** Zmiany hurtem dostępne w menu ⋮ trybu zaznaczania. */
enum class BulkAction { TAGS, QUANTITY, ARCHIVE }

data class BulkEditState(
    val loading: Boolean = false,
    val busy: Boolean = false,
    val tags: List<Tag> = emptyList(),
    /** Stan tagów zaznaczonych obiektów przy otwarciu okna. */
    val before: Map<String, TagState> = emptyMap(),
    /** Stan wybrany przez użytkownika. */
    val chosen: Map<String, TagState> = emptyMap(),
    val error: String? = null,
) {
    val change: TagChange get() = TagChange.between(before, chosen)
}

@HiltViewModel
class BulkEditViewModel @javax.inject.Inject constructor(
    private val repository: EntityRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(BulkEditState())
    val state: StateFlow<BulkEditState> = _state.asStateFlow()

    fun open(ids: List<String>, action: BulkAction) {
        _state.value = BulkEditState(loading = action == BulkAction.TAGS)
        if (action != BulkAction.TAGS) return
        viewModelScope.launch {
            try {
                val tags = repository.getTags()
                val states = tagStates(repository.tagIdsOf(ids), tags.map { it.id })
                _state.value = BulkEditState(tags = tags, before = states, chosen = states)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.value = BulkEditState(error = e.toUserMessage())
            }
        }
    }

    /** Kliknięcie tagu: brak → wszystkie → brak; „część” → wszystkie → brak → część (bez zmian). */
    fun cycle(tagId: String) = _state.update { s ->
        val current = s.chosen[tagId] ?: TagState.NONE
        val original = s.before[tagId] ?: TagState.NONE
        val next = when (current) {
            TagState.NONE -> if (original == TagState.SOME) TagState.SOME else TagState.ALL
            TagState.SOME -> TagState.ALL
            TagState.ALL -> TagState.NONE
        }
        s.copy(chosen = s.chosen + (tagId to next))
    }

    /** Nowy tag – od razu zaznaczony dla wszystkich. */
    fun createTag(name: String) {
        if (name.isBlank() || _state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val tag = repository.createTag(name)
                _state.update {
                    it.copy(
                        busy = false,
                        tags = (it.tags + tag).distinctBy { t -> t.id },
                        before = it.before + (tag.id to TagState.NONE),
                        chosen = it.chosen + (tag.id to TagState.ALL),
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(busy = false, error = e.toUserMessage()) }
            }
        }
    }

    fun applyTags(ids: List<String>, onDone: (String) -> Unit) =
        run(ids.size, onDone) { repository.changeTags(ids, _state.value.change) }

    fun applyQuantity(ids: List<String>, quantity: Double, onDone: (String) -> Unit) =
        run(ids.size, onDone) { repository.setQuantities(ids, quantity) }

    fun archive(ids: List<String>, onDone: (String) -> Unit) =
        run(ids.size, onDone) { repository.setArchivedMany(ids, archived = true) }

    private fun run(count: Int, onDone: (String) -> Unit, block: suspend () -> WriteResult) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val result = block()
                _state.update { it.copy(busy = false) }
                onDone(
                    if (result == WriteResult.QUEUED) plural(R.plurals.bulk_done_queued, count, count)
                    else plural(R.plurals.bulk_done, count, count)
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(busy = false, error = str(R.string.common_failed, e.toUserMessage())) }
            }
        }
    }
}

/**
 * Okno zmiany hurtem dla zaznaczonych obiektów. [onDone] dostaje komunikat do pokazania
 * (zaznaczenie warto wtedy wyczyścić).
 */
@Composable
fun BulkEditDialog(
    ids: List<String>,
    action: BulkAction,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit,
    vm: BulkEditViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(ids, action) { vm.open(ids, action) }
    val count = ids.size
    when (action) {
        BulkAction.TAGS -> TagsDialog(count, state, vm::cycle, vm::createTag, onDismiss) { vm.applyTags(ids, onDone) }
        BulkAction.QUANTITY -> QuantityDialog(count, state, onDismiss) { vm.applyQuantity(ids, it, onDone) }
        BulkAction.ARCHIVE -> AlertDialog(
            onDismissRequest = { if (!state.busy) onDismiss() },
            title = { Text(plural(R.plurals.bulk_archive_title, count, count)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(str(R.string.bulk_archive_text))
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.archive(ids, onDone) }, enabled = !state.busy) {
                    if (state.busy) CircularProgressIndicator(Modifier.padding(end = 8.dp).heightIn(max = 18.dp), strokeWidth = 2.dp)
                    Text(str(R.string.archive_action))
                }
            },
            dismissButton = { TextButton(onClick = onDismiss, enabled = !state.busy) { Text(str(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun TagsDialog(
    count: Int,
    state: BulkEditState,
    onCycle: (String) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
) {
    var newTag by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!state.busy) onDismiss() },
        title = { Text(plural(R.plurals.bulk_tags_title, count, count)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    str(R.string.bulk_tags_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.loading) {
                    CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                } else {
                    TagBrowser(state.tags, Modifier.weight(1f, fill = false).heightIn(max = 320.dp)) { tag ->
                        val s = state.chosen[tag.id] ?: TagState.NONE
                        val changed = s != (state.before[tag.id] ?: TagState.NONE)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable(enabled = !state.busy) { onCycle(tag.id) },
                        ) {
                            TriStateCheckbox(
                                state = when (s) {
                                    TagState.ALL -> ToggleableState.On
                                    TagState.NONE -> ToggleableState.Off
                                    TagState.SOME -> ToggleableState.Indeterminate
                                },
                                onClick = null,
                                modifier = Modifier.padding(12.dp),
                            )
                            TagDot(tag)
                            Text(
                                tag.name,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f).padding(start = 6.dp),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = newTag,
                        onValueChange = { newTag = it },
                        label = { Text(str(R.string.bulk_tags_new)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onCreate(newTag); newTag = "" }),
                        trailingIcon = {
                            IconButton(onClick = { onCreate(newTag); newTag = "" }, enabled = newTag.isNotBlank() && !state.busy) {
                                Icon(Icons.Outlined.Add, str(R.string.common_add))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = onApply, enabled = !state.busy && !state.loading && !state.change.isEmpty) {
                if (state.busy) CircularProgressIndicator(Modifier.padding(end = 8.dp).heightIn(max = 18.dp), strokeWidth = 2.dp)
                Text(str(R.string.common_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !state.busy) { Text(str(R.string.common_cancel)) } },
    )
}

@Composable
private fun QuantityDialog(count: Int, state: BulkEditState, onDismiss: () -> Unit, onApply: (Double) -> Unit) {
    // Cała liczba zaznaczona – wpisanie nowej od razu ją zastępuje; klawiatura otwiera się sama.
    var field by remember { mutableStateOf(TextFieldValue("1", selection = TextRange(0, 1))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val value = field.text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }
    AlertDialog(
        onDismissRequest = { if (!state.busy) onDismiss() },
        title = { Text(plural(R.plurals.bulk_quantity_title, count, count)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = field,
                    onValueChange = { field = it },
                    label = { Text(str(R.string.bulk_quantity_label)) },
                    singleLine = true,
                    isError = value == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { value?.let(onApply) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = { value?.let(onApply) }, enabled = value != null && !state.busy) {
                if (state.busy) CircularProgressIndicator(Modifier.padding(end = 8.dp).heightIn(max = 18.dp), strokeWidth = 2.dp)
                Text(str(R.string.common_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !state.busy) { Text(str(R.string.common_cancel)) } },
    )
}
