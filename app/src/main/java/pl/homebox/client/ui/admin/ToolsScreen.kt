package pl.homebox.client.ui.admin

import androidx.annotation.StringRes
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.homebox.client.data.remote.dto.ExportDto
import pl.homebox.client.data.repository.AdminLock
import pl.homebox.client.data.repository.AdminRepository
import pl.homebox.client.data.repository.AdminRepository.Action
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class ToolsViewModel @Inject constructor(
    private val repo: AdminRepository,
    lock: AdminLock,
) : AdminViewModel(lock) {
    private val _exports = MutableStateFlow<List<ExportDto>>(emptyList())
    val exports: StateFlow<List<ExportDto>> = _exports.asStateFlow()

    private var pollJob: Job? = null

    override suspend fun reload() {
        _exports.value = repo.exports()
        if (_exports.value.any { it.inProgress }) startPolling()
    }

    /** Kopia buduje się na serwerze w tle – odświeżamy listę, aż będzie gotowa. */
    private fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            repeat(150) {
                delay(2_000)
                val list = runCatching { repo.exports() }.getOrNull() ?: return@launch
                _exports.value = list
                if (list.none { it.inProgress }) return@launch
            }
        }
    }

    fun runAction(which: Action) = action(null, refresh = false) {
        val n = repo.runAction(which)
        say(str(R.string.admin_action_done, n))
    }

    fun wipe(locations: Boolean, tags: Boolean, maintenance: Boolean) = action(null, refresh = false) {
        val n = repo.wipeInventory(locations, tags, maintenance)
        say(str(R.string.admin_wiped, n))
    }

    fun startBackup() = action(str(R.string.admin_backup_started)) {
        repo.startExport()
        startPolling()
    }

    fun deleteBackup(id: String) = action(str(R.string.admin_backup_deleted)) { repo.deleteExport(id) }

    fun download(path: String, fileName: String, title: String) = action(str(R.string.admin_downloading), refresh = false) {
        repo.download(path, fileName, title)
    }
}

private val ExportDto.inProgress: Boolean get() = status == "pending" || status == "running" || status == "processing"

private data class ActionInfo(val action: Action, @StringRes val titleRes: Int, @StringRes val descriptionRes: Int) {
    val title: String get() = str(titleRes)
    val description: String get() = str(descriptionRes)
}

private val Actions = listOf(
    ActionInfo(Action.ENSURE_ASSET_IDS, R.string.tool_asset_ids, R.string.tool_asset_ids_sub),
    ActionInfo(Action.MISSING_THUMBNAILS, R.string.tool_thumbnails, R.string.tool_thumbnails_sub),
    ActionInfo(Action.SET_PRIMARY_PHOTOS, R.string.tool_primary_photos, R.string.tool_primary_photos_sub),
    ActionInfo(Action.ZERO_TIME_FIELDS, R.string.tool_zero_times, R.string.tool_zero_times_sub),
    ActionInfo(Action.ENSURE_IMPORT_REFS, R.string.tool_import_refs, R.string.tool_import_refs_sub),
)

