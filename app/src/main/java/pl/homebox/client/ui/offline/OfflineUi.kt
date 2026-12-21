// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.offline

import pl.homebox.client.util.plural
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.homebox.client.data.remote.ActiveCollection
import pl.homebox.client.data.offline.NetworkStatus
import pl.homebox.client.data.offline.QueuedOp
import pl.homebox.client.data.offline.SyncManager
import java.time.Instant
import pl.homebox.client.util.formatDateTime
import javax.inject.Inject

@HiltViewModel
class OfflineViewModel @Inject constructor(
    private val sync: SyncManager,
    network: NetworkStatus,
    active: ActiveCollection,
) : ViewModel() {
    val accessLost = active.accessLost
    val online: StateFlow<Boolean> = network.online
    val queue: StateFlow<List<QueuedOp>> = sync.queue.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val progress: StateFlow<Pair<Int, Int>?> = sync.syncProgress

    fun syncNow() = sync.syncInBackground()
    fun retryFailed() = sync.syncInBackground(retryFailed = true)
    fun discard(id: Long) = viewModelScope.launch { sync.discard(id) }
}

/** Co pokazuje pastylka u góry ekranu. */
sealed interface PillState {
    data class Offline(val pending: Int) : PillState
    data class Syncing(val done: Int, val total: Int) : PillState
    data class Failed(val count: Int) : PillState
    data class Waiting(val count: Int) : PillState
}

fun pillState(online: Boolean, queue: List<QueuedOp>, progress: Pair<Int, Int>?): PillState? {
    val failed = queue.count { it.failed }
    val active = queue.size - failed
    return when {
        !online -> PillState.Offline(active)
        progress != null -> PillState.Syncing(progress.first, progress.second)
        failed > 0 -> PillState.Failed(failed)
        active > 0 -> PillState.Waiting(active)
        else -> null
    }
}

/** Mała pastylka u góry: „Tryb offline · 3 do wysłania”, „Wysyłanie 2/5”… Kliknięcie = lista zmian. */
@Composable
fun OfflinePill(state: PillState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (state) {
        is PillState.Offline -> scheme.inverseSurface to scheme.inverseOnSurface
        is PillState.Failed -> scheme.errorContainer to scheme.onErrorContainer
        else -> scheme.secondaryContainer to scheme.onSecondaryContainer
    }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = container,
        contentColor = content,
        shadowElevation = 2.dp,
        modifier = modifier,
    ) {
        AnimatedContent(targetState = state, label = "pill") { s ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                when (s) {
                    is PillState.Syncing -> CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = content)
                    else -> Icon(s.icon(), null, Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(s.text(), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

private fun PillState.icon(): ImageVector = when (this) {
    is PillState.Offline -> Icons.Outlined.CloudOff
    is PillState.Syncing -> Icons.Outlined.CloudSync
    is PillState.Failed -> Icons.Outlined.ErrorOutline
    is PillState.Waiting -> Icons.Outlined.CloudUpload
}

private fun PillState.text(): String = when (this) {
    is PillState.Offline -> str(R.string.offline_mode) + if (pending > 0) " · " + plural(R.plurals.offline_to_send, pending) else ""
    is PillState.Syncing -> str(R.string.offline_syncing, done, total)
    is PillState.Failed -> plural(R.plurals.offline_not_sent, count)
    is PillState.Waiting -> plural(R.plurals.offline_changes_to_send, count)
}


/** Lista zmian zapisanych w telefonie: wyślij teraz, ponów nieudane, odrzuć. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingChangesSheet(
    online: Boolean,
    queue: List<QueuedOp>,
    syncing: Boolean,
    onSyncNow: () -> Unit,
    onRetryFailed: () -> Unit,
    onDiscard: (QueuedOp) -> Unit,
    onDismiss: () -> Unit,
) {
    var confirm by remember { mutableStateOf<QueuedOp?>(null) }
    var confirmRetry by remember { mutableStateOf(false) }
    val failed = queue.count { it.failed }
    if (confirmRetry && failed > 0) {
        AlertDialog(
            onDismissRequest = { confirmRetry = false },
            title = { Text(str(R.string.offline_retry_failed)) },
            text = { Text(str(R.string.queue_confirm_retry)) },
            confirmButton = {
                TextButton(enabled = !syncing, onClick = {
                    confirmRetry = false
                    onRetryFailed()
                }) { Text(str(R.string.offline_retry_failed)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRetry = false }) { Text(str(R.string.common_cancel)) }
            },
        )
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text(str(R.string.offline_sheet_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.size(4.dp))
            Text(
                when {
                    !online -> str(R.string.offline_sheet_offline)
                    queue.isEmpty() -> str(R.string.offline_sheet_empty)
                    !syncing && failed > 0 -> str(R.string.offline_sheet_failed)
                    else -> str(R.string.offline_sheet_sending)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSyncNow, enabled = queue.isNotEmpty() && !syncing) {
                    Icon(Icons.Outlined.CloudUpload, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (syncing) str(R.string.offline_sending) else str(R.string.offline_send_now))
                }
                if (failed > 0) {
                    OutlinedButton(onClick = { confirmRetry = true }, enabled = !syncing) {
                        Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str(R.string.offline_retry_failed))
                    }
                }
            }
            Spacer(Modifier.size(8.dp))
            HorizontalDivider()
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(queue, key = { it.id }) { op ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    ) {
                        Icon(
                            if (op.failed) Icons.Outlined.ErrorOutline else Icons.Outlined.Schedule,
                            null,
                            tint = if (op.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(op.label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                op.error ?: str(R.string.offline_saved_at, formatTime(op.createdAt)),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (op.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { confirm = op }, enabled = !syncing) {
                            Icon(Icons.Outlined.Delete, str(R.string.offline_discard))
                        }
                    }
                }
            }
            Spacer(Modifier.size(12.dp))
        }
    }

    confirm?.let { op ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(str(R.string.offline_discard_title)) },
            text = {
                Text(
                    str(R.string.offline_discard_text, op.label)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDiscard(op)
                    confirm = null
                }) { Text(str(R.string.edit_discard), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(str(R.string.common_cancel)) } },
        )
    }
}

private fun formatTime(millis: Long): String = formatDateTime(Instant.ofEpochMilli(millis))
