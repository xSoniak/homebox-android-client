// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.admin

import pl.homebox.client.ui.components.LabeledFab
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import pl.homebox.client.util.toUserMessage
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pl.homebox.client.data.remote.dto.NotifierDto
import pl.homebox.client.data.repository.AdminLock
import pl.homebox.client.data.repository.AdminRepository
import javax.inject.Inject

@HiltViewModel
class NotifiersViewModel @Inject constructor(
    private val repo: AdminRepository,
    private val lock: AdminLock,
) : AdminViewModel(lock) {
    private val _items = MutableStateFlow<List<NotifierDto>>(emptyList())
    val items: StateFlow<List<NotifierDto>> = _items.asStateFlow()

    override suspend fun reload() {
        _items.value = repo.notifiers()
    }

    fun save(id: String?, name: String, url: String, active: Boolean) =
        action(if (id == null) str(R.string.admin_notifier_added) else str(R.string.common_saved)) { repo.saveNotifier(id, name, url, active) }

    fun toggle(n: NotifierDto) = action(null) { repo.saveNotifier(n.id, n.name, n.url, !n.isActive) }
    fun delete(id: String) = action(str(R.string.common_deleted)) { repo.deleteNotifier(id) }
    fun test(url: String) = action(str(R.string.admin_notifier_test_sent), refresh = false) { repo.testNotifier(url) }

    /** Wynik testu z okna edycji – pokazywany w oknie (pasek komunikatów jest pod nim niewidoczny). */
    private val _dialogTest = MutableStateFlow<DialogTest?>(null)
    val dialogTest: StateFlow<DialogTest?> = _dialogTest.asStateFlow()

    fun testInDialog(url: String) {
        if (_dialogTest.value == DialogTest.Sending) return
        lock.touch()
        _dialogTest.value = DialogTest.Sending
        viewModelScope.launch {
            _dialogTest.value = try {
                repo.testNotifier(url)
                DialogTest.Sent
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                DialogTest.Failed(e.toUserMessage())
            }
        }
    }

    fun clearDialogTest() {
        _dialogTest.value = null
    }
}

sealed interface DialogTest {
    data object Sending : DialogTest
    data object Sent : DialogTest
    data class Failed(val message: String) : DialogTest
}

/** Powiadomienia (Shoutrrr): przypomnienia o gwarancjach i konserwacji – jak na stronie. */
@Composable
fun NotifiersScreen(onBack: () -> Unit) {
    val snackbar = rememberAdminSnackbar()
    var editing by remember { mutableStateOf<NotifierDto?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    AdminScaffold(
        title = AdminSection.NOTIFIERS.title,
        onBack = onBack,
        snackbar = snackbar,
        floatingActionButton = {
            LabeledFab(
                onClick = { creating = true },
                icon = Icons.Outlined.Add,
                text = str(R.string.common_add),
            )
        },
    ) { top ->
        val vm: NotifiersViewModel = hiltViewModel()
        MessageEffect(vm, snackbar)
        val items by vm.items.collectAsStateWithLifecycle()
        val busy by vm.busy.collectAsStateWithLifecycle()
        var deleting by remember { mutableStateOf<NotifierDto?>(null) }

        AdminContent(vm, top) {
            AdminCard(
                str(R.string.admin_notifiers),
                str(R.string.admin_notifiers_intro),
            ) {
                if (items.isEmpty()) {
                    Text(str(R.string.admin_no_notifiers), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items.forEachIndexed { i, n ->
                    if (i > 0) HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(n.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                maskUrl(n.url),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Switch(checked = n.isActive, onCheckedChange = { vm.toggle(n) }, enabled = !busy)
                        Box {
                            var menu by remember { mutableStateOf(false) }
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, str(R.string.common_more)) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text(str(R.string.admin_send_test)) }, onClick = { menu = false; vm.test(n.url) })
                                DropdownMenuItem(text = { Text(str(R.string.common_edit)) }, onClick = { menu = false; editing = n })
                                DropdownMenuItem(
                                    text = { Text(str(R.string.common_delete), color = MaterialTheme.colorScheme.error) },
                                    onClick = { menu = false; deleting = n },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (creating || editing != null) {
            val testResult by vm.dialogTest.collectAsStateWithLifecycle()
            NotifierDialog(
                initial = editing,
                testResult = testResult,
                onTest = vm::testInDialog,
                onUrlChanged = vm::clearDialogTest,
                onSave = { name, url, active ->
                    vm.clearDialogTest()
                    vm.save(editing?.id, name, url, active)
                    creating = false
                    editing = null
                },
                onDismiss = {
                    vm.clearDialogTest()
                    creating = false
                    editing = null
                },
            )
        }
        deleting?.let { n ->
            ConfirmDialog(
                title = str(R.string.detail_delete_title, n.name),
                text = str(R.string.admin_notifier_delete_text),
                confirmLabel = str(R.string.common_delete),
                destructive = true,
                onConfirm = {
                    deleting = null
                    vm.delete(n.id)
                },
                onDismiss = { deleting = null },
            )
        }
    }
}

@Composable
private fun NotifierDialog(
    initial: NotifierDto?,
    testResult: DialogTest?,
    onTest: (String) -> Unit,
    onUrlChanged: () -> Unit,
    onSave: (String, String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var url by rememberSaveable { mutableStateOf(initial?.url.orEmpty()) }
    var active by rememberSaveable { mutableStateOf(initial?.isActive ?: true) }
    val validUrl = url.contains("://")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) str(R.string.admin_new_notifier) else str(R.string.admin_edit_notifier)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(str(R.string.common_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    url, { url = it; onUrlChanged() },
                    label = { Text(str(R.string.admin_notifier_url)) },
                    placeholder = { Text(str(R.string.admin_notifier_url_example)) },
                    isError = url.isNotBlank() && !validUrl,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(str(R.string.admin_active), modifier = Modifier.weight(1f))
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onTest(url) }, enabled = validUrl && testResult != DialogTest.Sending) { Text(str(R.string.admin_send_test)) }
                    if (testResult == DialogTest.Sending) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
                when (testResult) {
                    DialogTest.Sent -> Text(
                        str(R.string.admin_notifier_test_sent_check),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    is DialogTest.Failed -> Text(
                        str(R.string.admin_notifier_test_failed, testResult.message),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> Unit
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, url, active) }, enabled = name.isNotBlank() && validUrl) { Text(str(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_cancel)) } },
    )
}

/** Adres powiadomienia często zawiera hasło lub token – na liście pokazujemy tylko początek. */
private fun maskUrl(url: String): String {
    val scheme = url.substringBefore("://", "")
    val rest = url.substringAfter("://")
    val host = rest.substringAfter('@').substringBefore('/').substringBefore('?')
    return if (scheme.isEmpty()) url.take(12) + "…" else "$scheme://$host/…"
}
