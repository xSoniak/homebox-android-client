// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.admin

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import pl.homebox.client.data.local.SettingsRepository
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
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import pl.homebox.client.data.repository.BackupRestore
import pl.homebox.client.data.repository.RestoreState
import pl.homebox.client.data.files.DownloadsSaver
import pl.homebox.client.data.files.SaveState
import pl.homebox.client.ui.components.openSavedFile
import pl.homebox.client.ui.components.rememberDownloadsAccess
import pl.homebox.client.ui.components.showDownloadsFolder
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class ToolsViewModel @Inject constructor(
    private val repo: AdminRepository,
    private val restorer: BackupRestore,
    private val lock: AdminLock,
    private val saver: DownloadsSaver,
    private val settings: SettingsRepository,
) : AdminViewModel(lock) {
    /** Pobieranie i przywracanie kopii w tle (usługa z powiadomieniem); domyślnie włączone. */
    val backgroundTransfers: StateFlow<Boolean> =
        settings.backgroundTransfers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setBackgroundTransfers(enabled: Boolean) {
        lock.touch()
        viewModelScope.launch { settings.setBackgroundTransfers(enabled) }
    }

    /** Pobieranie pliku do „Pobranych” (trwa także po wyjściu z ekranu). */
    val saving: StateFlow<SaveState?> = saver.state

    /** Przywracanie kopii z pliku (trwa także po wyjściu z ekranu). */
    val restore: StateFlow<RestoreState?> = restorer.state

    fun describeFile(uri: Uri): Pair<String?, Long?> = restorer.describe(uri)

    fun startRestore(uri: Uri, collectionName: String) {
        lock.touch()
        restorer.start(uri, collectionName)
    }

    /** Po zakończeniu: zamknij komunikat i pokaż listę kopii (po sukcesie – już nowej kolekcji). */
    fun dismissRestore() {
        restorer.dismiss()
        load()
    }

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

    fun download(path: String, fileName: String, mimeType: String) {
        lock.touch()
        saver.download(path, fileName, mimeType)
    }

    fun dismissSaving() = saver.dismiss()
}

/** Wpis po przywróceniu kopii z pliku (serwer nie pozwala go pobrać). */
private val ExportDto.isImport: Boolean get() = kind == "import"

