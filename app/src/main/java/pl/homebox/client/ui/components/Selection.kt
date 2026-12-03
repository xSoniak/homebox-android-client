// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import pl.homebox.client.R
import pl.homebox.client.ui.bulk.BulkAction
import pl.homebox.client.util.plural
import pl.homebox.client.util.str

/**
 * Górny pasek w trybie zaznaczania (po przytrzymaniu przedmiotu na liście).
 * Akcje na zaznaczonych są w menu ⋮: przeniesienie, tagi, ilość, archiwum i etykiety do druku.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: (() -> Unit)?,
    onMove: () -> Unit,
    onLabels: () -> Unit,
    onBulk: (BulkAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        title = { Text(plural(R.plurals.selection_count, count)) },
        navigationIcon = {
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, str(R.string.selection_cancel)) }
        },
        actions = {
            if (onSelectAll != null) {
                IconButton(onClick = onSelectAll) { Icon(Icons.Outlined.SelectAll, str(R.string.selection_all)) }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, str(R.string.common_more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(str(R.string.move_action)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null) },
                        enabled = count > 0,
                        onClick = {
                            menu = false
                            onMove()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(str(R.string.bulk_tags_action)) },
                        leadingIcon = { Icon(Icons.Outlined.Sell, null) },
                        enabled = count > 0,
                        onClick = {
                            menu = false
                            onBulk(BulkAction.TAGS)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(str(R.string.bulk_quantity_action)) },
                        leadingIcon = { Icon(Icons.Outlined.Numbers, null) },
                        enabled = count > 0,
                        onClick = {
                            menu = false
                            onBulk(BulkAction.QUANTITY)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(str(R.string.archive_action)) },
                        leadingIcon = { Icon(Icons.Outlined.Archive, null) },
                        enabled = count > 0,
                        onClick = {
                            menu = false
                            onBulk(BulkAction.ARCHIVE)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(str(R.string.labels_action_many)) },
                        leadingIcon = { Icon(Icons.Outlined.QrCode2, null) },
                        enabled = count > 0,
                        onClick = {
                            menu = false
                            onLabels()
                        },
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            titleContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            navigationIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            actionIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = modifier,
    )
}
