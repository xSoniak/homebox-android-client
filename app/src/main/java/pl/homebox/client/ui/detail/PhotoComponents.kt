// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.detail

import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.TextButton
import pl.homebox.client.ui.components.PhotoPickerLauncher
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.SubcomposeAsyncImage
import pl.homebox.client.data.remote.ServerUrls
import pl.homebox.client.domain.model.Attachment

/** Przewijana galeria zdjęć na ekranie szczegółów. */
@Composable
fun PhotoPager(
    entityId: String,
    photos: List<Attachment>,
    onPhotoClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    picker: PhotoPickerLauncher? = null,
) {
    val pagerState = rememberPagerState { photos.size }
    Box(modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            RemoteImage(
                url = ServerUrls.attachmentUrl(entityId, photos[page].id),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clickable { onPhotoClick(page) },
            )
        }
        if (photos.size > 1) {
            PageDots(pagerState, Modifier.align(Alignment.BottomCenter).padding(10.dp))
        }
        if (picker != null) {
            AddPhotoButton(picker, Modifier.align(Alignment.BottomEnd).padding(10.dp))
        }
    }
}

/** Okrągły przycisk „+ zdjęcie” z menu: aparat / galeria. */
@Composable
fun AddPhotoButton(picker: PhotoPickerLauncher, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        FilledTonalIconButton(onClick = { menu = true }) { Icon(Icons.Outlined.AddAPhoto, str(R.string.photo_add)) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (picker.hasCamera) {
                DropdownMenuItem(
                    text = { Text(str(R.string.photo_take)) },
                    leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null) },
                    onClick = {
                        menu = false
                        picker.camera()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(str(R.string.photo_pick)) },
                leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) },
                onClick = {
                    menu = false
                    picker.gallery()
                },
            )
        }
    }
}

/** Karta zamiast galerii, gdy przedmiot nie ma jeszcze zdjęć. */
@Composable
fun AddPhotosCard(picker: PhotoPickerLauncher, modifier: Modifier = Modifier) {
    OutlinedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().padding(20.dp),
        ) {
            Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.outline)
            Text(str(R.string.photo_none), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (picker.hasCamera) {
                    FilledTonalButton(onClick = picker::camera) {
                        Icon(Icons.Outlined.PhotoCamera, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str(R.string.photo_camera))
                    }
                }
                FilledTonalButton(onClick = picker::gallery) {
                    Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.photo_gallery))
                }
            }
        }
    }
}

/** Pasek postępu wysyłania zdjęć. */
@Composable
fun UploadProgressCard(done: Int, total: Int, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                str(R.string.photo_uploading, (done + 1).coerceAtMost(total), total),
                style = MaterialTheme.typography.bodyMedium,
            )
            LinearProgressIndicator(
                progress = { (done.toFloat() / total).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PageDots(state: PagerState, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.35f))
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        repeat(state.pageCount) { i ->
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (i == state.currentPage) Color.White else Color.White.copy(alpha = 0.45f))
            )
        }
    }
}

@Composable
fun RemoteImage(url: String, contentScale: ContentScale, modifier: Modifier = Modifier) {
    SubcomposeAsyncImage(
        model = url,
        contentDescription = null,
        contentScale = contentScale,
        modifier = modifier,
        loading = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp))
            }
        },
        error = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.BrokenImage, null, tint = MaterialTheme.colorScheme.outline)
            }
        },
    )
}

/** Podgląd zdjęć na pełnym ekranie: przesuwanie między zdjęciami, powiększanie dwoma palcami. */
@Composable
fun FullscreenPhotoViewer(
    entityId: String,
    photos: List<Attachment>,
    initialPage: Int,
    onDismiss: () -> Unit,
    onSetPrimary: ((Attachment) -> Unit)? = null,
    onDelete: ((Attachment) -> Unit)? = null,
) {
    var confirmDelete by remember { mutableStateOf<Attachment?>(null) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val pagerState = rememberPagerState(initialPage = initialPage) { photos.size }
        var zoomed by remember { mutableStateOf(false) }
        // Po zmianie zdjęcia głównego lista się przestawia (główne idzie na początek) –
        // trzymaj się oglądanego zdjęcia po ID, żeby obraz nie „przeskakiwał” pod palcem.
        var currentId by remember { mutableStateOf(photos.getOrNull(initialPage)?.id) }
        val latestPhotos by rememberUpdatedState(photos)
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage }.collect { currentId = latestPhotos.getOrNull(it)?.id }
        }
        LaunchedEffect(photos) {
            val index = photos.indexOfFirst { it.id == currentId }
            if (index >= 0 && index != pagerState.currentPage) pagerState.scrollToPage(index)
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !zoomed,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                ZoomableImage(
                    url = ServerUrls.attachmentUrl(entityId, photos[page].id),
                    onZoomChange = { zoomed = it },
                )
            }
            confirmDelete?.let { photo ->
                AlertDialog(
                    onDismissRequest = { confirmDelete = null },
                    title = { Text(str(R.string.photo_delete_title)) },
                    text = { Text(str(R.string.photo_delete_text)) },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmDelete = null
                            onDelete?.invoke(photo)
                            if (photos.size <= 1) onDismiss()
                        }) { Text(str(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(str(R.string.common_cancel)) } },
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().safeDrawingPadding().padding(8.dp),
            ) {
                IconButton(
                    onClick = onDismiss,
                    colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.4f), contentColor = Color.White),
                ) { Icon(Icons.Outlined.Close, str(R.string.common_close)) }
                if (photos.size > 1) {
                    Text(
                        "${pagerState.currentPage + 1} / ${photos.size}",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                val current = photos.getOrNull(pagerState.currentPage)
                val glass = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.4f), contentColor = Color.White)
                if (current != null && onSetPrimary != null && photos.size > 1) {
                    IconButton(onClick = { if (!current.primary) onSetPrimary(current) }, colors = glass) {
                        Icon(
                            if (current.primary) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (current.primary) str(R.string.photo_is_primary) else str(R.string.photo_set_primary),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                }
                if (current != null && onDelete != null) {
                    IconButton(onClick = { confirmDelete = current }, colors = glass) {
                        Icon(Icons.Outlined.Delete, str(R.string.photo_delete))
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImage(url: String, onZoomChange: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        scale = 2.5f
                    }
                    onZoomChange(scale > 1f)
                })
            }
            .pointerInput(Unit) {
                // Własna obsługa gestów: przy jednym palcu i braku powiększenia nie przechwytujemy
                // ruchu, więc galeria może przewijać zdjęcia; dwa palce = powiększanie.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1 || scale > 1f) {
                            scale = (scale * event.calculateZoom()).coerceIn(1f, 6f)
                            offset = if (scale == 1f) Offset.Zero else offset + event.calculatePan()
                            onZoomChange(scale > 1f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        RemoteImage(
            url = url,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}
