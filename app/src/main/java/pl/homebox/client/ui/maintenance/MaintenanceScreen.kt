// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.maintenance

import pl.homebox.client.ui.components.LabeledFab
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.homebox.client.R
import pl.homebox.client.domain.model.MaintenanceEntry
import pl.homebox.client.domain.model.MaintenanceForm
import pl.homebox.client.domain.model.MaintenanceStatus
import pl.homebox.client.domain.model.toForm
import pl.homebox.client.ui.components.ErrorState
import pl.homebox.client.ui.components.LoadingState
import pl.homebox.client.ui.components.MessageState
import pl.homebox.client.ui.detail.MaintenancePreview
import pl.homebox.client.ui.edit.DateField
import pl.homebox.client.ui.navigation.LocalFloatingBarPadding
import pl.homebox.client.util.appLocale
import pl.homebox.client.util.formatMoney
import pl.homebox.client.util.str
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Dziennik konserwacji przedmiotu albo zaplanowane terminy w całej kolekcji. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceScreen(
    onBack: () -> Unit,
    onOpenEntity: (String) -> Unit,
    viewModel: MaintenanceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val global = viewModel.entityId == null
    var editing by remember { mutableStateOf<MaintenanceEntry?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var finishing by remember { mutableStateOf<MaintenanceEntry?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.messageShown()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(str(R.string.maintenance_title))
                        Text(
                            if (global) str(R.string.maintenance_scheduled_all) else viewModel.entityName.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, str(R.string.common_back)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = LocalFloatingBarPadding.current)) },
        floatingActionButton = {
            if (!global) {
                LabeledFab(
                    onClick = { creating = true },
                    icon = Icons.Outlined.Add,
                    text = str(R.string.maintenance_add),
                    modifier = Modifier.padding(bottom = LocalFloatingBarPadding.current),
                )
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = { viewModel.load(pull = true) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            when {
                state.loading -> LoadingState()
                state.error != null && state.entries.isEmpty() -> ErrorState(state.error!!, onRetry = { viewModel.load() })
                state.entries.isEmpty() -> MessageState(
                    Icons.Outlined.Build,
                    str(if (global) R.string.maintenance_none_scheduled else R.string.maintenance_empty_title),
                    message = str(if (global) R.string.maintenance_none_scheduled_body else R.string.maintenance_empty_body),
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp + LocalFloatingBarPadding.current),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val (open, done) = state.entries.partition { it.completed == null }
                    if (open.isNotEmpty()) {
                        item(key = "h-open") { GroupHeader(str(R.string.maintenance_group_open)) }
                        items(open, key = { it.id }) { entry ->
                            EntryCard(
                                entry = entry,
                                currency = state.currency,
                                showItem = global,
                                onClick = { if (global && entry.itemId != null) onOpenEntity(entry.itemId) else editing = entry },
                                onDone = { finishing = entry },
                            )
                        }
                    }
                    if (done.isNotEmpty()) {
                        item(key = "h-done") { GroupHeader(str(R.string.maintenance_group_done)) }
                        items(done, key = { it.id }) { entry ->
                            EntryCard(entry, state.currency, showItem = global, onClick = { editing = entry }, onDone = null)
                        }
                    }
                    if (global) {
                        item(key = "hint") {
                            Text(
                                str(R.string.maintenance_server_reminders),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        EntryEditorDialog(
            existing = editing,
            busy = state.busy,
            error = state.dialogError,
            onSave = { form ->
                viewModel.save(editing, form) {
                    creating = false
                    editing = null
                }
            },
            onDelete = editing?.let { entry -> { viewModel.delete(entry) { editing = null } } },
            onDismiss = {
                creating = false
                editing = null
                viewModel.clearDialogError()
            },
        )
    }

    finishing?.let { entry ->
        MarkDoneDialog(
            entry = entry,
            busy = state.busy,
            error = state.dialogError,
            onConfirm = { months -> viewModel.markDone(entry, months) { finishing = null } },
            onDismiss = {
                finishing = null
                viewModel.clearDialogError()
            },
        )
    }
}

@Composable
private fun GroupHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun EntryCard(
    entry: MaintenanceEntry,
    currency: String?,
    showItem: Boolean,
    onClick: () -> Unit,
    onDone: (() -> Unit)?,
) {
    val status = entry.status()
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (showItem && entry.itemName != null) {
                        Text(
                            entry.itemName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(entry.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (showItem) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(status)
                val date = when (status) {
                    MaintenanceStatus.DONE -> entry.completed
                    else -> entry.scheduled
                }
                date?.let {
                    Text(formatDay(it), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.align(Alignment.CenterVertically))
                }
                if (entry.cost > 0) {
                    Text(
                        formatMoney(entry.cost, currency),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
            }
            if (entry.description.isNotBlank()) {
                Text(
                    entry.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onDone != null) {
                TextButton(onClick = onDone, modifier = Modifier.align(Alignment.End)) {
                    Icon(Icons.Outlined.CheckCircle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.maintenance_mark_done))
                }
            } else {
                Spacer(Modifier.size(4.dp))
            }
        }
    }
}

@Composable
private fun StatusPill(status: MaintenanceStatus) {
    val (text, container, content) = when (status) {
        MaintenanceStatus.OVERDUE -> Triple(str(R.string.maintenance_status_overdue), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
        MaintenanceStatus.SOON -> Triple(str(R.string.maintenance_status_soon), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        MaintenanceStatus.PLANNED -> Triple(str(R.string.maintenance_status_planned), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        MaintenanceStatus.DONE -> Triple(str(R.string.maintenance_status_done), MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Pill(text, container, content)
}

@Composable
private fun Pill(text: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.small) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

/** Okno dodawania/edycji wpisu. */
@Composable
private fun EntryEditorDialog(
    existing: MaintenanceEntry?,
    busy: Boolean,
    error: String?,
    onSave: (MaintenanceForm) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var form by remember(existing?.id) {
        // Nowy wpis – najczęściej „zrobione dziś”; dla planu wystarczy wyczyścić datę i wybrać termin.
        mutableStateOf(existing?.toForm() ?: MaintenanceForm(completedDate = LocalDate.now().toString()))
    }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(str(if (existing == null) R.string.maintenance_add else R.string.maintenance_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = form.name,
                    onValueChange = { form = form.copy(name = it) },
                    label = { Text(str(R.string.maintenance_name)) },
                    placeholder = { Text(str(R.string.maintenance_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                DateField(str(R.string.maintenance_scheduled), form.scheduledDate) { form = form.copy(scheduledDate = it) }
                DateField(str(R.string.maintenance_completed), form.completedDate) { form = form.copy(completedDate = it) }
                if (!form.hasDate) {
                    Text(
                        str(R.string.maintenance_need_date),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = form.cost,
                    onValueChange = { form = form.copy(cost = it) },
                    label = { Text(str(R.string.maintenance_cost)) },
                    singleLine = true,
                    isError = form.cost.isNotBlank() && form.costValue == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = form.description,
                    onValueChange = { form = form.copy(description = it) },
                    label = { Text(str(R.string.maintenance_notes)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (onDelete != null) {
                    HorizontalDivider()
                    TextButton(onClick = { confirmDelete = true }, enabled = !busy) {
                        Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(6.dp))
                        Text(str(R.string.maintenance_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(form) }, enabled = form.isValid && !busy) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp).padding(end = 4.dp), strokeWidth = 2.dp)
                Text(str(R.string.common_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(str(R.string.common_cancel)) } },
    )
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(str(R.string.maintenance_delete_title, existing?.name.orEmpty())) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text(str(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(str(R.string.common_cancel)) } },
        )
    }
}

/** „Wykonane” – z opcją zaplanowania kolejnego razu (np. przegląd co roku). */
@Composable
private fun MarkDoneDialog(
    entry: MaintenanceEntry,
    busy: Boolean,
    error: String?,
    onConfirm: (nextInMonths: Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var months by rememberSaveable { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Outlined.EventAvailable, null) },
        title = { Text(str(R.string.maintenance_done_title, entry.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(str(R.string.maintenance_done_text))
                Text(str(R.string.maintenance_next), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(null, 1, 3, 6, 12).forEach { m ->
                        FilterChip(
                            selected = months == m,
                            onClick = { months = m },
                            label = {
                                Text(
                                    when (m) {
                                        null -> str(R.string.maintenance_next_none)
                                        12 -> str(R.string.maintenance_next_year)
                                        else -> pl.homebox.client.util.plural(R.plurals.maintenance_next_months, m, m)
                                    },
                                )
                            },
                        )
                    }
                }
                months?.let {
                    Text(
                        str(R.string.maintenance_next_on, formatDay(LocalDate.now().plusMonths(it.toLong()))),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(months) }, enabled = !busy) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp).padding(end = 4.dp), strokeWidth = 2.dp)
                Text(str(R.string.maintenance_mark_done))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(str(R.string.common_cancel)) } },
    )
}

/** Sekcja w szczegółach przedmiotu: najbliższy termin / ostatni wpis; dotknięcie otwiera dziennik. */
@Composable
fun MaintenanceSection(preview: MaintenancePreview, onOpen: () -> Unit) {
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(str(R.string.maintenance_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                val next = preview.next
                val last = preview.last
                when {
                    next != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(next.status())
                        Text(
                            next.name + (next.scheduled?.let { " · " + formatDay(it) } ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    else -> Text(
                        str(if (preview.count == 0) R.string.maintenance_none_short else R.string.maintenance_nothing_planned),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                last?.completed?.let {
                    Text(
                        str(R.string.maintenance_last, last.name, formatDay(it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Data w średnim formacie języka aplikacji (np. 3 gru 2026). */
private fun formatDay(date: LocalDate): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale()).format(date)
