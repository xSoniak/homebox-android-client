// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.locations

import pl.homebox.client.ui.components.LabeledFab
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import pl.homebox.client.domain.model.EntitySummary
import pl.homebox.client.ui.components.EntityThumbnail
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.homebox.client.domain.model.TreeRow
import pl.homebox.client.ui.components.ErrorState
import pl.homebox.client.ui.components.LoadingState
import pl.homebox.client.ui.components.MessageState
import pl.homebox.client.ui.navigation.LocalFloatingBarPadding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationsScreen(
    onOpenEntity: (String) -> Unit,
    onAddLocation: () -> Unit,
    viewModel: LocationsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val queryText by viewModel.queryText.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val undoLabel = str(R.string.common_undo)
    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            val result = snackbar.showSnackbar(msg.text, actionLabel = msg.undo?.let { undoLabel }, duration = if (msg.undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) msg.undo?.let(viewModel::undoRestore)
        }
    }
    val archiveTab = state.tab == LocationsTab.ARCHIVE

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.padding(bottom = LocalFloatingBarPadding.current)) },
        floatingActionButton = {
            if (!archiveTab) LabeledFab(
                onClick = onAddLocation,
                icon = Icons.Outlined.AddLocationAlt,
                text = str(R.string.locations_new),
                modifier = Modifier.padding(bottom = LocalFloatingBarPadding.current),
            )
        },
        topBar = {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End))) {
            // Wybór kolekcji (np. inny dom) – nad wyszukiwarką.
            CollectionHeader(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
            // Zakładki: drzewo lokalizacji / archiwum (przywracanie zarchiwizowanych).
            SecondaryTabRow(selectedTabIndex = state.tab.ordinal, modifier = Modifier.padding(top = 4.dp)) {
                Tab(
                    selected = !archiveTab,
                    onClick = { viewModel.selectTab(LocationsTab.TREE) },
                    text = { Text(str(R.string.locations_tab_tree)) },
                    icon = { Icon(Icons.Outlined.AccountTree, null, Modifier.size(20.dp)) },
                )
                Tab(
                    selected = archiveTab,
                    onClick = { viewModel.selectTab(LocationsTab.ARCHIVE) },
                    text = {
                        Text(
                            if (state.archivedCount > 0) str(R.string.locations_tab_archive_count, state.archivedCount)
                            else str(R.string.locations_tab_archive),
                        )
                    },
                    icon = { Icon(Icons.Outlined.Archive, null, Modifier.size(20.dp)) },
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = if (archiveTab) 16.dp else 4.dp, top = 8.dp, bottom = 4.dp),
            ) {
                OutlinedTextField(
                    value = queryText,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = { Text(str(if (archiveTab) R.string.locations_search_archive else R.string.locations_search)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        if (queryText.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) { Icon(Icons.Outlined.Close, str(R.string.common_clear)) }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.extraLarge,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.weight(1f),
                )
                if (!archiveTab) IconButton(onClick = viewModel::toggleAll, enabled = state.hasTree && state.query.isBlank()) {
                    Icon(
                        if (state.allExpanded) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore,
                        contentDescription = if (state.allExpanded) str(R.string.locations_collapse_all) else str(R.string.locations_expand_all),
                    )
                }
            }
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.load(force = true, pullToRefresh = true) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            when {
                state.isLoading && !state.hasTree -> LoadingState()
                archiveTab -> ArchiveList(
                    items = state.archived,
                    query = state.query,
                    restoring = state.restoring,
                    onOpen = onOpenEntity,
                    onRestore = viewModel::restore,
                )
                state.error != null && !state.hasTree -> ErrorState(state.error!!, onRetry = { viewModel.load() })
                state.rows.isEmpty() && state.query.isNotBlank() ->
                    MessageState(Icons.Outlined.SearchOff, str(R.string.common_nothing_found), message = str(R.string.locations_no_results, state.query))
                state.rows.isEmpty() ->
                    MessageState(Icons.Outlined.Place, str(R.string.locations_empty_title), message = str(R.string.locations_empty_body))
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp + LocalFloatingBarPadding.current),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
                    ) {
                        items(state.rows, key = { it.node.id }) { row ->
                            TreeRowItem(
                                row = row,
                                onClick = { onOpenEntity(row.node.id) },
                                onToggle = { viewModel.toggle(row.node.id) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TreeRowItem(
    row: TreeRow,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val node = row.node
    val arrowRotation by animateFloatAsState(if (row.expanded) 90f else 0f, label = "arrow")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (row.depth == 0) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth().padding(start = (row.depth * 20).dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        ) {
            // Strzałka rozwijania (stała szerokość, żeby nazwy były wyrównane).
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                if (row.expandable) {
                    IconButton(onClick = onToggle) {
                        Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = if (row.expanded) str(R.string.locations_collapse) else str(R.string.locations_expand),
                            modifier = Modifier.rotate(arrowRotation),
                        )
                    }
                }
            }
            Icon(
                if (node.isLocation) Icons.Outlined.Place else Icons.Outlined.Inventory2,
                contentDescription = null,
                tint = if (node.isLocation) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    node.name,
                    style = if (row.depth == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                row.pathText?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            CountBadge(node.itemCount)
        }
    }
}

@Composable
private fun CountBadge(count: Int) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (count > 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (count > 0) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.outline,
    ) {
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

/** Zarchiwizowane przedmioty, pudełka i lokalizacje z przyciskiem „Przywróć”. */
@Composable
private fun ArchiveList(
    items: List<EntitySummary>,
    query: String,
    restoring: Set<String>,
    onOpen: (String) -> Unit,
    onRestore: (EntitySummary) -> Unit,
) {
    if (items.isEmpty()) {
        if (query.isNotBlank()) {
            MessageState(Icons.Outlined.SearchOff, str(R.string.common_nothing_found), message = str(R.string.archive_no_results, query))
        } else {
            MessageState(Icons.Outlined.Archive, str(R.string.archive_empty_title), message = str(R.string.archive_empty_body))
        }
        return
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp + LocalFloatingBarPadding.current),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
        ) {
            item(key = "hint") {
                Text(
                    str(R.string.archive_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
            items(items, key = { it.id }) { item ->
                ArchivedRow(
                    item = item,
                    restoring = item.id in restoring,
                    onClick = { onOpen(item.id) },
                    onRestore = { onRestore(item) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun ArchivedRow(
    item: EntitySummary,
    restoring: Boolean,
    onClick: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (item.isLocation) {
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Place, null, tint = MaterialTheme.colorScheme.primary)
                }
            } else {
                EntityThumbnail(entityId = item.id, attachmentId = item.thumbnailAttachmentId, size = 56.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = onRestore, enabled = !restoring) {
                Icon(Icons.Outlined.Unarchive, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(str(R.string.restore_short))
            }
        }
    }
}
