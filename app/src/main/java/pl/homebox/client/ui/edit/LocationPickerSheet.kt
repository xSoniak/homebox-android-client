// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.edit

import androidx.compose.material3.SheetValue
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.homebox.client.domain.model.TreeNode
import pl.homebox.client.domain.model.TreeRow
import pl.homebox.client.domain.model.allContainerRows
import pl.homebox.client.domain.model.destinationRows
import pl.homebox.client.domain.model.searchContainers

/**
 * Wybór miejsca („gdzie leży”) z drzewa lokalizacji i pudełek.
 * forbidden – węzły niedozwolone (edytowany obiekt i jego zawartość).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationPickerSheet(
    tree: List<TreeNode>,
    selectedId: String?,
    forbidden: Set<String>,
    noneLabel: String,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
    includeItems: Boolean = false,
) {
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    var query by rememberSaveable { mutableStateOf("") }
    val rows: List<TreeRow> = remember(tree, query, forbidden, includeItems) {
        val all = if (includeItems) tree.destinationRows(query) else if (query.isBlank()) tree.allContainerRows() else tree.searchContainers(query)
        all.filter { it.node.id !in forbidden }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(str(R.string.edit_where_question), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(str(R.string.locations_search)) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, str(R.string.common_clear)) }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
            modifier = Modifier.navigationBarsPadding(),
        ) {
            if (query.isBlank()) {
                item {
                    PickerRow(
                        icon = Icons.Outlined.LocationOff,
                        title = noneLabel,
                        subtitle = null,
                        depth = 0,
                        selected = selectedId == null,
                        onClick = { onSelect(null) },
                    )
                }
            }
            items(rows, key = { it.node.id }) { row ->
                PickerRow(
                    icon = if (row.node.isLocation) Icons.Outlined.Place else Icons.Outlined.Inventory2,
                    title = row.node.name,
                    subtitle = row.pathText,
                    depth = row.depth,
                    selected = selectedId == row.node.id,
                    onClick = { onSelect(row.node.id) },
                )
            }
            if (rows.isEmpty() && query.isNotBlank()) {
                item {
                    Text(
                        str(R.string.edit_no_places),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    depth: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(start = (depth * 18).dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp).alpha(0.9f))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
