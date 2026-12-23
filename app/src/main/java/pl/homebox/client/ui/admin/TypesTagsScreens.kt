// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.admin

import pl.homebox.client.ui.components.LabeledFab
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pl.homebox.client.data.remote.dto.EntityTypeFullDto
import pl.homebox.client.data.remote.dto.TagFullDto
import pl.homebox.client.data.repository.AdminLock
import pl.homebox.client.data.repository.AdminRepository
import pl.homebox.client.ui.components.parseTagColor
import javax.inject.Inject

// ====================================================================== typy obiektów

@HiltViewModel
class TypesViewModel @Inject constructor(
    private val repo: AdminRepository,
    lock: AdminLock,
) : AdminViewModel(lock) {
    private val _items = MutableStateFlow<List<EntityTypeFullDto>>(emptyList())
    val items: StateFlow<List<EntityTypeFullDto>> = _items.asStateFlow()

    override suspend fun reload() {
        _items.value = repo.entityTypes()
    }

    fun save(existing: EntityTypeFullDto?, name: String, isLocation: Boolean) =
        action(if (existing == null) str(R.string.admin_type_added) else str(R.string.common_saved)) { repo.saveEntityType(existing, name, isLocation) }

    fun delete(id: String) = action(str(R.string.admin_type_deleted)) { repo.deleteEntityType(id) }
}

@Composable
fun TypesScreen(onBack: () -> Unit) {
    val snackbar = rememberAdminSnackbar()
    var creating by rememberSaveable { mutableStateOf(false) }
    AdminScaffold(
        title = AdminSection.TYPES.title,
        onBack = onBack,
        snackbar = snackbar,
        floatingActionButton = {
            LabeledFab(onClick = { creating = true }, icon = Icons.Outlined.Add, text = str(R.string.admin_new_type))
        },
    ) { top ->
        val vm: TypesViewModel = hiltViewModel()
        MessageEffect(vm, snackbar)
        val items by vm.items.collectAsStateWithLifecycle()
        val busy by vm.busy.collectAsStateWithLifecycle()
        var editing by remember { mutableStateOf<EntityTypeFullDto?>(null) }
        var deleting by remember { mutableStateOf<EntityTypeFullDto?>(null) }

        AdminContent(vm, top) {
            AdminCard(
                str(R.string.admin_types),
                str(R.string.admin_types_intro),
            ) {
                items.forEachIndexed { i, t ->
                    if (i > 0) HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (t.isLocation) Icons.Outlined.Place else Icons.Outlined.Inventory2,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (t.isLocation) str(R.string.common_location) else str(R.string.admin_type_item),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { editing = t }, enabled = !busy) { Icon(Icons.Outlined.Edit, str(R.string.common_edit)) }
                        IconButton(onClick = { deleting = t }, enabled = !busy) { Icon(Icons.Outlined.Delete, str(R.string.common_delete)) }
                    }
                }
            }
        }

        if (creating || editing != null) {
            TypeDialog(
                initial = editing,
                onSave = { name, isLocation ->
                    vm.save(editing, name, isLocation)
                    creating = false
                    editing = null
                },
                onDismiss = {
                    creating = false
                    editing = null
                },
            )
        }
        deleting?.let { t ->
            ConfirmDialog(
                title = str(R.string.admin_delete_type_title, t.name),
                text = str(R.string.admin_delete_type_text),
                confirmLabel = str(R.string.common_delete),
                destructive = true,
                onConfirm = {
                    deleting = null
                    vm.delete(t.id)
                },
                onDismiss = { deleting = null },
            )
        }
    }
}

@Composable
private fun TypeDialog(initial: EntityTypeFullDto?, onSave: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var isLocation by rememberSaveable { mutableStateOf(initial?.isLocation ?: false) }
    val switchesKind = initial != null && initial.isLocation != isLocation
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) str(R.string.admin_new_type) else str(R.string.admin_edit_type)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(str(R.string.common_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(str(R.string.admin_is_location), style = MaterialTheme.typography.bodyLarge)
                        Text(str(R.string.admin_is_location_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = isLocation, onCheckedChange = { isLocation = it })
                }
                if (switchesKind) {
                    Text(
                        if (isLocation) str(R.string.admin_type_kind_warning_loc) else str(R.string.admin_type_kind_warning_item),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, isLocation) }, enabled = name.isNotBlank()) { Text(str(R.string.common_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_cancel)) } },
    )
}

// ====================================================================== tagi

private const val EMPTY_UUID = "00000000-0000-0000-0000-000000000000"
private fun String?.realParent(): String? = this?.takeIf { it.isNotBlank() && it != EMPTY_UUID }

@HiltViewModel
class TagsViewModel @Inject constructor(
    private val repo: AdminRepository,
    lock: AdminLock,
) : AdminViewModel(lock) {
    private val _items = MutableStateFlow<List<TagFullDto>>(emptyList())
    val items: StateFlow<List<TagFullDto>> = _items.asStateFlow()

    override suspend fun reload() {
        _items.value = repo.tags()
    }

    fun save(existing: TagFullDto?, name: String, color: String?, parentId: String?) =
        action(if (existing == null) str(R.string.admin_tag_added) else str(R.string.common_saved)) { repo.saveTag(existing, name, color, parentId) }

    fun delete(id: String) = action(str(R.string.admin_tag_deleted)) { repo.deleteTag(id) }
}

/** Tag z głębokością w drzewie (tagi mogą mieć tag nadrzędny). */
private data class TagRow(val tag: TagFullDto, val depth: Int)

