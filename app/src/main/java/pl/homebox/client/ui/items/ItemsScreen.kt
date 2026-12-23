// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.items

import pl.homebox.client.ui.navigation.HeaderRefreshBox
import pl.homebox.client.ui.components.LabeledFab
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.draw.clip
import pl.homebox.client.ui.components.SelectionTopBar
import pl.homebox.client.ui.bulk.BulkAction
import pl.homebox.client.ui.bulk.BulkEditDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import pl.homebox.client.ui.labels.LabelSheet
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.InputChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import pl.homebox.client.ui.navigation.headerFade
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import pl.homebox.client.ui.navigation.glass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import pl.homebox.client.ui.navigation.LocalFloatingBarPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import pl.homebox.client.domain.model.EntitySummary
import pl.homebox.client.domain.model.SortOrder
import pl.homebox.client.ui.components.EntityThumbnail
import pl.homebox.client.ui.components.ErrorState
import pl.homebox.client.ui.components.LoadingState
import pl.homebox.client.ui.components.MessageState
import pl.homebox.client.ui.components.TagPill
import pl.homebox.client.ui.components.formatQuantity
import pl.homebox.client.util.toUserMessage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemsScreen(
    onOpenEntity: (String) -> Unit,
    onAdd: () -> Unit,
    searchFocusPending: Boolean = false,
    onSearchFocusHandled: () -> Unit = {},
    pendingLocationFilter: LocationFilterRequest? = null,
    onLocationFilterHandled: () -> Unit = {},
    pendingSearch: String? = null,
    onPendingSearchHandled: () -> Unit = {},
    onStartMove: (List<String>) -> Unit = {},
    onOpenMaintenance: () -> Unit = {},
    viewModel: ItemsViewModel = hiltViewModel(),
) {
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    var labelIds by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var bulk by remember { mutableStateOf<Pair<List<String>, BulkAction>?>(null) }
    val snackbar = remember { SnackbarHostState() }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            message = null
        }
    }
    val overview by viewModel.overview.collectAsStateWithLifecycle()
    // „Wstecz” w trybie zaznaczania najpierw odznacza wszystko.
    BackHandler(enabled = selected.isNotEmpty()) { viewModel.clearSelection() }
    val searchText by viewModel.searchText.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    val items = viewModel.items.collectAsLazyPagingItems()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val fabExpanded by remember { derivedStateOf { gridState.firstVisibleItemIndex == 0 } }

    // Odśwież listę po dodaniu/edycji/usunięciu czegoś w aplikacji.
    val changes by viewModel.changes.collectAsStateWithLifecycle()
    var seenChanges by rememberSaveable { mutableLongStateOf(changes) }
    LaunchedEffect(changes) {
        if (changes != seenChanges) {
            seenChanges = changes
            items.refresh()
        }
    }

    // Kod kreskowy spoza HomeBox ze skanera – wpisz go do wyszukiwarki.
    LaunchedEffect(pendingSearch) {
        if (pendingSearch != null) {
            viewModel.clearFilters()
            viewModel.onSearchTextChange(pendingSearch)
            onPendingSearchHandled()
        }
    }

    // „Pokaż wszystkie przedmioty tutaj” ze szczegółów pudełka/lokalizacji.
    LaunchedEffect(pendingLocationFilter) {
        if (pendingLocationFilter != null) {
            viewModel.setLocation(pendingLocationFilter.id, pendingLocationFilter.name)
            onLocationFilterHandled()
        }
    }
    // Nazwy tagów w chipach aktywnych filtrów wymagają listy tagów.
    LaunchedEffect(filter.tagIds.isNotEmpty()) {
        if (filter.tagIds.isNotEmpty()) viewModel.loadFilterOptions()
    }
    val focus = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    // Kliknięcie okrągłego przycisku „Szukaj” na pasku: kursor do pola wyszukiwania.
    LaunchedEffect(searchFocusPending) {
        if (searchFocusPending) {
            withFrameNanos { }
            runCatching { searchFocusRequester.requestFocus() }
            keyboard?.show()
            // Dopiero na końcu: zmiana flagi anuluje ten efekt (to jego klucz).
            onSearchFocusHandled()
        }
    }

    val headerHaze = rememberHazeState()
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.padding(bottom = LocalFloatingBarPadding.current)) },
        floatingActionButton = {
            if (selected.isEmpty()) LabeledFab(
                onClick = onAdd,
                expanded = fabExpanded,
                icon = Icons.Outlined.Add,
                text = str(R.string.common_add),
                modifier = Modifier.padding(bottom = LocalFloatingBarPadding.current),
            )
        },
        topBar = {
            if (selected.isNotEmpty()) {
                SelectionTopBar(
                    haze = headerHaze,
                    count = selected.size,
                    onClose = viewModel::clearSelection,
                    onSelectAll = { viewModel.selectAll(items.itemSnapshotList.items.map { it.id }) },
                    onMove = {
                        val ids = selected.toList()
                        viewModel.clearSelection()
                        onStartMove(ids)
                    },
                    onLabels = { labelIds = selected.toList() },
                    onBulk = { bulk = selected.toList() to it },
                )
            } else Column(Modifier.headerFade()) {
                SearchHeader(
                    haze = headerHaze,
                    text = searchText,
                    onTextChange = viewModel::onSearchTextChange,
                    sort = sort,
                    onSortChange = viewModel::onSortChange,
                    onSearch = { focus.clearFocus() },
                    focusRequester = searchFocusRequester,
                    activeFilters = filter.activeCount,
                    onOpenFilters = {
                        focus.clearFocus()
                        viewModel.loadFilterOptions()
                        showFilters = true
                    },
                )
                if (filter.isActive) {
                    ActiveFilterChips(
                        filter = filter,
                        tagName = viewModel::tagName,
                        onRemoveLocation = { viewModel.setLocation(null, null) },
                        onRemoveTag = viewModel::toggleTag,
                        onClearAll = viewModel::clearFilters,
                    )
                }
            }
        },
    ) { padding ->
        val refreshState = items.loadState.refresh
        HeaderRefreshBox(
            padding = padding,
            hasContent = items.itemCount > 0,
            refreshing = refreshState is LoadState.Loading && items.itemCount > 0,
            onRefresh = { items.refresh() },
        ) { top ->
            when {
                refreshState is LoadState.Loading && items.itemCount == 0 -> LoadingState()
                refreshState is LoadState.Error && items.itemCount == 0 ->
                    ErrorState(refreshState.error.toUserMessage(), onRetry = { items.retry() })
                refreshState is LoadState.NotLoading && items.itemCount == 0 ->
                    if (filter.isActive) {
                        MessageState(
                            Icons.Outlined.FilterAltOff,
                            str(R.string.items_no_match_title),
                            message = if (searchText.isNotBlank()) str(R.string.items_no_match_text, searchText) else str(R.string.items_no_match_filters),
                            actionLabel = str(R.string.items_clear_filters),
                            onAction = viewModel::clearFilters,
                        )
                    } else if (searchText.isNotBlank()) {
                        MessageState(Icons.Outlined.SearchOff, str(R.string.common_nothing_found), message = str(R.string.items_no_results, searchText))
                    } else {
                        MessageState(Icons.Outlined.Inventory2, str(R.string.items_empty_title), message = str(R.string.items_empty_body))
                    }
                else -> ItemsGrid(
                    top = top,
                    haze = headerHaze,
                    items = items,
                    onOpenEntity = onOpenEntity,
                    gridState = gridState,
                    selected = selected,
                    onToggleSelect = viewModel::toggleSelected,
                    // Karty tylko na „czystej” liście (bez wyszukiwania i filtrów). Przy zaznaczaniu
                    // zostają – inaczej lista przesunęłaby się pod palcem.
                    header = if (searchText.isBlank() && !filter.isActive &&
                        (overview.values != null || overview.due != null)
                    ) {
                        {
                            OverviewCards(
                                state = overview,
                                onOpenMaintenance = onOpenMaintenance,
                                onShowLocation = viewModel::setLocation,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }

    labelIds?.let { ids ->
        LabelSheet(ids = ids, onDismiss = { labelIds = null })
    }

    bulk?.let { (ids, action) ->
        BulkEditDialog(
            ids = ids,
            action = action,
            onDismiss = { bulk = null },
            onDone = {
                bulk = null
                viewModel.clearSelection()
                message = it
            },
        )
    }

    if (showFilters) {
        FilterSheet(
            filter = filter,
            options = options,
            onToggleTag = viewModel::toggleTag,
            onMatchAllChange = viewModel::setMatchAllTags,
            onSelectLocation = viewModel::setLocation,
            onClear = viewModel::clearFilters,
            onRetry = { viewModel.loadFilterOptions(force = true) },
            onDismiss = { showFilters = false },
        )
    }
}

/** Prośba z innego ekranu: pokaż przedmioty w tej lokalizacji/pudełku. */
data class LocationFilterRequest(val id: String, val name: String)

@Composable
private fun ActiveFilterChips(
    filter: ItemFilter,
    tagName: (String) -> String,
    onRemoveLocation: () -> Unit,
    onRemoveTag: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
    ) {
        if (filter.locationId != null) {
            item(key = "loc") {
                InputChip(
                    selected = true,
                    onClick = onRemoveLocation,
                    label = { Text(filter.locationName ?: str(R.string.common_location), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Outlined.Place, null, Modifier.size(18.dp)) },
                    trailingIcon = { Icon(Icons.Outlined.Close, str(R.string.items_remove_filter), Modifier.size(18.dp)) },
                )
            }
        }
        items(filter.tagIds.toList(), key = { "tag-$it" }) { id ->
            InputChip(
                selected = true,
                onClick = { onRemoveTag(id) },
                label = { Text(tagName(id), maxLines = 1) },
                leadingIcon = { Icon(Icons.Outlined.Sell, null, Modifier.size(18.dp)) },
                trailingIcon = { Icon(Icons.Outlined.Close, str(R.string.items_remove_filter), Modifier.size(18.dp)) },
            )
        }
        if (filter.activeCount > 1) {
            item(key = "clear") { TextButton(onClick = onClearAll) { Text(str(R.string.items_clear_all)) } }
        }
    }
}

@Composable
private fun SearchHeader(
    haze: HazeState,
    text: String,
    onTextChange: (String) -> Unit,
    sort: SortOrder,
    onSortChange: (SortOrder) -> Unit,
    onSearch: () -> Unit,
    focusRequester: FocusRequester,
    activeFilters: Int,
    onOpenFilters: () -> Unit,
) {
    var sortMenu by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            placeholder = { Text(str(R.string.items_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            trailingIcon = {
                if (text.isNotEmpty()) {
                    IconButton(onClick = { onTextChange("") }) { Icon(Icons.Outlined.Close, str(R.string.common_clear)) }
                }
            },
            singleLine = true,
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            modifier = Modifier.weight(1f).glass(haze).focusRequester(focusRequester),
        )
        IconButton(onClick = onOpenFilters, modifier = Modifier.size(48.dp).glass(haze)) {
            BadgedBox(badge = { if (activeFilters > 0) Badge { Text(activeFilters.toString()) } }) {
                Icon(Icons.Outlined.FilterList, str(R.string.items_filters))
            }
        }
        Box {
            IconButton(onClick = { sortMenu = true }, modifier = Modifier.size(48.dp).glass(haze)) {
                Icon(Icons.AutoMirrored.Outlined.Sort, str(R.string.items_sort))
            }
            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                SortOrder.entries.forEach { order ->
                    DropdownMenuItem(
                        text = { Text(order.label) },
                        leadingIcon = { RadioButton(selected = order == sort, onClick = null) },
                        onClick = {
                            onSortChange(order)
                            sortMenu = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ItemsGrid(
    top: Dp,
    haze: HazeState,
    items: LazyPagingItems<EntitySummary>,
    onOpenEntity: (String) -> Unit,
    gridState: LazyGridState,
    selected: Set<String>,
    onToggleSelect: (String) -> Unit,
    header: (@Composable () -> Unit)? = null,
) {
    // Karta pojawia się po wczytaniu listy – lista trzyma pozycję pierwszego przedmiotu,
    // więc karta wskoczyłaby nad ekran. Gdy lista była na samej górze, pokaż kartę.
    val hasHeader = header != null
    LaunchedEffect(hasHeader) {
        if (hasHeader && gridState.firstVisibleItemIndex == 1 && gridState.firstVisibleItemScrollOffset == 0) {
            gridState.scrollToItem(0)
        }
    }
    // Telefon w pionie: 1 kolumna; w poziomie / tablet: 2+ kolumny.
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 340.dp),
        state = gridState,
        // Dodatkowe 72 dp, żeby ostatni przedmiot nie chował się pod przyciskiem „Dodaj”.
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = top + 4.dp, bottom = 88.dp + LocalFloatingBarPadding.current),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize().hazeSource(haze),
    ) {
        if (header != null) item(key = "overview", span = { GridItemSpan(maxLineSpan) }) { header() }
        items(count = items.itemCount, key = items.itemKey { it.id }) { index ->
            val item = items[index]
            if (item != null) {
                ItemCard(
                    item,
                    // W trybie zaznaczania dotknięcie zaznacza/odznacza zamiast otwierać.
                    onClick = { if (selected.isEmpty()) onOpenEntity(item.id) else onToggleSelect(item.id) },
                    onLongClick = { onToggleSelect(item.id) },
                    selected = item.id in selected,
                )
            }
        }
        when (val append = items.loadState.append) {
            is LoadState.Loading -> item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                }
            }
            is LoadState.Error -> item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(append.error.toUserMessage(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { items.retry() }) { Text(str(R.string.common_retry)) }
                }
            }
            else -> Unit
        }
    }
}

/**
 * Karta przedmiotu na liście. [onLongClick] – przytrzymanie zaczyna zaznaczanie;
 * [selected] – zaznaczona karta ma inny kolor i znaczek ✓ na miniaturze.
 */
@Composable
fun ItemCard(
    item: EntitySummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    ElevatedCard(
        colors = if (selected) {
            CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            CardDefaults.elevatedCardColors()
        },
        modifier = modifier
            .fillMaxWidth()
            .clip(CardDefaults.elevatedShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                EntityThumbnail(entityId = item.id, attachmentId = item.thumbnailAttachmentId, size = 64.dp)
                if (selected) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = str(R.string.selection_selected),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(2.dp)
                            .background(MaterialTheme.colorScheme.surface, CircleShape)
                            .size(22.dp),
                    )
                }
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.pendingSync) {
                        Spacer(Modifier.size(6.dp))
                        Icon(
                            Icons.Outlined.CloudUpload,
                            contentDescription = str(R.string.offline_pending_item),
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    if (item.quantity != 1.0) {
                        Spacer(Modifier.size(6.dp))
                        Text(
                            "×${item.quantity.formatQuantity()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                val subtitle = listOfNotNull(item.parentName?.let { "📦 $it" }, item.assetId?.let { "#$it" }).joinToString("  ·  ")
                if (subtitle.isNotEmpty()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        maxLines = 1,
                    ) {
                        item.tags.take(4).forEach { TagPill(it) }
                    }
                }
            }
        }
    }
}
