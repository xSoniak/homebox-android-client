// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.components

import pl.homebox.client.ui.navigation.FloatingHeader
import pl.homebox.client.ui.navigation.glass
import dev.chrisbanes.haze.HazeState
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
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
import androidx.compose.material3.Text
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
    haze: HazeState,
) {
    var menu by remember { mutableStateOf(false) }
    FloatingHeader(
        title = plural(R.plurals.selection_count, count),
        haze = haze,
        leading = {
            IconButton(modifier = Modifier.size(48.dp).glass(haze), onClick = onClose) { Icon(Icons.Outlined.Close, str(R.string.selection_cancel)) }
        },
        trailing = {
            if (onSelectAll != null) {
                IconButton(modifier = Modifier.size(48.dp).glass(haze), onClick = onSelectAll) { Icon(Icons.Outlined.SelectAll, str(R.string.selection_all)) }
            }
            Box {
                IconButton(modifier = Modifier.size(48.dp).glass(haze), onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, str(R.string.common_more)) }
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
    )
}