/** Nazwa nowej kolekcji: data z nazwy pliku kopii („homebox-backup-2026-12-02.zip”) albo dzisiejsza. */
private fun defaultRestoreName(fileName: String?): String {
    val date = fileName?.let { Regex("\\d{4}-\\d{2}-\\d{2}").find(it)?.value } ?: LocalDate.now().toString()
    return str(R.string.backup_restore_default_name, date)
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
        val restore by vm.restore.collectAsStateWithLifecycle()
        val restoring = restore is RestoreState.Uploading || restore is RestoreState.Processing
        var restoreUri by rememberSaveable { mutableStateOf<Uri?>(null) }
        val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) restoreUri = uri }
        // Po udanym przywróceniu lista kopii dotyczy już nowej kolekcji.
        LaunchedEffect(restore is RestoreState.Done) { if (restore is RestoreState.Done) vm.load() }
        val today = LocalDate.now().toString()
        val saving by vm.saving.collectAsStateWithLifecycle()
        val savingNow = saving is SaveState.Running
        val background by vm.backgroundTransfers.collectAsStateWithLifecycle()
        val withAccess = rememberDownloadsAccess(askNotifications = background)

        AdminContent(vm) {
            AdminCard(str(R.string.admin_export_title), str(R.string.admin_export_sub)) {
                OutlinedButton(
                    onClick = { withAccess { vm.download("api/v1/entities/export", "homebox-items-$today.csv", "text/csv") } },
                    enabled = !busy && !savingNow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.admin_export_items))
                }
                OutlinedButton(
                    onClick = { withAccess { vm.download("api/v1/reporting/bill-of-materials", "homebox-bill-of-materials-$today.csv", "text/csv") } },
                    enabled = !busy && !savingNow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.admin_bom))
                }
                saving?.takeIf { !it.fileName.endsWith(".zip") }?.let { SaveProgress(it, background, onDismiss = vm::dismissSaving) }
                Text(
                    str(R.string.admin_on_website),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AdminCard(str(R.string.admin_backups), str(R.string.admin_backups_sub)) {
                BackgroundSwitch(checked = background, onChange = vm::setBackgroundTransfers)
                HorizontalDivider()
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
                                    e.isImport && e.inProgress -> str(R.string.backup_restore_processing, e.progress)
                                    e.isImport && e.status == "completed" -> str(R.string.backup_restore_imported_row, formatBytes(e.sizeBytes))
                                    e.inProgress -> str(R.string.admin_backup_progress, e.progress)
                                    e.status == "completed" -> formatBytes(e.sizeBytes)
                                    else -> str(R.string.admin_backup_error, e.error ?: e.status)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (e.status == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (e.inProgress) LinearProgressIndicator(progress = { e.progress / 100f }, modifier = Modifier.fillMaxWidth())
                        }
                        if (e.status == "completed" && !e.isImport) {
                            IconButton(
                                onClick = {
                                    withAccess {
                                        vm.download(
                                            "api/v1/group/exports/${e.id}/download",
                                            "homebox-backup-${e.createdAt?.take(10) ?: today}.zip",
                                            "application/zip",
                                        )
                                    }
                                },
                                enabled = !busy && !savingNow,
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
                OutlinedButton(
                    onClick = { pickBackup.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                    enabled = !busy && !restoring,
                ) {
                    Icon(Icons.Outlined.Restore, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.backup_restore_button))
                }
                saving?.takeIf { it.fileName.endsWith(".zip") }?.let { SaveProgress(it, background, onDismiss = vm::dismissSaving) }
                restore?.let { RestoreProgress(it, background, onDismiss = vm::dismissRestore) }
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
                text = a.description + "\n\n" + str(R.string.admin_whole_collection),
                confirmLabel = str(R.string.admin_run),
                onConfirm = {
                    confirmAction = null
                    vm.runAction(a.action)
                },
                onDismiss = { confirmAction = null },
            )
        }
        restoreUri?.let { uri ->
            val (fileName, size) = remember(uri) { vm.describeFile(uri) }
            RestoreDialog(
                fileLabel = listOfNotNull(fileName, size?.let(::formatBytes)).joinToString(" · ").ifEmpty { uri.lastPathSegment.orEmpty() },
                defaultName = remember(uri) { defaultRestoreName(fileName) },
                onConfirm = { name ->
                    restoreUri = null
                    withAccess { vm.startRestore(uri, name) }
                },
                onDismiss = { restoreUri = null },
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
            var withTags by rememberSaveable { mutableStateOf(false) }
            var withMaintenance by rememberSaveable { mutableStateOf(false) }
            ConfirmDialog(
                title = str(R.string.admin_wipe_title),
                text = str(R.string.admin_wipe_text),
                confirmLabel = str(R.string.common_clear),
                destructive = true,
                requireText = str(R.string.admin_confirm_word),
                extra = {
                    CheckRow(str(R.string.admin_wipe_tags), withTags) { withTags = it }
                    CheckRow(str(R.string.admin_wipe_maintenance), withMaintenance) { withMaintenance = it }
                },
                onConfirm = {
                    confirmWipe = false
                    // HomeBox 0.27 i tak usuwa wszystkie obiekty, także lokalizacje (opcja serwera nie działa).
                    vm.wipe(locations = true, tags = withTags, maintenance = withMaintenance)
                },
                onDismiss = { confirmWipe = false },
            )
        }
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RestoreDialog(fileLabel: String, defaultName: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(defaultName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Restore, null) },
        title = { Text(str(R.string.backup_restore_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(str(R.string.backup_restore_text, fileLabel), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(str(R.string.backup_restore_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim()) }, enabled = name.isNotBlank()) { Text(str(R.string.backup_restore_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_cancel)) } },
    )
}

@Composable
private fun RestoreProgress(state: RestoreState, background: Boolean, onDismiss: () -> Unit) {
    HorizontalDivider()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (state) {
            is RestoreState.Uploading -> {
                if (state.total > 0) {
                    val pct = (state.sent * 100 / state.total).toInt().coerceIn(0, 100)
                    Text(str(R.string.backup_restore_uploading, pct), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
                } else {
                    Text(str(R.string.backup_restore_uploading_size, formatBytes(state.sent)), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(keepOpenHint(background), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is RestoreState.Processing -> {
                Text(str(R.string.backup_restore_processing, state.progress), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth())
                Text(keepOpenHint(background), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is RestoreState.Done -> {
                Text(str(R.string.backup_restore_done, state.collectionName), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onDismiss) { Text(str(R.string.common_ok)) }
            }
            is RestoreState.Failed -> {
                Text(state.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onDismiss) { Text(str(R.string.common_ok)) }
            }
        }
    }
}

/** Postęp i wynik pobierania do „Pobranych” – z przyciskami „Otwórz” i „Pokaż w Pobranych”. */
@Composable
private fun SaveProgress(state: SaveState, background: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    HorizontalDivider()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (state) {
            is SaveState.Running -> {
                if (state.total > 0) {
                    val pct = (state.done * 100 / state.total).toInt().coerceIn(0, 100)
                    Text(str(R.string.downloads_progress, state.fileName, pct), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
                } else {
                    Text(str(R.string.downloads_progress_size, state.fileName, formatBytes(state.done)), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (state.fileName.endsWith(".zip")) {
                    Text(keepOpenHint(background), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is SaveState.Done -> {
                Text(str(R.string.downloads_saved, state.file.name), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!state.file.name.endsWith(".zip")) {
                        TextButton(onClick = { openSavedFile(context, state.file) }) { Text(str(R.string.common_open)) }
                    }
                    TextButton(onClick = { showDownloadsFolder(context) }) { Text(str(R.string.downloads_show_folder)) }
                    TextButton(onClick = onDismiss) { Text(str(R.string.common_ok)) }
                }
            }
            is SaveState.Failed -> {
                Text(str(R.string.downloads_failed, state.fileName, state.message), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onDismiss) { Text(str(R.string.common_ok)) }
            }
        }
    }
}

/** Podpowiedź pod paskiem postępu kopii: w tle – postęp w powiadomieniach; bez tła – nie zamykaj aplikacji. */
private fun keepOpenHint(background: Boolean): String =
    str(if (background) R.string.background_transfers_running else R.string.backup_restore_keep_open)

/** Przełącznik „Pobieranie i przywracanie w tle” na górze sekcji kopii zapasowych. */
@Composable
private fun BackgroundSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(str(R.string.background_transfers_title), style = MaterialTheme.typography.bodyLarge)
            Text(
                str(if (checked) R.string.background_transfers_on else R.string.background_transfers_off),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
