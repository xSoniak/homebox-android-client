// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.edit

import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import pl.homebox.client.ui.components.WarningBanner
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import pl.homebox.client.ui.components.PhotoPickerLauncher
import pl.homebox.client.ui.components.rememberPhotoPicker
import pl.homebox.client.ui.detail.UploadProgressCard
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import pl.homebox.client.ui.navigation.glass
import dev.chrisbanes.haze.rememberHazeState
import pl.homebox.client.ui.navigation.FloatingHeader
import pl.homebox.client.ui.navigation.scrollUnderHeader
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.homebox.client.domain.model.EntityForm
import pl.homebox.client.domain.model.FieldDraft
import pl.homebox.client.domain.model.FieldType
import pl.homebox.client.domain.model.pathTo
import pl.homebox.client.ui.components.ErrorState
import pl.homebox.client.ui.components.LoadingState
import pl.homebox.client.ui.components.parseTagColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntityEditScreen(
    onClose: () -> Unit,
    onCreated: (String) -> Unit,
    viewModel: EntityEditViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showNewTag by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val picker = rememberPhotoPicker(onPicked = viewModel::addPhotos)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            val failed = when (event) {
                is EditEvent.Created -> event.failedPhotos
                is EditEvent.Updated -> event.failedPhotos
                is EditEvent.SavedAndNext -> event.failedPhotos
            }
            val offline = (event as? EditEvent.Created)?.offline == true || (event as? EditEvent.Updated)?.offline == true
            when {
                failed > 0 -> Toast.makeText(
                    context,
                    str(R.string.edit_photos_failed, failed),
                    Toast.LENGTH_LONG,
                ).show()
                offline -> Toast.makeText(
                    context,
                    str(R.string.edit_saved_offline),
                    Toast.LENGTH_LONG,
                ).show()
            }
            when (event) {
                is EditEvent.Created -> onCreated(event.id)
                is EditEvent.Updated -> onClose()
                is EditEvent.SavedAndNext -> Unit
            }
        }
    }

    val tryClose = { if (state.isDirty) confirmDiscard = true else onClose() }
    BackHandler(enabled = state.isDirty) { confirmDiscard = true }

    val title = when {
        !viewModel.isNew -> str(R.string.edit_title_edit)
        viewModel.createsLocation -> str(R.string.locations_new)
        else -> str(R.string.edit_title_new_item)
    }

    val headerHaze = rememberHazeState()
    Scaffold(
        topBar = {
            FloatingHeader(
                title = title,
                haze = headerHaze,
                leading = {
                    IconButton(onClick = tryClose, modifier = Modifier.size(48.dp).glass(headerHaze)) {
                        Icon(Icons.Outlined.Close, str(R.string.common_close))
                    }
                },
                trailing = {
                    if (state.isSaving) {
                        CircularProgressIndicator(Modifier.padding(end = 16.dp).size(24.dp), strokeWidth = 2.dp)
                    } else if (!viewModel.isNew) {
                        TextButton(
                            onClick = { viewModel.save() },
                            enabled = !state.isLoading && state.loadError == null,
                            modifier = Modifier.glass(headerHaze),
                        ) {
                            Icon(Icons.Outlined.Check, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str(R.string.common_save))
                        }
                    }
                },
            )
        },
        bottomBar = {
            // Dodawanie: dwa przyciski na dole, nad klawiaturą – „Zapisz i dodaj następny”
            // przyspiesza katalogowanie całego pudełka.
            if (viewModel.isNew && !state.isLoading && state.loadError == null) {
                SaveBar(
                    saving = state.isSaving,
                    onSave = { viewModel.save() },
                    onSaveAndNext = { viewModel.save(addNext = true) },
                )
            }
        },
    ) { padding ->
        when {
            state.isLoading -> LoadingState(Modifier.padding(padding))
            state.loadError != null -> ErrorState(state.loadError!!, onRetry = viewModel::load, modifier = Modifier.padding(padding))
            else -> {
                val scroll = rememberScrollState()
                // Po „Zapisz i dodaj następny” – z powrotem na górę formularza.
                LaunchedEffect(state.resetCounter) { if (state.resetCounter > 0) scroll.animateScrollTo(0) }
                Box(
                    // Przy dodawaniu klawiaturę „omija” już dolny pasek z przyciskami.
                    Modifier.fillMaxSize()
                        .then(if (viewModel.isNew) Modifier else Modifier.imePadding())
                        .scrollUnderHeader(padding, scroll, headerHaze),
                    contentAlignment = Alignment.TopCenter,
                ) {
                FormContent(
                    state = state,
                    isNew = viewModel.isNew,
                    onChange = viewModel::update,
                    onQuantityDelta = viewModel::changeQuantity,
                    onToggleTag = viewModel::toggleTag,
                    onNewTag = { showNewTag = true },
                    onPickParent = { showPicker = true },
                    onAddField = viewModel::addField,
                    onUpdateField = viewModel::updateField,
                    onRemoveField = viewModel::removeField,
                    picker = picker,
                    onRemovePhoto = viewModel::removePhoto,
                )
                }
            }
        }
    }

    if (showPicker) {
        LocationPickerSheet(
            tree = state.tree,
            selectedId = state.form.parentId,
            forbidden = state.forbiddenParents,
            noneLabel = if (state.isLocationType) str(R.string.edit_none_location) else str(R.string.edit_no_place),
            onSelect = { id ->
                viewModel.update { it.copy(parentId = id) }
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }

    if (showNewTag) {
        NewTagDialog(
            onConfirm = { name ->
                viewModel.createTag(name)
                showNewTag = false
            },
            onDismiss = { showNewTag = false },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(str(R.string.edit_discard_title)) },
            text = { Text(str(R.string.edit_discard_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onClose()
                }) { Text(str(R.string.edit_discard)) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(str(R.string.edit_keep_editing)) } },
        )
    }
}

