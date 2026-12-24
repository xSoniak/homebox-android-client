// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.detail

import pl.homebox.client.ui.navigation.FloatingHeader
import pl.homebox.client.ui.navigation.glass
import dev.chrisbanes.haze.rememberHazeState
import pl.homebox.client.ui.navigation.HeaderRefreshBox
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.HazeState
import androidx.compose.ui.unit.Dp
import androidx.core.net.toUri
import pl.homebox.client.ui.components.rememberDownloadsAccess
import pl.homebox.client.ui.components.openSavedFile
import androidx.compose.material.icons.outlined.Download
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import pl.homebox.client.ui.components.LabeledFab
import pl.homebox.client.util.plural
import pl.homebox.client.util.str
import pl.homebox.client.R
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material3.OutlinedTextField
import pl.homebox.client.domain.model.AttachmentType
import pl.homebox.client.data.offline.LocalIds
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Unarchive
import pl.homebox.client.ui.components.SelectionTopBar
import pl.homebox.client.ui.bulk.BulkAction
import pl.homebox.client.ui.bulk.BulkEditDialog
import pl.homebox.client.ui.maintenance.MaintenanceSection
import pl.homebox.client.util.formatMoney
import pl.homebox.client.ui.labels.LabelSheet
import pl.homebox.client.ui.move.LocalMoveMode
import pl.homebox.client.ui.move.MoveHereBar
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import pl.homebox.client.ui.lab.labPrefs
import pl.homebox.client.domain.model.Attachment
import pl.homebox.client.ui.components.PhotoPickerLauncher
import pl.homebox.client.ui.components.fileUri
import pl.homebox.client.ui.components.rememberPhotoPicker
import java.io.File
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.homebox.client.data.repository.EntityWithPath
import pl.homebox.client.domain.model.CustomFieldValue
import pl.homebox.client.domain.model.EntityDetail
import pl.homebox.client.domain.model.PathItem
import pl.homebox.client.ui.components.ErrorState
import pl.homebox.client.ui.components.LoadingState
import pl.homebox.client.ui.components.TagPill
import pl.homebox.client.ui.components.formatQuantity
import pl.homebox.client.ui.items.ItemCard
import pl.homebox.client.ui.navigation.LocalFloatingBarPadding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntityDetailScreen(
    onBack: () -> Unit,
    onOpenEntity: (String) -> Unit,
    onShowItemsIn: (id: String, name: String) -> Unit,
    onEdit: (id: String) -> Unit,
    onAddInside: (parentId: String, location: Boolean) -> Unit,
    onStartMove: (List<String>) -> Unit = {},
    onOpenMaintenance: (id: String, name: String) -> Unit = { _, _ -> },
    viewModel: EntityDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val moveMode = LocalMoveMode.current
    var labelIds by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var bulk by remember { mutableStateOf<Pair<List<String>, BulkAction>?>(null) }
    val selecting = state.selecting || state.selected.isNotEmpty()
    BackHandler(enabled = selecting) { viewModel.clearSelection() }
    val headerHaze = rememberHazeState()
    var viewerPage by rememberSaveable { mutableStateOf<Int?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val picker = rememberPhotoPicker(onPicked = viewModel::uploadPhotos)
    // Dokumenty: systemowe okno wyboru pliku PDF, potem okno z nazwą i rodzajem.
    var pickedDocument by rememberSaveable { mutableStateOf<String?>(null) }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pickedDocument = uri?.toString()
    }
    var deleteDocument by remember { mutableStateOf<Attachment?>(null) }
    val scope = rememberCoroutineScope()
    val withDownloadsAccess = rememberDownloadsAccess()

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                DetailEvent.Deleted -> onBack()
                is DetailEvent.OpenFile -> openFile(context, event.file, event.mimeType)
                is DetailEvent.Saved -> scope.launch {
                    val result = snackbar.showSnackbar(
                        str(R.string.downloads_saved, event.file.name),
                        actionLabel = str(R.string.common_open),
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) openSavedFile(context, event.file)
                }
            }
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.messageShown()
        }
    }
    val entity = state.data?.entity

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        topBar = {
            if (selecting) {
                SelectionTopBar(
                    haze = headerHaze,
                    count = state.selected.size,
                    onClose = viewModel::clearSelection,
                    onSelectAll = viewModel::selectAllChildren,
                    onMove = {
                        val ids = state.selected.toList()
                        viewModel.clearSelection()
                        onStartMove(ids)
                    },
                    onLabels = { labelIds = state.selected.toList() },
                    onBulk = { bulk = state.selected.toList() to it },
                )
            } else Column {
            FloatingHeader(
                title = entity?.name.orEmpty(),
                haze = headerHaze,
                leading = {
                    IconButton(modifier = Modifier.size(48.dp).glass(headerHaze), onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, str(R.string.common_back)) }
                },
                trailing = {
                    if (entity != null) {
                        IconButton(modifier = Modifier.size(48.dp).glass(headerHaze), onClick = { onEdit(entity.id) }) { Icon(Icons.Outlined.Edit, str(R.string.common_edit)) }
                        Box {
                            IconButton(modifier = Modifier.size(48.dp).glass(headerHaze), onClick = { menuOpen = true }) { Icon(Icons.Outlined.MoreVert, str(R.string.common_more)) }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(str(R.string.detail_add_inside)) },
                                    leadingIcon = { Icon(Icons.Outlined.AddBox, null) },
                                    onClick = {
                                        menuOpen = false
                                        onAddInside(entity.id, false)
                                    },
                                )
                                if (entity.isLocation) {
                                    DropdownMenuItem(
                                        text = { Text(str(R.string.detail_add_sublocation)) },
                                        leadingIcon = { Icon(Icons.Outlined.AddLocationAlt, null) },
                                        onClick = {
                                            menuOpen = false
                                            onAddInside(entity.id, true)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(str(R.string.move_action)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null) },
                                    onClick = {
                                        menuOpen = false
                                        onStartMove(listOf(entity.id))
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(str(R.string.labels_action_one)) },
                                    leadingIcon = { Icon(Icons.Outlined.QrCode2, null) },
                                    onClick = {
                                        menuOpen = false
                                        labelIds = listOf(entity.id)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(str(if (entity.archived) R.string.restore_action else R.string.archive_action)) },
                                    leadingIcon = { Icon(if (entity.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, null) },
                                    enabled = !state.isArchiving,
                                    onClick = {
                                        menuOpen = false
                                        viewModel.setArchived(!entity.archived)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(str(R.string.common_delete), color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuOpen = false
                                        viewModel.countContents()
                                        confirmDelete = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
            // Tryb przenoszenia: przycisk u góry (nie da się go kliknąć przypadkiem przy przewijaniu).
            // Także pusty przedmiot może przyjąć pierwszą rzecz, zanim zostanie rozpoznany jako pojemnik.
            val data = state.data
            if (moveMode != null && moveMode.isActive && data != null) {
                val ids = moveMode.ids
                val blocked = when {
                    data.entity.id in ids -> str(R.string.move_blocked_self)
                    data.path.any { it.id in ids && it.id != data.entity.id } -> str(R.string.move_blocked_inside)
                    else -> null
                }
                MoveHereBar(
                    targetName = data.entity.name,
                    blockedReason = blocked,
                    moving = state.isMoving,
                    onMove = { viewModel.moveHere(ids, onDone = moveMode::finish) },
                )
            }
            }
        },
        snackbarHost = {
            SnackbarHost(snackbar, modifier = Modifier.padding(bottom = LocalFloatingBarPadding.current))
        },
        floatingActionButton = {
            // Pudełko / lokalizacja: szybkie dodanie czegoś do środka (typ można zmienić w formularzu).
            val data = state.data
            if (data != null && (data.isContainer || LocalContext.current.labPrefs().getBoolean("enabled", false)) && !selecting) {
                LabeledFab(
                    onClick = { onAddInside(data.entity.id, false) },
                    icon = Icons.Outlined.Add,
                    text = str(R.string.detail_add_here),
                    modifier = Modifier.padding(bottom = LocalFloatingBarPadding.current),
                )
            }
        },
    ) { padding ->
        HeaderRefreshBox(
            padding = padding,
            hasContent = state.data != null,
            refreshing = state.isRefreshing,
            onRefresh = { viewModel.load(pullToRefresh = true) },
        ) { top ->
            val data = state.data
            when {
                data != null -> DetailContent(
                    top = top,
                    haze = headerHaze,
                    data = data,
                    onOpenEntity = onOpenEntity,
                    onShowItemsIn = onShowItemsIn,
                    onPhotoClick = { viewerPage = it },
                    onQuantityDelta = viewModel::changeQuantity,
                    picker = picker,
                    upload = state.upload,
                    onOpenDocument = viewModel::openAttachment,
                    onSaveDocument = { doc -> withDownloadsAccess { viewModel.saveAttachment(doc) } },
                    openingId = state.openingAttachment,
                    onAddDocument = { documentPicker.launch(arrayOf("application/pdf")) },
                    onDeleteDocument = { deleteDocument = it },
                    uploadingDocument = state.uploadingDocument,
                    onOpenMaintenance = { onOpenMaintenance(data.entity.id, data.entity.name) },
                    maintenance = state.maintenance,
                    currency = state.currency,
                    selection = ChildSelection(
                        active = selecting,
                        onStart = viewModel::startSelection,
                        selected = state.selected,
                        onToggle = viewModel::toggleSelected,
                        onRestore = { viewModel.setArchived(false) },
                        restoring = state.isArchiving,
                    ),
                )
                state.isLoading -> LoadingState()
                state.error != null -> ErrorState(state.error!!, onRetry = { viewModel.load() })
            }
        }
    }

    labelIds?.let { ids ->
        LabelSheet(ids = ids, onDismiss = { labelIds = null })
    }

    bulk?.let { (ids, action) ->
        BulkEditDialog(
            ids = ids,
            action = action,
            onDismiss = { bulk = null },
            onDone = {
                bulk = null
                viewModel.clearSelection()
                viewModel.showMessage(it)
            },
        )
    }

    pickedDocument?.let { uriText ->
        val uri = remember(uriText) { uriText.toUri() }
        AddDocumentDialog(
            fileName = remember(uriText) { viewModel.fileName(uri) },
            onConfirm = { type, title ->
                pickedDocument = null
                viewModel.uploadDocument(uri, type, title)
            },
            onDismiss = { pickedDocument = null },
        )
    }

    deleteDocument?.let { doc ->
        AlertDialog(
            onDismissRequest = { deleteDocument = null },
            icon = { Icon(Icons.Outlined.Delete, null) },
            title = { Text(str(R.string.attachment_delete_title, doc.title)) },
            text = { Text(str(R.string.attachment_delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    deleteDocument = null
                    viewModel.deleteAttachment(doc)
                }) { Text(str(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteDocument = null }) { Text(str(R.string.common_cancel)) } },
        )
    }

    if (confirmDelete && entity != null) {
        DeleteDialog(
            name = entity.name,
            contentsCount = state.contentsCount,
            parentName = entity.parent?.name,
            deleting = state.isDeleting,
            onConfirm = { mode ->
                confirmDelete = false
                viewModel.delete(mode)
            },
            onDismiss = { confirmDelete = false },
        )
    }

    val photos = state.data?.entity?.photos.orEmpty()
    viewerPage?.let { page ->
        if (photos.isNotEmpty()) {
            FullscreenPhotoViewer(
                entityId = viewModel.entityId,
                photos = photos,
                initialPage = page.coerceIn(0, photos.lastIndex),
                onDismiss = { viewerPage = null },
                onSetPrimary = viewModel::setPrimary,
                onDelete = viewModel::deleteAttachment,
            )
        }
    }
}

@Composable
private fun DetailContent(
    top: Dp,
    haze: HazeState,
    data: EntityWithPath,
    onOpenEntity: (String) -> Unit,
    onShowItemsIn: (String, String) -> Unit,
    onPhotoClick: (Int) -> Unit,
    onQuantityDelta: (Int) -> Unit,
    picker: PhotoPickerLauncher,
    upload: Pair<Int, Int>?,
    onOpenDocument: (Attachment) -> Unit,
    onSaveDocument: (Attachment) -> Unit,
    openingId: String?,
    onAddDocument: () -> Unit,
    onDeleteDocument: (Attachment) -> Unit,
    uploadingDocument: Boolean,
    onOpenMaintenance: () -> Unit,
    maintenance: MaintenancePreview?,
    currency: String?,
    selection: ChildSelection,
) {
    val entity = data.entity
    // Dokumenty można dodać tylko do obiektu, który jest już na serwerze.
    val docs = DocumentActions(
        onOpenDocument,
        onSaveDocument,
        openingId,
        onAdd = onAddDocument.takeIf { !LocalIds.isLocal(entity.id) },
        onDelete = onDeleteDocument,
        uploading = uploadingDocument,
    )
    BoxWithConstraints(Modifier.fillMaxSize().hazeSource(haze)) {
        val wide = maxWidth >= 700.dp
        if (wide) {
            // Poziomo / tablet: zdjęcia po lewej, dane po prawej.
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(top = top + 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    upload?.let { (done, total) -> UploadProgressCard(done, total) }
                    if (entity.photos.isNotEmpty()) {
                        PhotoPager(entity.id, entity.photos, onPhotoClick, Modifier.fillMaxWidth().weight(1f), picker = picker)
                    } else {
                        AddPhotosCard(picker)
                    }
                }
                Column(
                    Modifier.weight(1.2f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = top + 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    InfoSections(data, onOpenEntity, onShowItemsIn, onQuantityDelta, docs, maintenance, onOpenMaintenance, currency, selection)
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = top + 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (entity.photos.isNotEmpty()) {
                    PhotoPager(entity.id, entity.photos, onPhotoClick, Modifier.fillMaxWidth().aspectRatio(4f / 3f), picker = picker)
                } else {
                    AddPhotosCard(picker)
                }
                upload?.let { (done, total) -> UploadProgressCard(done, total) }
                InfoSections(data, onOpenEntity, onShowItemsIn, onQuantityDelta, docs, maintenance, onOpenMaintenance, currency, selection)
            }
        }
    }
}

@Composable
private fun ColumnScope.InfoSections(
    data: EntityWithPath,
    onOpenEntity: (String) -> Unit,
    onShowItemsIn: (String, String) -> Unit,
    onQuantityDelta: (Int) -> Unit,
    docs: DocumentActions,
    maintenance: MaintenancePreview?,
    onOpenMaintenance: () -> Unit,
    currency: String?,
    selection: ChildSelection,
) {
    val entity = data.entity

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(entity.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Breadcrumbs(path = data.path.filter { it.id != entity.id }, onOpenEntity = onOpenEntity)
    }

    if (entity.archived) {
        ArchivedNote(restoring = selection.restoring, onRestore = selection.onRestore)
    }
    if (data.isPendingSync) {
        OfflineNote(Icons.Outlined.CloudUpload, str(R.string.detail_pending_note))
    }
    if (data.isPartial) {
        OfflineNote(
            Icons.Outlined.CloudOff,
            str(R.string.detail_partial_note),
        )
    }
    if (data.pendingPhotos.isNotEmpty()) {
        PendingPhotosCard(data.pendingPhotos)
    }

    if (entity.tags.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            entity.tags.forEach { TagPill(it) }
        }
    }

    SectionCard(str(R.string.detail_info)) {
        InfoRow(str(R.string.detail_type), entity.type?.name)
        if (!entity.isLocation) QuantityStepper(entity.quantity, onQuantityDelta)
        InfoRow(str(R.string.detail_asset_id), entity.assetId?.let { "#$it" })
        InfoRow(str(R.string.detail_manufacturer), entity.manufacturer)
        InfoRow(str(R.string.detail_model), entity.modelNumber)
        InfoRow(str(R.string.detail_serial), entity.serialNumber)
        if (entity.insured) InfoRow(str(R.string.detail_insured), str(R.string.common_yes))
        if (entity.archived) InfoRow(str(R.string.detail_archived), str(R.string.common_yes))
    }

    entity.description?.let { desc ->
        SectionCard(str(R.string.detail_description)) { Text(desc, style = MaterialTheme.typography.bodyMedium) }
    }

    if (entity.fields.isNotEmpty()) {
        SectionCard(str(R.string.detail_custom_fields)) {
            entity.fields.forEach { field ->
                val value = when (val v = field.value) {
                    is CustomFieldValue.Text -> v.value
                    is CustomFieldValue.Number -> v.value.toString()
                    is CustomFieldValue.Bool -> if (v.value) str(R.string.common_yes) else str(R.string.common_no)
                }
                InfoRow(field.name, value.ifBlank { "—" })
            }
        }
    }

    if (hasPurchaseInfo(entity)) {
        SectionCard(str(R.string.detail_purchase)) {
            InfoRow(str(R.string.detail_purchase_date), entity.purchaseDate?.take(10))
            InfoRow(str(R.string.detail_shop), entity.purchaseFrom)
            if (entity.purchasePrice > 0) InfoRow(str(R.string.detail_price), formatMoney(entity.purchasePrice, currency))
            InfoRow(str(R.string.detail_warranty_until), if (entity.lifetimeWarranty) str(R.string.detail_lifetime) else entity.warrantyExpires?.take(10))
            InfoRow(str(R.string.detail_warranty_details), entity.warrantyDetails)
        }
    }

    entity.notes?.let { notes ->
        SectionCard(str(R.string.detail_notes)) { Text(notes, style = MaterialTheme.typography.bodyMedium) }
    }

    maintenance?.let { MaintenanceSection(it, onOpenMaintenance) }

    if (entity.documents.isNotEmpty() || docs.onAdd != null) {
        SectionCard(str(R.string.detail_attachments)) {
            entity.documents.forEach { doc ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { docs.onOpen(doc) }
                        .padding(vertical = 2.dp),
                ) {
                    if (docs.openingId == doc.id) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.AutoMirrored.Outlined.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(doc.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(doc.type.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { docs.onSave(doc) }, enabled = docs.openingId == null) {
                        Icon(Icons.Outlined.Download, str(R.string.attachment_save), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { docs.onDelete(doc) }) {
                        Icon(Icons.Outlined.Delete, str(R.string.attachment_delete), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (entity.documents.isEmpty()) {
                Text(
                    str(R.string.attachment_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            docs.onAdd?.let { add ->
                TextButton(onClick = add, enabled = !docs.uploading) {
                    if (docs.uploading) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.AutoMirrored.Outlined.NoteAdd, null, Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(str(if (docs.uploading) R.string.attachment_uploading else R.string.attachment_add_pdf))
                }
            }
        }
    }

    if (entity.children.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(
                str(R.string.detail_contents, entity.children.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            // Zaznaczanie zawartości (to samo co przytrzymanie karty).
            if (!selection.active) {
                IconButton(onClick = selection.onStart) {
                    Icon(Icons.Outlined.Checklist, str(R.string.selection_start))
                }
            }
            // Lista z filtrem tej lokalizacji – obejmuje też przedmioty w pudełkach w środku.
            FilledTonalButton(onClick = { onShowItemsIn(entity.id, entity.name) }) {
                Icon(Icons.Outlined.FilterList, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(str(R.string.detail_everything_here))
            }
        }
        entity.children.forEach { child ->
            ItemCard(
                child,
                onClick = { if (!selection.active) onOpenEntity(child.id) else selection.onToggle(child.id) },
                onLongClick = { selection.onToggle(child.id) },
                selected = child.id in selection.selected,
            )
        }
    }

    // Miejsce na przycisk „Dodaj tutaj” i pływający pasek.
    Spacer(Modifier.size((if (data.isContainer || LocalContext.current.labPrefs().getBoolean("enabled", false)) 88.dp else 16.dp) + LocalFloatingBarPadding.current))
}

/** Zaznaczanie zawartości i przywracanie z archiwum – akcje przekazywane do sekcji szczegółów. */
private class ChildSelection(
    val active: Boolean,
    val onStart: () -> Unit,
    val selected: Set<String>,
    val onToggle: (String) -> Unit,
    val onRestore: () -> Unit,
    val restoring: Boolean,
)

/** Obiekt jest w archiwum – nie widać go na listach; jednym dotknięciem można go przywrócić. */
@Composable
private fun ArchivedNote(restoring: Boolean, onRestore: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Archive, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(str(R.string.detail_archived_note), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onRestore, enabled = !restoring) { Text(str(R.string.restore_short)) }
        }
    }
}

/** Krótka informacja o stanie offline (dane z telefonu / czeka na wysłanie). */
@Composable
private fun OfflineNote(icon: ImageVector, text: String) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Zdjęcia zrobione bez połączenia – czekają w telefonie na wysłanie. */
@Composable
private fun PendingPhotosCard(files: List<File>) {
    SectionCard(str(R.string.detail_pending_photos, files.size)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(files, key = { it.path }) { file ->
                AsyncImage(
                    model = file,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(84.dp).clip(MaterialTheme.shapes.medium),
                )
            }
        }
    }
}

private fun hasPurchaseInfo(e: EntityDetail) =
    e.purchaseDate != null || e.purchaseFrom != null || e.purchasePrice > 0 ||
        e.warrantyExpires != null || e.warrantyDetails != null || e.lifetimeWarranty

@Composable
private fun Breadcrumbs(path: List<PathItem>, onOpenEntity: (String) -> Unit) {
    if (path.isEmpty()) return
    FlowRow(
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Place,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp).padding(end = 2.dp),
        )
        path.forEachIndexed { index, item ->
            AssistChip(
                onClick = { onOpenEntity(item.id) },
                label = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
            if (index < path.lastIndex) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.58f))
    }
}

/** Wiersz „Ilość” z przyciskami − / + (zapis od razu na serwerze). */
@Composable
private fun QuantityStepper(quantity: Double, onDelta: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            str(R.string.detail_quantity),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f),
        )
        Row(Modifier.weight(0.58f), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { onDelta(-1) }, enabled = quantity > 0, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Remove, str(R.string.detail_qty_decrease), Modifier.size(18.dp))
            }
            Text(
                quantity.formatQuantity(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
            FilledTonalIconButton(onClick = { onDelta(1) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Add, str(R.string.detail_qty_increase), Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Potwierdzenie usunięcia. Dla pudełka/lokalizacji z zawartością daje wybór: przenieść zawartość
 * wyżej, zostawić ją bez miejsca albo usunąć razem z nią (wtedy jeszcze jedno, wyraźne ostrzeżenie).
 */
@Composable
private fun DeleteDialog(
    name: String,
    /** Wszystko w środku, na każdym poziomie (null = jeszcze liczone). */
    contentsCount: Int?,
    parentName: String?,
    deleting: Boolean,
    onConfirm: (DeleteMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(DeleteMode.MOVE_UP) }
    var confirmAll by rememberSaveable { mutableStateOf(false) }
    val total = contentsCount ?: 0
    val hasContents = total > 0

    if (confirmAll) {
        // Drugie okno: usunięcie z zawartością jest nieodwracalne i może objąć dużo rzeczy.
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            icon = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(str(R.string.detail_delete_all_title, name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(plural(R.plurals.detail_delete_all_count, total, total, name), style = MaterialTheme.typography.bodyMedium)
                    Text(str(R.string.detail_delete_all_text), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        str(R.string.detail_delete_all_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onConfirm(DeleteMode.WITH_CONTENTS) }, enabled = !deleting) {
                    Text(plural(R.plurals.detail_delete_all_button, total + 1, total + 1), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text(str(R.string.common_cancel)) } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Delete, null) },
        title = { Text(str(R.string.detail_delete_title, name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(str(R.string.detail_delete_text))
                if (hasContents) {
                    Text(
                        plural(R.plurals.detail_children_question, total),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    ModeOption(mode == DeleteMode.MOVE_UP, str(R.string.detail_move_to, parentName ?: str(R.string.detail_no_place))) {
                        mode = DeleteMode.MOVE_UP
                    }
                    ModeOption(mode == DeleteMode.LEAVE, plural(R.plurals.detail_children_leave, total)) { mode = DeleteMode.LEAVE }
                    ModeOption(mode == DeleteMode.WITH_CONTENTS, str(R.string.detail_delete_with_contents), danger = true) {
                        mode = DeleteMode.WITH_CONTENTS
                    }
                } else if (contentsCount == -1) {
                    Text(str(R.string.contents_unknown))
                } else if (contentsCount == null) {
                    // Liczenie zawartości trwa chwilę – bez tego nie wiadomo, czy pokazać wybór.
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when {
                        !hasContents -> onConfirm(DeleteMode.LEAVE)
                        mode == DeleteMode.WITH_CONTENTS -> confirmAll = true
                        else -> onConfirm(mode)
                    }
                },
                enabled = !deleting && contentsCount != null && contentsCount >= 0,
            ) {
                Text(str(R.string.common_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_cancel)) } },
    )
}

@Composable
private fun ModeOption(selected: Boolean, text: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(text, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
}


/** Otwieranie, dodawanie i usuwanie załączników (PDF, instrukcje…) z sekcji „Załączniki”. */
private class DocumentActions(
    val onOpen: (Attachment) -> Unit,
    val onSave: (Attachment) -> Unit,
    val openingId: String?,
    val onAdd: (() -> Unit)?,
    val onDelete: (Attachment) -> Unit,
    val uploading: Boolean,
)

/** Po wybraniu pliku: nazwa i rodzaj dokumentu (instrukcja, paragon, gwarancja, inny). */
@Composable
private fun AddDocumentDialog(fileName: String?, onConfirm: (AttachmentType, String) -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(fileName.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(AttachmentType.MANUAL) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Outlined.NoteAdd, null) },
        title = { Text(str(R.string.attachment_add_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    title, { title = it },
                    label = { Text(str(R.string.common_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(str(R.string.attachment_kind), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                listOf(AttachmentType.MANUAL, AttachmentType.RECEIPT, AttachmentType.WARRANTY, AttachmentType.ATTACHMENT).forEach { t ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { type = t },
                    ) {
                        RadioButton(selected = type == t, onClick = { type = t })
                        Text(t.label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(type, title) }) { Text(str(R.string.attachment_send)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_cancel)) } },
    )
}

/** Otwiera pobrany plik w aplikacji, która go obsługuje (np. przeglądarka PDF). */
private fun openFile(context: Context, file: File, mimeType: String?) {
    val uri = fileUri(context, file)
    val type = mimeType ?: context.contentResolver.getType(uri) ?: "*/*"
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, type)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, str(R.string.detail_open_with)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, str(R.string.detail_no_app), Toast.LENGTH_LONG).show()
    }
}