private fun List<TagFullDto>.asTree(): List<TagRow> {
    val byParent = groupBy { it.parentId.realParent()?.takeIf { p -> any { t -> t.id == p } } }
    val out = mutableListOf<TagRow>()
    fun visit(parent: String?, depth: Int) {
        byParent[parent].orEmpty().forEach { t ->
            out += TagRow(t, depth)
            if (depth < 10) visit(t.id, depth + 1)
        }
    }
    visit(null, 0)
    return out
}

@Composable
fun TagsScreen(onBack: () -> Unit) {
    val snackbar = rememberAdminSnackbar()
    var creating by rememberSaveable { mutableStateOf(false) }
    AdminScaffold(
        title = AdminSection.TAGS.title,
        onBack = onBack,
        snackbar = snackbar,
        floatingActionButton = {
            LabeledFab(onClick = { creating = true }, icon = Icons.Outlined.Add, text = str(R.string.edit_new_tag))
        },
    ) { top ->
        val vm: TagsViewModel = hiltViewModel()
        MessageEffect(vm, snackbar)
        val items by vm.items.collectAsStateWithLifecycle()
        val busy by vm.busy.collectAsStateWithLifecycle()
        var editing by remember { mutableStateOf<TagFullDto?>(null) }
        var deleting by remember { mutableStateOf<TagFullDto?>(null) }

        AdminContent(vm, top) {
            AdminCard(str(R.string.admin_tags_count, items.size), str(R.string.admin_tags_hint)) {
                items.asTree().forEach { row ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !busy) { editing = row.tag }
                            .padding(start = (row.depth * 20).dp, top = 6.dp, bottom = 6.dp),
                    ) {
                        Box(
                            Modifier.size(14.dp).clip(CircleShape)
                                .background(parseTagColor(row.tag.color) ?: MaterialTheme.colorScheme.outlineVariant)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(row.tag.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = { deleting = row.tag }, enabled = !busy) { Icon(Icons.Outlined.Delete, str(R.string.common_delete)) }
                    }
                }
            }
        }

        if (creating || editing != null) {
            TagDialog(
                initial = editing,
                all = items,
                onSave = { name, color, parent ->
                    vm.save(editing, name, color, parent)
                    creating = false
                    editing = null
                },
                onDismiss = {
                    creating = false
                    editing = null
                },
            )
        }
        deleting?.let { t ->
            ConfirmDialog(
                title = str(R.string.admin_delete_tag_title, t.name),
                text = str(R.string.admin_delete_tag_text),
                confirmLabel = str(R.string.common_delete),
                destructive = true,
                onConfirm = {
                    deleting = null
                    vm.delete(t.id)
                },
                onDismiss = { deleting = null },
            )
        }
    }
}

/** Kolory do wyboru (jak paleta na stronie). */
private val TagColors = listOf(
    "#ef4444", "#f97316", "#f59e0b", "#eab308", "#84cc16", "#22c55e",
    "#14b8a6", "#06b6d4", "#3b82f6", "#6366f1", "#a855f7", "#ec4899",
    "#78716c", "#64748b",
)

@Composable
private fun TagDialog(
    initial: TagFullDto?,
    all: List<TagFullDto>,
    onSave: (String, String?, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(initial?.color?.takeIf { it.isNotBlank() }) }
    var parent by rememberSaveable { mutableStateOf(initial?.parentId.realParent()) }
    var pickParent by rememberSaveable { mutableStateOf(false) }
    // Nie można wybrać siebie ani swoich „dzieci” jako rodzica.
    val forbidden = remember(initial, all) {
        if (initial == null) emptySet() else buildSet {
            fun visit(id: String) {
                add(id)
                all.filter { it.parentId.realParent() == id }.forEach { visit(it.id) }
            }
            visit(initial.id)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) str(R.string.edit_new_tag) else str(R.string.admin_edit_tag)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(str(R.string.common_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(str(R.string.admin_color), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ColorDot(null, selected = color == null) { color = null }
                    TagColors.forEach { c -> ColorDot(c, selected = color.equals(c, ignoreCase = true)) { color = c } }
                }
                Text(str(R.string.admin_parent_tag), style = MaterialTheme.typography.labelLarge)
                OutlinedButton(onClick = { pickParent = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(all.firstOrNull { it.id == parent }?.name ?: str(R.string.admin_no_parent_tag), modifier = Modifier.weight(1f))
                    Icon(Icons.Outlined.ArrowDropDown, null)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, color, parent) }, enabled = name.isNotBlank()) { Text(str(R.string.common_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_cancel)) } },
    )
    if (pickParent) {
        AlertDialog(
            onDismissRequest = { pickParent = false },
            title = { Text(str(R.string.admin_parent_tag)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    item {
                        AssistChip(onClick = { parent = null; pickParent = false }, label = { Text(str(R.string.admin_no_parent_tag)) })
                    }
                    items(all.filter { it.id !in forbidden }, key = { it.id }) { t ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { parent = t.id; pickParent = false }.padding(vertical = 10.dp),
                        ) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(parseTagColor(t.color) ?: MaterialTheme.colorScheme.outlineVariant))
                            Spacer(Modifier.width(10.dp))
                            Text(t.name, modifier = Modifier.weight(1f))
                            if (t.id == parent) Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickParent = false }) { Text(str(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun ColorDot(hex: String?, selected: Boolean, onClick: () -> Unit) {
    val fill = hex?.let { parseTagColor(it) } ?: MaterialTheme.colorScheme.surfaceContainerHighest
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(fill)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (hex == null) Text("–", style = MaterialTheme.typography.labelLarge)
    }
}
