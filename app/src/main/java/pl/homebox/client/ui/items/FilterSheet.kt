// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.items

import androidx.compose.material3.SheetValue
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.homebox.client.domain.model.TreeRow
import pl.homebox.client.domain.model.allContainerRows
import pl.homebox.client.domain.model.searchContainers
import pl.homebox.client.ui.components.parseTagColor

/**
 * Panel filtrów wysuwany od dołu. Zmiany działają od razu (lista za panelem
 * odświeża się na bieżąco), przycisk „Pokaż wyniki” tylko zamyka panel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(
    filter: ItemFilter,
    options: FilterOptions,
    onToggleTag: (String) -> Unit,
    onMatchAllChange: (Boolean) -> Unit,
    onSelectLocation: (id: String?, name: String?) -> Unit,
    onClear: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    var locationQuery by rememberSaveable { mutableStateOf("") }
    val locationRows: List<TreeRow> = remember(options.tree, locationQuery) {
        if (locationQuery.isBlank()) options.tree.allContainerRows() else options.tree.searchContainers(locationQuery)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(str(R.string.items_filters), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClear, enabled = filter.isActive) { Text(str(R.string.common_clear)) }
                }
            }

            if (options.isLoading && options.tags.isEmpty() && options.tree.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            options.error?.let { error ->
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = onRetry) { Text(str(R.string.common_retry)) }
                    }
                }
            }

            // ---------- Tagi ----------
            if (options.tags.isNotEmpty()) {
                item { SectionTitle(str(R.string.common_tags)) }
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        options.tags.forEach { tag ->
                            val selected = tag.id in filter.tagIds
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleTag(tag.id) },
                                label = { Text(tag.name) },
                                leadingIcon = {
                                    if (selected) {
                                        Icon(Icons.Outlined.Check, null, Modifier.size(18.dp))
                                    } else {
                                        val dot = parseTagColor(tag.color) ?: MaterialTheme.colorScheme.outline
                                        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                                    }
                                },
                            )
                        }
                    }
                }
                if (filter.tagIds.size > 1) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { onMatchAllChange(!filter.matchAllTags) }.padding(vertical = 4.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(str(R.string.filter_match_all), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (filter.matchAllTags) str(R.string.filter_match_all_on)
                                    else str(R.string.filter_match_all_off),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = filter.matchAllTags, onCheckedChange = onMatchAllChange)
                        }
                    }
                }
            }

            // ---------- Lokalizacja ----------
            if (options.tree.isNotEmpty()) {
                item { SectionTitle(str(R.string.common_location)) }
                item {
                    OutlinedTextField(
                        value = locationQuery,
                        onValueChange = { locationQuery = it },
                        placeholder = { Text(str(R.string.locations_search)) },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        trailingIcon = {
                            if (locationQuery.isNotEmpty()) {
                                IconButton(onClick = { locationQuery = "" }) { Icon(Icons.Outlined.Close, str(R.string.common_clear)) }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.extraLarge,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    )
                }
                if (locationQuery.isBlank()) {
                    item {
                        LocationOption(
                            title = str(R.string.filter_all_locations),
                            subtitle = null,
                            depth = 0,
                            isLocation = true,
                            count = null,
                            selected = filter.locationId == null,
                            onClick = { onSelectLocation(null, null) },
                        )
                    }
                }
                items(locationRows, key = { "loc-" + it.node.id }) { row ->
                    LocationOption(
                        title = row.node.name,
                        subtitle = row.pathText,
                        depth = row.depth,
                        isLocation = row.node.isLocation,
                        count = row.node.itemCount,
                        selected = filter.locationId == row.node.id,
                        onClick = { onSelectLocation(row.node.id, row.node.name) },
                    )
                }
                if (locationRows.isEmpty()) {
                    item {
                        Text(
                            str(R.string.filter_no_locations),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
            }
        }
        Button(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .height(50.dp),
        ) { Text(str(R.string.filter_show_results)) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun LocationOption(
    title: String,
    subtitle: String?,
    depth: Int,
    isLocation: Boolean,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(start = (depth * 18).dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Icon(
            if (isLocation) Icons.Outlined.Place else Icons.Outlined.Inventory2,
            contentDescription = null,
            tint = if (isLocation) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        count?.let {
            Text(it.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
