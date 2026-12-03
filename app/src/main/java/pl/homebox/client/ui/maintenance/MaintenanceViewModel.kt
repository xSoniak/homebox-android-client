// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.maintenance

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.homebox.client.R
import pl.homebox.client.data.repository.MaintenanceRepository
import pl.homebox.client.data.repository.OverviewRepository
import pl.homebox.client.domain.model.MaintenanceEntry
import pl.homebox.client.domain.model.MaintenanceForm
import pl.homebox.client.domain.model.sortedForDisplay
import pl.homebox.client.ui.navigation.MaintenanceRoute
import pl.homebox.client.util.str
import pl.homebox.client.util.toUserMessage
import java.time.LocalDate
import javax.inject.Inject

data class MaintenanceUiState(
    val entries: List<MaintenanceEntry> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    /** Trwa zapis (okno edycji / „Wykonane”). */
    val busy: Boolean = false,
    /** Błąd zapisu pokazywany w otwartym oknie. */
    val dialogError: String? = null,
    val message: String? = null,
    val currency: String? = null,
)

@HiltViewModel
class MaintenanceViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: MaintenanceRepository,
    private val overview: OverviewRepository,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<MaintenanceRoute>()

    /** null = zaplanowane terminy w całej kolekcji. */
    val entityId: String? = route.entityId
    val entityName: String? = route.name

    private val _state = MutableStateFlow(MaintenanceUiState())
    val state: StateFlow<MaintenanceUiState> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch { _state.update { it.copy(currency = overview.currency()) } }
    }

    fun load(pull: Boolean = false) {
        _state.update { it.copy(loading = it.entries.isEmpty() && !pull, refreshing = pull, error = null) }
        viewModelScope.launch {
            try {
                val entries = entityId?.let { repository.entriesOf(it) } ?: repository.scheduled()
                _state.update { it.copy(entries = entries.sortedForDisplay(), loading = false, refreshing = false) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(loading = false, refreshing = false, error = e.toUserMessage()) }
            }
        }
    }

    /** Zapis wpisu: nowy ([existing] == null) albo zmiana. [onDone] zamyka okno. */
    fun save(existing: MaintenanceEntry?, form: MaintenanceForm, onDone: () -> Unit) {
        val target = existing?.itemId ?: entityId
        write(onDone, str(R.string.maintenance_saved)) {
            if (existing == null) repository.create(target ?: error("brak obiektu"), form) else repository.update(existing.id, form)
        }
    }

    /**
     * Oznacza termin jako wykonany dzisiaj. [nextInMonths] != null – od razu planuje
     * kolejny raz (ta sama nazwa i opis) za tyle miesięcy od dziś.
     */
    fun markDone(entry: MaintenanceEntry, nextInMonths: Int?, onDone: () -> Unit) {
        val itemId = entry.itemId ?: entityId
        write(onDone, str(R.string.maintenance_marked_done)) {
            val today = LocalDate.now()
            repository.markDone(entry, today)
            if (nextInMonths != null && itemId != null) {
                repository.create(
                    itemId,
                    MaintenanceForm(
                        name = entry.name,
                        description = entry.description,
                        scheduledDate = today.plusMonths(nextInMonths.toLong()).toString(),
                    ),
                )
            }
        }
    }

    fun delete(entry: MaintenanceEntry, onDone: () -> Unit) {
        write(onDone, str(R.string.maintenance_deleted)) { repository.delete(entry.id) }
    }

    private fun write(onDone: () -> Unit, success: String, block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, dialogError = null) }
        viewModelScope.launch {
            try {
                block()
                _state.update { it.copy(busy = false, message = success) }
                onDone()
                load()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(busy = false, dialogError = e.toUserMessage()) }
            }
        }
    }

    fun clearDialogError() = _state.update { it.copy(dialogError = null) }
    fun messageShown() = _state.update { it.copy(message = null) }
}