@Composable
private fun FormContent(
    state: EditUiState,
    isNew: Boolean,
    onChange: ((EntityForm) -> EntityForm) -> Unit,
    onQuantityDelta: (Int) -> Unit,
    onToggleTag: (String) -> Unit,
    onNewTag: () -> Unit,
    onPickParent: () -> Unit,
    onAddField: () -> Unit,
    onUpdateField: (Long, (FieldDraft) -> FieldDraft) -> Unit,
    onRemoveField: (Long) -> Unit,
    picker: PhotoPickerLauncher,
    onRemovePhoto: (Uri) -> Unit,
) {
    val form = state.form
    val err = state.showErrors
    val nameFocus = remember { FocusRequester() }
    // Kursor w nazwie: przy otwarciu nowego formularza i po każdym „Zapisz i dodaj następny”.
    LaunchedEffect(state.resetCounter) { if (isNew) runCatching { nameFocus.requestFocus() } }

    Column(
        Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.series?.let { SeriesCard(it) }
        if (state.isPartial) {
            WarningBanner(
                str(R.string.edit_partial_warning)
            )
        }
        state.saveError?.let {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(it, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
            }
        }
        state.upload?.let { (done, total) -> UploadProgressCard(done, total) }

        OutlinedTextField(
            value = form.name,
            onValueChange = { v -> onChange { it.copy(name = v) } },
            label = { Text(str(R.string.edit_name_required)) },
            singleLine = true,
            isError = err && state.nameError != null,
            supportingText = if (err && state.nameError != null) ({ Text(state.nameError!!) }) else null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
        )

        // Typ (Przedmiot / Pudełko / Lokalizacja …)
        if (state.types.isNotEmpty()) {
            Text(str(R.string.detail_type), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.types.size <= 4) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    state.types.forEachIndexed { i, type ->
                        SegmentedButton(
                            selected = form.typeId == type.id,
                            onClick = { onChange { it.copy(typeId = type.id) } },
                            shape = SegmentedButtonDefaults.itemShape(i, state.types.size),
                        ) { Text(type.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.types.forEach { type ->
                        FilterChip(
                            selected = form.typeId == type.id,
                            onClick = { onChange { it.copy(typeId = type.id) } },
                            label = { Text(type.name) },
                        )
                    }
                }
            }
        }

        // Gdzie leży
        ParentCard(state = state, onClick = onPickParent)

        PendingPhotos(photos = state.pendingPhotos, picker = picker, onRemove = onRemovePhoto, isNew = isNew)

        if (!state.isLocationType) {
            QuantityRow(
                value = form.quantity,
                error = if (err) state.quantityError else null,
                onValueChange = { v -> onChange { it.copy(quantity = v) } },
                onDelta = onQuantityDelta,
            )
        }

        OutlinedTextField(
            value = form.description,
            onValueChange = { v -> onChange { it.copy(description = v) } },
            label = { Text(str(R.string.detail_description)) },
            minLines = 2,
            maxLines = 6,
            isError = state.descriptionError != null,
            supportingText = state.descriptionError?.let { e -> { Text(e) } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )

        // Tagi
        Text(str(R.string.common_tags), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.tags.forEach { tag ->
                val selected = tag.id in form.tagIds
                FilterChip(
                    selected = selected,
                    onClick = { onToggleTag(tag.id) },
                    label = { Text(tag.name) },
                    leadingIcon = {
                        if (selected) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp))
                        else Box(
                            Modifier.size(10.dp).clip(CircleShape)
                                .background(parseTagColor(tag.color) ?: MaterialTheme.colorScheme.outline)
                        )
                    },
                )
            }
            AssistChip(
                onClick = onNewTag,
                label = { Text(str(R.string.edit_new_tag)) },
                leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) },
            )
        }

        CollapsibleSection(str(R.string.offline_stage_details), initiallyOpen = !isNew && (form.manufacturer + form.modelNumber + form.serialNumber + form.notes).isNotBlank()) {
            OutlinedTextField(
                value = form.manufacturer, onValueChange = { v -> onChange { it.copy(manufacturer = v) } },
                label = { Text(str(R.string.detail_manufacturer)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.modelNumber, onValueChange = { v -> onChange { it.copy(modelNumber = v) } },
                label = { Text(str(R.string.detail_model)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.serialNumber, onValueChange = { v -> onChange { it.copy(serialNumber = v) } },
                label = { Text(str(R.string.detail_serial)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.notes, onValueChange = { v -> onChange { it.copy(notes = v) } },
                label = { Text(str(R.string.detail_notes)) }, minLines = 2, maxLines = 6, modifier = Modifier.fillMaxWidth(),
            )
            SwitchRow(str(R.string.detail_insured), form.insured) { v -> onChange { it.copy(insured = v) } }
        }

        if (!state.isLocationType) {
            CollapsibleSection(
                str(R.string.detail_purchase),
                initiallyOpen = !isNew && (form.purchaseDate + form.purchaseFrom + form.warrantyExpires + form.warrantyDetails).isNotBlank(),
            ) {
                DateField(str(R.string.detail_purchase_date), form.purchaseDate) { v -> onChange { it.copy(purchaseDate = v) } }
                OutlinedTextField(
                    value = form.purchaseFrom, onValueChange = { v -> onChange { it.copy(purchaseFrom = v) } },
                    label = { Text(str(R.string.edit_shop)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = form.purchasePrice, onValueChange = { v -> onChange { it.copy(purchasePrice = v) } },
                    label = { Text(str(R.string.detail_price)) }, singleLine = true,
                    isError = state.priceError != null,
                    supportingText = state.priceError?.let { e -> { Text(e) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                SwitchRow(str(R.string.edit_lifetime_warranty), form.lifetimeWarranty) { v -> onChange { it.copy(lifetimeWarranty = v) } }
                if (!form.lifetimeWarranty) {
                    DateField(str(R.string.detail_warranty_until), form.warrantyExpires) { v -> onChange { it.copy(warrantyExpires = v) } }
                }
                OutlinedTextField(
                    value = form.warrantyDetails, onValueChange = { v -> onChange { it.copy(warrantyDetails = v) } },
                    label = { Text(str(R.string.detail_warranty_details)) }, minLines = 1, maxLines = 4, modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        CollapsibleSection(str(R.string.detail_custom_fields) + if (form.fields.isNotEmpty()) " (${form.fields.size})" else "", initiallyOpen = form.fields.isNotEmpty()) {
            form.fields.forEach { field ->
                CustomFieldEditor(
                    field = field,
                    onChange = { t -> onUpdateField(field.key, t) },
                    onRemove = { onRemoveField(field.key) },
                )
            }
            TextButton(onClick = onAddField) {
                Icon(Icons.Outlined.Add, null)
                Spacer(Modifier.width(6.dp))
                Text(str(R.string.edit_add_field))
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ParentCard(state: EditUiState, onClick: () -> Unit) {
    val parentId = state.form.parentId
    val path = remember(state.tree, parentId) { parentId?.let { state.tree.pathTo(it) } }
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            val last = path?.lastOrNull()
            Icon(
                when {
                    parentId == null -> Icons.Outlined.LocationOff
                    last?.isLocation == true -> Icons.Outlined.Place
                    else -> Icons.Outlined.Inventory2
                },
                null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(str(R.string.edit_where), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    when {
                        parentId == null -> if (state.isLocationType) str(R.string.edit_top_level) else str(R.string.edit_no_place)
                        path != null -> path.joinToString(" › ") { it.name }
                        else -> str(R.string.edit_selected_place)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(str(R.string.edit_change), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun QuantityRow(value: String, error: String?, onValueChange: (String) -> Unit, onDelta: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton(onClick = { onDelta(-1) }) { Icon(Icons.Outlined.Remove, str(R.string.edit_less)) }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(str(R.string.detail_quantity)) },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { e -> { Text(e) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
        )
        FilledTonalIconButton(onClick = { onDelta(1) }) { Icon(Icons.Outlined.Add, str(R.string.edit_more)) }
    }
}

@Composable
private fun CollapsibleSection(title: String, initiallyOpen: Boolean, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(title.substringBefore(" (")) { mutableStateOf(initiallyOpen) }
    val rotation by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.ExpandMore, if (open) str(R.string.locations_collapse) else str(R.string.locations_expand), modifier = Modifier.rotate(rotation))
        }
        AnimatedVisibility(open) {
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { onChange(!checked) }.padding(vertical = 4.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Pole daty: kliknięcie otwiera kalendarz, X czyści. Wartość "RRRR-MM-DD" albo "". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateField(label: String, value: String, onChange: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val display = runCatching { LocalDate.parse(value) }.getOrNull()?.let {
        "%02d.%02d.%d".format(it.dayOfMonth, it.monthValue, it.year)
    } ?: ""
    Box {
        OutlinedTextField(
            value = display,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            placeholder = { Text(str(R.string.edit_not_set)) },
            trailingIcon = {
                if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Outlined.Close, str(R.string.edit_clear_date)) }
                else Icon(Icons.Outlined.CalendarMonth, null)
            },
            modifier = Modifier.fillMaxWidth(),
        )
        // Przezroczysta warstwa łapiąca kliknięcie (pole jest tylko do odczytu).
        Box(Modifier.matchParentSize().padding(end = 48.dp).clickable { open = true })
    }
    if (open) {
        val initial = runCatching { LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onChange(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString())
                    }
                    open = false
                }) { Text(str(R.string.common_ok)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(str(R.string.common_cancel)) } },
        ) { DatePicker(state = pickerState) }
    }
}

@Composable
private fun CustomFieldEditor(field: FieldDraft, onChange: ((FieldDraft) -> FieldDraft) -> Unit, onRemove: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = field.name,
                    onValueChange = { v -> onChange { it.copy(name = v) } },
                    label = { Text(str(R.string.edit_field_name)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, str(R.string.edit_remove_field)) }
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                FieldType.entries.forEachIndexed { i, type ->
                    SegmentedButton(
                        selected = field.type == type,
                        onClick = { onChange { it.copy(type = type) } },
                        shape = SegmentedButtonDefaults.itemShape(i, FieldType.entries.size),
                    ) { Text(type.label, maxLines = 1) }
                }
            }
            when (field.type) {
                FieldType.BOOLEAN -> SwitchRow(str(R.string.edit_value_bool, if (field.bool) str(R.string.common_yes) else str(R.string.common_no)), field.bool) { v -> onChange { it.copy(bool = v) } }
                FieldType.NUMBER -> OutlinedTextField(
                    value = field.text,
                    onValueChange = { v -> onChange { it.copy(text = v.filter { c -> c.isDigit() || c == '-' }) } },
                    label = { Text(str(R.string.edit_value_number)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                FieldType.TEXT -> OutlinedTextField(
                    value = field.text,
                    onValueChange = { v -> onChange { it.copy(text = v) } },
                    label = { Text(str(R.string.edit_value)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun NewTagDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.edit_new_tag)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(str(R.string.edit_tag_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(str(R.string.common_add)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_cancel)) } },
    )
}

/** Zdjęcia wybrane w formularzu (wyślą się po zapisaniu). */
@Composable
private fun PendingPhotos(photos: List<Uri>, picker: PhotoPickerLauncher, onRemove: (Uri) -> Unit, isNew: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (isNew) str(R.string.edit_photos) else str(R.string.edit_add_photos),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(photos, key = { it.toString() }) { uri ->
                Box(Modifier.size(88.dp).clip(MaterialTheme.shapes.medium)) {
                    AsyncImage(
                        model = uri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    FilledTonalIconButton(
                        onClick = { onRemove(uri) },
                        modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(28.dp),
                    ) { Icon(Icons.Outlined.Close, str(R.string.photo_delete), Modifier.size(16.dp)) }
                }
            }
            if (picker.hasCamera) {
                item {
                    PhotoSlot(Icons.Outlined.PhotoCamera, str(R.string.photo_camera), picker::camera)
                }
            }
            item {
                PhotoSlot(Icons.Outlined.PhotoLibrary, str(R.string.photo_gallery), picker::gallery)
            }
        }
    }
}

@Composable
private fun PhotoSlot(icon: ImageVector, label: String, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.size(88.dp)) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Dolny pasek formularza dodawania: „Zapisz i dodaj następny” + „Zapisz”. */
@Composable
private fun SaveBar(saving: Boolean, onSave: () -> Unit, onSaveAndNext: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            OutlinedButton(onClick = onSaveAndNext, enabled = !saving, modifier = Modifier.weight(1.25f)) {
                Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(str(R.string.edit_save_next), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(onClick = onSave, enabled = !saving, modifier = Modifier.weight(0.75f)) {
                if (saving) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Icon(Icons.Outlined.Check, null, Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(str(R.string.common_save))
            }
        }
    }
}

/** Potwierdzenie w serii dodawania: co zapisano i ile już w tej serii. */
@Composable
private fun SeriesCard(info: SeriesInfo) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (info.offline) Icons.Outlined.CloudUpload else Icons.Outlined.CheckCircle,
                null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    str(R.string.edit_series_added, info.lastName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    str(R.string.edit_series_count, info.count) + if (info.offline) " · " + str(R.string.offline_pending_item).lowercase() else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}
