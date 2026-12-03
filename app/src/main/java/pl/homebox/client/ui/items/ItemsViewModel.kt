// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.items

import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.repository.EntityRepository
import pl.homebox.client.data.repository.MaintenanceRepository
import pl.homebox.client.data.repository.OverviewRepository
import pl.homebox.client.data.repository.ValueOverview
import pl.homebox.client.domain.model.MaintenanceDue
import pl.homebox.client.domain.model.dueSummary
import pl.homebox.client.data.repository.ItemsPagingSource
import pl.homebox.client.domain.model.EntitySummary
import pl.homebox.client.domain.model.ItemQuery
import pl.homebox.client.domain.model.SortOrder
import pl.homebox.client.domain.model.Tag
import pl.homebox.client.domain.model.TreeNode
import pl.homebox.client.util.toUserMessage
import javax.inject.Inject

/** Aktywne filtry listy przedmiotów. */
data class ItemFilter(
    val locationId: String? = null,
    val locationName: String? = null,
    val tagIds: Set<String> = emptySet(),
    val matchAllTags: Boolean = false,
) {
    val activeCount: Int get() = (if (locationId != null) 1 else 0) + tagIds.size
    val isActive: Boolean get() = activeCount > 0
}

/** Dane potrzebne w panelu filtrów (tagi i drzewo lokalizacji). */
data class FilterOptions(
    val tags: List<Tag> = emptyList(),
    val tree: List<TreeNode> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

/** Karty nad listą: wartość inwentarza i terminy konserwacji (null = karta ukryta). */
data class OverviewState(
    val values: ValueOverview? = null,
    val due: MaintenanceDue? = null,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class ItemsViewModel @Inject constructor(
    private val repository: EntityRepository,
    private val overviewRepository: OverviewRepository,
    private val maintenance: MaintenanceRepository,
    settings: SettingsRepository,
) : ViewModel() {

    private val _overview = MutableStateFlow(OverviewState())
    val overview: StateFlow<OverviewState> = _overview.asStateFlow()

    init {
        // Karty odświeżają się po zmianie ustawień, danych w aplikacji i po pobraniu świeżej kopii.
        val dataChanged = merge(repository.changes.map { }, overviewRepository.snapshotUpdates()).onStart { emit(Unit) }
        viewModelScope.launch {
            combine(settings.showValueSummary, settings.showMaintenance, dataChanged) { values, maint, _ -> values to maint }
                .debounce(200)
                .collectLatest { (showValues, showMaintenance) ->
                    val values = if (showValues) runCatching { overviewRepository.values() }.getOrNull() else null
                    val due = if (showMaintenance) {
                        runCatching { maintenance.scheduled().dueSummary() }.getOrNull()?.takeIf { !it.isEmpty }
                    } else {
                        null
                    }
                    _overview.value = OverviewState(values, due)
                }
        }
    }

    /** Licznik zmian danych (dodanie/edycja/usunięcie) – lista się wtedy odświeża. */
    val changes: StateFlow<Long> = repository.changes

    private val _searchText = MutableStateFlow("")
    val searchText: StateFlow<String> = _searchText.asStateFlow()

    private val _sort = MutableStateFlow(SortOrder.NAME_ASC)
    val sort: StateFlow<SortOrder> = _sort.asStateFlow()

    private val _filter = MutableStateFlow(ItemFilter())
    val filter: StateFlow<ItemFilter> = _filter.asStateFlow()

    private val _selected = MutableStateFlow<Set<String>>(emptySet())
    /** Zaznaczone przedmioty (tryb zaznaczania: przeniesienie, etykiety). */
    val selected: StateFlow<Set<String>> = _selected.asStateFlow()

    fun toggleSelected(id: String) = _selected.update { if (id in it) it - id else it + id }
    fun selectAll(ids: List<String>) = _selected.update { it + ids }
    fun clearSelection() { _selected.value = emptySet() }

    private val _options = MutableStateFlow(FilterOptions())
    val options: StateFlow<FilterOptions> = _options.asStateFlow()

    /** Wyszukiwanie startuje 300 ms po ostatnim naciśnięciu klawisza. */
    private val debouncedText: Flow<String> = _searchText
        .debounce(300)
        .onStart { emit(_searchText.value) }
        .distinctUntilChanged()

    val items: Flow<PagingData<EntitySummary>> = combine(debouncedText, _sort, _filter) { text, sort, filter ->
        Triple(text, sort, filter)
    }
        .distinctUntilChanged()
        .flatMapLatest { (text, sort, filter) ->
            flow {
                // Filtr lokalizacji obejmuje też pudełka w środku – API zwraca tylko
                // bezpośrednią zawartość, więc podajemy ID wszystkich pojemników w poddrzewie.
                val parentIds = filter.locationId?.let { repository.containerIdsUnder(it) }.orEmpty()
                val query = ItemQuery(
                    text = text,
                    sort = sort,
                    parentIds = parentIds,
                    tagIds = filter.tagIds.toList(),
                    matchAllTags = filter.matchAllTags,
                )
                emitAll(
                    Pager(
                        config = PagingConfig(
                            pageSize = ItemsPagingSource.PAGE_SIZE,
                            initialLoadSize = ItemsPagingSource.PAGE_SIZE,
                            prefetchDistance = 15,
                            enablePlaceholders = false,
                        ),
                        pagingSourceFactory = { repository.itemsPagingSource(query) },
                    ).flow
                )
            }
        }
        .cachedIn(viewModelScope)

    fun onSearchTextChange(text: String) {
        _searchText.value = text
    }

    fun onSortChange(order: SortOrder) {
        _sort.value = order
    }

    /** Wczytuje tagi i drzewo do panelu filtrów (przy pierwszym otwarciu lub ponowieniu). */
    fun loadFilterOptions(force: Boolean = false) {
        val current = _options.value
        if (!force && (current.isLoading || (current.tags.isNotEmpty() && current.tree.isNotEmpty()))) return
        _options.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val tags = runCatching { repository.getTags() }
            val tree = runCatching { repository.getTree(forceRefresh = force) }
            _options.value = FilterOptions(
                tags = tags.getOrDefault(current.tags),
                tree = tree.getOrDefault(current.tree),
                isLoading = false,
                error = (tags.exceptionOrNull() ?: tree.exceptionOrNull())?.toUserMessage(),
            )
        }
    }

    fun setLocation(id: String?, name: String?) = _filter.update { it.copy(locationId = id, locationName = name) }

    fun toggleTag(id: String) = _filter.update {
        it.copy(tagIds = if (id in it.tagIds) it.tagIds - id else it.tagIds + id)
    }

    fun setMatchAllTags(value: Boolean) = _filter.update { it.copy(matchAllTags = value) }

    fun clearFilters() {
        _filter.value = ItemFilter()
    }

    /** Nazwa tagu do chipa aktywnego filtra. */
    fun tagName(id: String): String = _options.value.tags.firstOrNull { it.id == id }?.name ?: str(R.string.items_tag_fallback)
}
