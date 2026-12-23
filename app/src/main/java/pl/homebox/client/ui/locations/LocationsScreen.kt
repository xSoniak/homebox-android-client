// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.locations

import pl.homebox.client.ui.navigation.HeaderRefreshBox
import pl.homebox.client.ui.components.LabeledFab
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.LayoutDirection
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.graphicsLayer
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import pl.homebox.client.ui.navigation.glass
import pl.homebox.client.ui.navigation.headerFade
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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

    val haze = rememberHazeState()
    // Stała część nagłówka pozostaje poza obszarem przewijania.
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 4.dp)
        ) {
            val wide = maxWidth >= 560.dp
            val tabs: @Composable () -> Unit = {
                LocationTabs(state.tab, state.archivedCount, viewModel::selectTab)
            }
            if (wide) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CollectionHeader(Modifier.weight(1f))
                    Box(Modifier.weight(1.6f)) { tabs() }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CollectionHeader()
                    tabs()
                }
            }
        }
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .headerFade()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = queryText,
                        onValueChange = viewModel::onQueryChange,
                        placeholder = { Text(str(if (archiveTab) R.string.locations_search_archive else R.string.locations_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        trailingIcon = {
                            if (queryText.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onQueryChange("") }) { Icon(Icons.Outlined.Close, str(R.string.common_clear)) }
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier.weight(1f).glass(haze),
                    )
                    if (!archiveTab) IconButton(
                        onClick = viewModel::toggleAll,
                        enabled = state.hasTree && state.query.isBlank(),
                        modifier = Modifier.size(48.dp).glass(haze),
                    ) {
                        Icon(
                            if (state.allExpanded) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore,
                            contentDescription = if (state.allExpanded) str(R.string.locations_collapse_all) else str(R.string.locations_expand_all),
                        )
                    }
                }
            },
        ) { padding ->
            HeaderRefreshBox(
                padding = padding,
                hasContent = if (archiveTab) state.archived.isNotEmpty() else state.rows.isNotEmpty(),
                refreshing = state.isRefreshing,
                onRefresh = { viewModel.load(force = true, pullToRefresh = true) },
            ) { top ->
                when {
                    state.isLoading && !state.hasTree -> LoadingState()
                    archiveTab -> ArchiveList(
                        top = top,
                        haze = haze,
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
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = top + 4.dp, bottom = 88.dp + LocalFloatingBarPadding.current),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().hazeSource(haze),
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
}

@Composable
private fun LocationTabs(selected: LocationsTab, count: Int, onSelect: (LocationsTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val select by rememberUpdatedState(onSelect)
    var drag by remember(selected) { mutableStateOf<Float?>(null) }
    val resting = if (selected == LocationsTab.ARCHIVE) 1f else 0f
    val position = animateFloatAsState(
        targetValue = drag ?: resting,
        animationSpec = if (drag == null) spring() else snap(),
        label = "locationTab",
    )
    fun target(value: Float) = if (value >= 0.5f) LocationsTab.ARCHIVE else LocationsTab.TREE
    val highlighted = drag?.let(::target) ?: selected
    // Przesuwa się tylko tło. Tekst i pola dotykowe zachowują stałe rozmiary.
    val gesture = Modifier.pointerInput(selected, rtl) {
        fun progress(x: Float): Float {
            val fraction = x / size.width.coerceAtLeast(1)
            return ((if (rtl) 1f - fraction else fraction) * 2f - 0.5f).coerceIn(0f, 1f)
        }
        detectHorizontalDragGestures(
            onDragStart = {
                drag = progress(it.x)
                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            },
            onHorizontalDrag = { change, _ ->
                change.consume()
                val next = progress(change.position.x)
                if (target(next) != target(drag ?: resting)) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                drag = next
            },
            onDragEnd = {
                val destination = target(drag ?: resting)
                drag = null
                if (destination != selected) {
                    select(destination)
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                }
            },
            onDragCancel = { drag = null },
        )
    }
    Box(
        Modifier.fillMaxWidth().background(colors.surfaceContainer, CircleShape)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), CircleShape).padding(4.dp)
    ) {
        Box(Modifier.matchParentSize()) {
            Box(
                Modifier.fillMaxWidth(0.5f).fillMaxHeight()
                    .graphicsLayer { translationX = size.width * position.value * (if (rtl) -1f else 1f) }
                    .background(colors.secondaryContainer, CircleShape)
            )
        }
        Row(Modifier.fillMaxWidth().selectableGroup().then(gesture)) {
            LocationsTab.entries.forEach { tab ->
                val tree = tab == LocationsTab.TREE
                val active = tab == selected
                val color = if (tab == highlighted) colors.onSecondaryContainer else colors.onSurfaceVariant
                Row(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape)
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(tab) })
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(if (tree) Icons.Outlined.AccountTree else Icons.Outlined.Archive, null, Modifier.size(20.dp), tint = color)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            tree -> str(R.string.locations_tab_tree)
                            count > 0 -> str(R.string.locations_tab_archive_count, count)
                            else -> str(R.string.locations_tab_archive)
                        },
                        color = color,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
    top: Dp,
    haze: HazeState,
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
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = top + 8.dp, bottom = 24.dp + LocalFloatingBarPadding.current),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().hazeSource(haze),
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