@Composable
fun ToolsScreen(onBack: () -> Unit) {
    val snackbar = rememberAdminSnackbar()
    AdminScaffold(title = AdminSection.TOOLS.title, onBack = onBack, snackbar = snackbar) {
        val vm: ToolsViewModel = hiltViewModel()
        MessageEffect(vm, snackbar)
        val exports by vm.exports.collectAsStateWithLifecycle()
        val busy by vm.busy.collectAsStateWithLifecycle()
        var confirmAction by remember { mutableStateOf<ActionInfo?>(null) }
        var deleteBackup by remember { mutableStateOf<ExportDto?>(null) }
        var confirmWipe by rememberSaveable { mutableStateOf(false) }
        val today = LocalDate.now().toString()

        AdminContent(vm) {
            AdminCard(str(R.string.admin_export_title), str(R.string.admin_export_sub)) {
                OutlinedButton(
                    onClick = { vm.download("api/v1/entities/export", "homebox-items-$today.csv", str(R.string.admin_export_notification)) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.admin_export_items))
                }
                OutlinedButton(
                    onClick = { vm.download("api/v1/reporting/bill-of-materials", "homebox-bill-of-materials-$today.csv", str(R.string.admin_bom_notification)) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.admin_bom))
                }
                Text(
                    str(R.string.admin_on_website),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AdminCard(str(R.string.admin_backups), str(R.string.admin_backups_sub)) {
                if (exports.isEmpty()) {
                    Text(str(R.string.admin_no_backups), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                exports.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Archive, null, tint = MaterialTheme.colorScheme.outline)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(formatServerDate(e.createdAt), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                when {
                                    e.inProgress -> str(R.string.admin_backup_progress, e.progress)
                                    e.status == "completed" -> formatBytes(e.sizeBytes)
                                    else -> str(R.string.admin_backup_error, e.error ?: e.status)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (e.status == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (e.inProgress) LinearProgressIndicator(progress = { e.progress / 100f }, modifier = Modifier.fillMaxWidth())
                        }
                        if (e.status == "completed") {
                            IconButton(
                                onClick = {
                                    vm.download(
                                        "api/v1/group/exports/${e.id}/download",
                                        "homebox-backup-${e.createdAt?.take(10) ?: today}.zip",
                                        str(R.string.admin_backup_notification),
                                    )
                                },
                                enabled = !busy,
                            ) { Icon(Icons.Outlined.Download, str(R.string.admin_download)) }
                        }
                        IconButton(onClick = { deleteBackup = e }, enabled = !busy && !e.inProgress) { Icon(Icons.Outlined.Delete, str(R.string.common_delete)) }
                    }
                }
                OutlinedButton(onClick = vm::startBackup, enabled = !busy && exports.none { it.inProgress }) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.admin_create_backup))
                }
            }

            AdminCard(str(R.string.admin_repairs), str(R.string.admin_repairs_sub)) {
                Actions.forEachIndexed { i, a ->
                    if (i > 0) HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(a.title, style = MaterialTheme.typography.bodyLarge)
                        Text(a.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { confirmAction = a }, enabled = !busy) { Text(str(R.string.admin_run)) }
                    }
                }
            }

            AdminCard(str(R.string.admin_danger_zone), danger = true) {
                Text(str(R.string.admin_wipe_note), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { confirmWipe = true }, enabled = !busy) {
                    Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.admin_wipe), color = MaterialTheme.colorScheme.error)
                }
            }
        }

        confirmAction?.let { a ->
            ConfirmDialog(
                title = a.title + "?",
                text = a.description + str(R.string.admin_whole_collection),
                confirmLabel = str(R.string.admin_run),
                onConfirm = {
                    confirmAction = null
                    vm.runAction(a.action)
                },
                onDismiss = { confirmAction = null },
            )
        }
        deleteBackup?.let { e ->
            ConfirmDialog(
                title = str(R.string.admin_delete_backup_title),
                text = str(R.string.admin_delete_backup_text, formatServerDate(e.createdAt)),
                confirmLabel = str(R.string.common_delete),
                destructive = true,
                onConfirm = {
                    deleteBackup = null
                    vm.deleteBackup(e.id)
                },
                onDismiss = { deleteBackup = null },
            )
        }
        if (confirmWipe) {
            var withLocations by rememberSaveable { mutableStateOf(false) }
            var withTags by rememberSaveable { mutableStateOf(false) }
            var withMaintenance by rememberSaveable { mutableStateOf(false) }
            ConfirmDialog(
                title = str(R.string.admin_wipe_title),
                text = str(R.string.admin_wipe_text),
                confirmLabel = str(R.string.common_clear),
                destructive = true,
                requireText = str(R.string.admin_confirm_word),
                extra = {
                    CheckRow(str(R.string.admin_wipe_locations), withLocations) { withLocations = it }
                    CheckRow(str(R.string.admin_wipe_tags), withTags) { withTags = it }
                    CheckRow(str(R.string.admin_wipe_maintenance), withMaintenance) { withMaintenance = it }
                },
                onConfirm = {
                    confirmWipe = false
                    vm.wipe(withLocations, withTags, withMaintenance)
                },
                onDismiss = { confirmWipe = false },
            )
        }
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
