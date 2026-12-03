// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.locations

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.homebox.client.data.repository.EntityRepository
import pl.homebox.client.R
import pl.homebox.client.domain.model.EntitySummary
import pl.homebox.client.domain.model.TreeNode
import pl.homebox.client.domain.model.normalizedForSearch
import pl.homebox.client.util.str
import pl.homebox.client.domain.model.TreeRow
import pl.homebox.client.domain.model.searchContainers
import pl.homebox.client.domain.model.visibleRows
import pl.homebox.client.util.toUserMessage
import javax.inject.Inject

/** Zakładki ekranu Lokalizacje. */
enum class LocationsTab { TREE, ARCHIVE }

/** Komunikat na dole ekranu; [undo] – obiekt, którego przywrócenie można cofnąć. */
data class LocationsMessage(val text: String, val undo: EntitySummary? = null)

data class LocationsUiState(
    val tab: LocationsTab = LocationsTab.TREE,
    /** Zarchiwizowane (po filtrze wyszukiwania). */
    val archived: List<EntitySummary> = emptyList(),
    val archivedCount: Int = 0,
    /** ID obiektów, które właśnie są przywracane. */
    val restoring: Set<String> = emptySet(),
    val rows: List<TreeRow> = emptyList(),
    val query: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val hasTree: Boolean = false,
    val allExpanded: Boolean = false,
)

@HiltViewModel
class LocationsViewModel @Inject constructor(
    private val repository: EntityRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private data class Loaded(
        val tree: List<TreeNode> = emptyList(),
        val archived: List<EntitySummary> = emptyList(),
        val isLoading: Boolean = true,
        val isRefreshing: Boolean = false,
        val error: String? = null,
    )

    private val loaded = MutableStateFlow(Loaded())

    // Rozwinięte węzły i tekst wyszukiwania przetrwają obrót ekranu.
    private val expanded = MutableStateFlow(savedState.get<ArrayList<String>>(KEY_EXPANDED)?.toSet() ?: emptySet())
    private val query = MutableStateFlow(savedState.get<String>(KEY_QUERY).orEmpty())

    /**
     * Tekst pola wyszukiwania – podawany wprost (synchronicznie). Gdyby pole czytało go
     * z wyliczanego asynchronicznie [state], szybkie pisanie gubiłoby/przestawiało litery.
     */
    val queryText: StateFlow<String> = query.asStateFlow()

    private val tab = MutableStateFlow(savedState.get<String>(KEY_TAB)?.let { runCatching { LocationsTab.valueOf(it) }.getOrNull() } ?: LocationsTab.TREE)
    private val restoring = MutableStateFlow<Set<String>>(emptySet())

    private val _messages = Channel<LocationsMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val state: StateFlow<LocationsUiState> = combine(loaded, expanded, query, tab, restoring) { l, exp, q, t, r ->
        val rows = if (q.isBlank()) l.tree.visibleRows(exp) else l.tree.searchContainers(q)
        val needle = q.trim().removePrefix("#").normalizedForSearch()
        val archived = if (needle.isEmpty()) l.archived else l.archived.filter { a ->
            listOfNotNull(a.name, a.assetId, a.parentName).any { it.normalizedForSearch().contains(needle) }
        }
        LocationsUiState(
            tab = t,
            archived = archived,
            archivedCount = l.archived.size,
            restoring = r,
            rows = rows,
            query = q,
            isLoading = l.isLoading,
            isRefreshing = l.isRefreshing,
            error = l.error,
            hasTree = l.tree.isNotEmpty(),
            allExpanded = l.tree.isNotEmpty() && collectExpandable(l.tree).all { it in exp },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocationsUiState())

    init {
        load(force = true)
        viewModelScope.launch {
            repository.changes.drop(1).collect { load(force = true) }
        }
    }

    fun load(force: Boolean = true, pullToRefresh: Boolean = false) {
        loaded.update { it.copy(isLoading = it.tree.isEmpty(), isRefreshing = pullToRefresh, error = null) }
        viewModelScope.launch {
            try {
                val tree = repository.getTree(forceRefresh = force)
                // Archiwum pochodzi z tej samej (właśnie odświeżonej) kopii co drzewo.
                val archived = runCatching { repository.getArchived() }.getOrDefault(emptyList())
                loaded.value = Loaded(tree = tree, archived = archived, isLoading = false)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                loaded.update { it.copy(isLoading = false, isRefreshing = false, error = e.toUserMessage()) }
            }
        }
    }

    fun selectTab(value: LocationsTab) {
        tab.value = value
        savedState[KEY_TAB] = value.name
    }

    /** Przywraca z archiwum; komunikat pozwala to cofnąć. */
    fun restore(item: EntitySummary) = setArchived(item, archived = false)

    /** „Cofnij” po przywróceniu – z powrotem do archiwum. */
    fun undoRestore(item: EntitySummary) = setArchived(item, archived = true)

    private fun setArchived(item: EntitySummary, archived: Boolean) {
        if (item.id in restoring.value) return
        restoring.update { it + item.id }
        viewModelScope.launch {
            try {
                val result = repository.setArchived(item.id, archived, item.name)
                val queued = result == EntityRepository.WriteResult.QUEUED
                val text = when {
                    archived -> str(if (queued) R.string.archive_done_queued else R.string.archive_done)
                    else -> str(if (queued) R.string.restore_done_named_queued else R.string.restore_done_named, item.name)
                }
                _messages.send(LocationsMessage(text, undo = if (archived) null else item))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _messages.send(LocationsMessage(str(R.string.common_failed, e.toUserMessage())))
            } finally {
                restoring.update { it - item.id }
            }
        }
    }

    fun onQueryChange(text: String) {
        query.value = text
        savedState[KEY_QUERY] = text
    }

    fun toggle(id: String) {
        setExpanded(if (id in expanded.value) expanded.value - id else expanded.value + id)
    }

    fun toggleAll() {
        val all = collectExpandable(loaded.value.tree)
        setExpanded(if (all.all { it in expanded.value }) emptySet() else all)
    }

    private fun setExpanded(set: Set<String>) {
        expanded.value = set
        savedState[KEY_EXPANDED] = ArrayList(set)
    }

    private fun collectExpandable(nodes: List<TreeNode>): Set<String> = buildSet {
        fun visit(list: List<TreeNode>) {
            for (n in list) {
                val kids = n.containerChildren
                if (kids.isNotEmpty()) {
                    add(n.id)
                    visit(kids)
                }
            }
        }
        visit(nodes)
    }

    private companion object {
        const val KEY_EXPANDED = "expanded"
        const val KEY_QUERY = "query"
        const val KEY_TAB = "tab"
    }
}
