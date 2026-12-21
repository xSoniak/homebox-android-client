// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.scanner

import androidx.camera.view.TapToFocusInfo
import pl.homebox.client.util.str
import pl.homebox.client.R
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ZoomState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Observer
import kotlinx.coroutines.delay
import kotlin.math.abs
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.NoPhotography
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.homebox.client.ui.navigation.LocalFloatingBarPadding

/**
 * Skaner etykiet HomeBox. Rozpoznaje kody QR z etykiet (/item/…, /location/…, /a/000-123),
 * a także zwykłe kody kreskowe – te można wyszukać wśród przedmiotów.
 */
@Composable
fun ScannerScreen(
    onOpenEntity: (String) -> Unit,
    onSearch: (String) -> Unit,
    viewModel: ScannerViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var showManual by rememberSaveable { mutableStateOf(false) }

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        askedOnce = true
    }
    LaunchedEffect(Unit) {
        if (!hasPermission && !askedOnce) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is ScanEvent.Open) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onOpenEntity(event.entityId)
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResumed() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            CameraPreview(onFrame = viewModel::onFrame)
        } else {
            NoPermission(
                permanentlyDenied = askedOnce && !shouldShowRationale(context),
                onRequest = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            )
        }

        // Górny pasek: tytuł, latarka (w CameraPreview), ręczne wpisanie.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                str(R.string.scanner_title),
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { showManual = true },
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.35f), contentColor = Color.White),
            ) { Icon(Icons.Outlined.Keyboard, str(R.string.scanner_manual)) }
        }

        StatusCard(
            state = state,
            onRetry = viewModel::reset,
            onSearch = { raw ->
                viewModel.reset()
                onSearch(raw)
            },
            onJoin = viewModel::joinInvite,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = LocalFloatingBarPadding.current + 8.dp, start = 16.dp, end = 16.dp)
                .widthIn(max = 520.dp),
        )
    }

    if (showManual) {
        ManualEntryDialog(
            onConfirm = { text ->
                showManual = false
                viewModel.onManualInput(text)
            },
            onDismiss = { showManual = false },
        )
    }
}

/** Podgląd z aparatu + rozpoznawanie kodów ([BarcodeEngine]). Aparat działa tylko, gdy ekran jest widoczny. */
@Composable
private fun CameraPreview(onFrame: (List<String>) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnFrame by rememberUpdatedState(onFrame)
    var torchOn by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }
    // Przybliżenie: przyciski 1×/2×/3× (do maksimum aparatu) i szczypanie dwoma palcami.
    var zoom by remember { mutableFloatStateOf(1f) }
    var maxZoom by remember { mutableFloatStateOf(1f) }
    // Stuknięcie w podgląd wyostrza w tym miejscu (PreviewView); pokazujemy tam kółko ostrości.
    var lastTap by remember { mutableStateOf<Offset?>(null) }
    var focus by remember { mutableStateOf<FocusMark?>(null) }

    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        }
    }
    // Silnik wybrany przy budowaniu: zxing-cpp (otwarty) albo ML Kit – patrz BarcodeEngine.
    val engine = remember { createBarcodeEngine(context) }

    DisposableEffect(lifecycleOwner) {
        val executor = ContextCompat.getMainExecutor(context)
        engine.attach(controller, executor) { codes -> currentOnFrame(codes) }
        controller.isTapToFocusEnabled = true
        controller.isPinchToZoomEnabled = true
        controller.bindToLifecycle(lifecycleOwner)
        controller.initializationFuture.addListener({
            hasFlash = controller.cameraInfo?.hasFlashUnit() == true
        }, executor)
        val zoomObserver = Observer<ZoomState> { z ->
            zoom = z.zoomRatio
            maxZoom = z.maxZoomRatio
        }
        val focusObserver = Observer<TapToFocusInfo> { info ->
            val at = lastTap ?: return@Observer
            focus = when (info.focusState) {
                CameraController.TAP_TO_FOCUS_STARTED -> FocusMark(at, FocusMark.State.Focusing)
                CameraController.TAP_TO_FOCUS_FOCUSED -> FocusMark(at, FocusMark.State.Focused)
                CameraController.TAP_TO_FOCUS_NOT_FOCUSED, CameraController.TAP_TO_FOCUS_FAILED -> FocusMark(at, FocusMark.State.Failed)
                else -> focus
            }
        }
        controller.zoomState.observe(lifecycleOwner, zoomObserver)
        controller.tapToFocusInfoState.observe(lifecycleOwner, focusObserver)
        onDispose {
            controller.zoomState.removeObserver(zoomObserver)
            controller.tapToFocusInfoState.removeObserver(focusObserver)
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
        }
    }
    DisposableEffect(Unit) { onDispose { engine.close() } }
    // Kółko ostrości znika chwilę po wyostrzeniu.
    LaunchedEffect(focus) {
        if (focus != null && focus?.state != FocusMark.State.Focusing) {
            delay(900)
            focus = null
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // Zapamiętujemy miejsce stuknięcia, nie przejmując dotyku – obsługuje go PreviewView.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    lastTap = down.position
                }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    this.controller = controller
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        // Celownik pod przyciskami (latarka, przybliżenie), żeby ich nie przyciemniał.
        ViewfinderOverlay()
        if (hasFlash) {
            IconButton(
                onClick = {
                    torchOn = !torchOn
                    controller.enableTorch(torchOn)
                },
                // Ta sama ikona latarki: szara = wyłączona, biała (na jaśniejszym tle) = włączona.
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = if (torchOn) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.35f),
                    contentColor = if (torchOn) Color.White else Color.White.copy(alpha = 0.45f),
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 12.dp, end = 68.dp),
            ) {
                Icon(
                    if (torchOn) Icons.Filled.FlashlightOn else Icons.Outlined.FlashlightOn,
                    if (torchOn) str(R.string.scanner_torch_off) else str(R.string.scanner_torch_on),
                )
            }
        }
        focus?.let { mark ->
            val color = when (mark.state) {
                FocusMark.State.Focusing -> Color.White
                FocusMark.State.Focused -> FOCUSED_COLOR
                FocusMark.State.Failed -> Color.White.copy(alpha = 0.5f)
            }
            Canvas(Modifier.fillMaxSize()) {
                val r = 36.dp.toPx()
                // Ciemny obrys – kółko widać także na jasnym tle (biała etykieta).
                drawCircle(Color.Black.copy(alpha = 0.45f), radius = r, center = mark.at, style = Stroke(width = 5.dp.toPx()))
                drawCircle(color, radius = r, center = mark.at, style = Stroke(width = 2.5.dp.toPx()))
            }
        }
        // Przyciski przybliżenia tuż pod okienkiem celownika.
        val levels = ZOOM_LEVELS.filter { it <= maxZoom + 0.01f }
        if (levels.size > 1) {
            val density = LocalDensity.current
            val windowBottom = with(density) {
                viewfinderRect(Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())).bottom.toDp()
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = windowBottom + 16.dp)
                    .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(50))
                    .padding(4.dp),
            ) {
                levels.forEach { level ->
                    val selected = abs(zoom - level) < 0.15f
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White.copy(alpha = 0.28f) else Color.Transparent)
                            .clickable(onClickLabel = str(R.string.scanner_zoom, formatZoom(level))) {
                                controller.setZoomRatio(level)
                            },
                    ) {
                        Text(
                            formatZoom(level) + "×",
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

/** Kółko ostrości w miejscu stuknięcia. */
private data class FocusMark(val at: Offset, val state: State) {
    enum class State { Focusing, Focused, Failed }
}

private val ZOOM_LEVELS = listOf(1f, 2f, 3f)

/** Kolor kółka po udanym wyostrzeniu (limonkowy jak w ikonie aplikacji). */
private val FOCUSED_COLOR = Color(0xFFA6E36B)

private fun formatZoom(level: Float): String =
    if (level % 1f == 0f) level.toInt().toString() else "%.1f".format(level)

/** Położenie okienka celownika (wspólne dla przyciemnienia i przycisków przybliżenia). */
private fun viewfinderRect(size: Size): Rect {
    val side = minOf(size.width, size.height) * 0.62f
    val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f - size.height * 0.05f)
    return Rect(topLeft, Size(side, side))
}

/** Przyciemnienie z „okienkiem” celownika na środku. */
@Composable
private fun ViewfinderOverlay() {
    val accent = MaterialTheme.colorScheme.primaryContainer
    Canvas(
        Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        val window = viewfinderRect(size)
        val radius = CornerRadius(28.dp.toPx())
        drawRect(Color.Black.copy(alpha = 0.5f))
        drawRoundRect(Color.Transparent, window.topLeft, window.size, radius, blendMode = BlendMode.Clear)
        drawRoundRect(accent, window.topLeft, window.size, radius, style = Stroke(width = 4.dp.toPx()))
    }
}

@Composable
private fun StatusCard(
    state: ScanState,
    onRetry: () -> Unit,
    onSearch: (String) -> Unit,
    onJoin: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (state) {
                ScanState.Scanning -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.QrCodeScanner, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(str(R.string.scanner_hint), style = MaterialTheme.typography.bodyMedium)
                }
                is ScanState.Resolving -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(str(R.string.scanner_searching, state.label), style = MaterialTheme.typography.bodyMedium)
                }
                is ScanState.NotFound -> {
                    Text(str(R.string.scanner_not_found), style = MaterialTheme.typography.titleSmall)
                    Text(
                        str(R.string.scanner_not_found_text, state.label),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = onRetry) { Text(str(R.string.scanner_continue)) }
                }
                is ScanState.Foreign -> {
                    Text(str(R.string.scanner_foreign), style = MaterialTheme.typography.titleSmall)
                    Text(
                        state.raw,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { onSearch(state.raw) }) {
                            Icon(Icons.Outlined.Search, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str(R.string.scanner_search_items))
                        }
                        TextButton(onClick = onRetry) { Text(str(R.string.scanner_continue)) }
                    }
                }
                is ScanState.Invite -> {
                    Text(str(R.string.scanner_invite_title), style = MaterialTheme.typography.titleSmall)
                    Text(str(R.string.scanner_invite_text), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { onJoin(state.token) }) { Text(str(R.string.join_submit)) }
                        TextButton(onClick = onRetry) { Text(str(R.string.common_cancel)) }
                    }
                }
                is ScanState.Joined -> {
                    Text(
                        str(if (state.switched) R.string.join_done_switched else R.string.join_done, state.name),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = onRetry) { Text(str(R.string.scanner_continue)) }
                }
                is ScanState.Error -> {
                    Text(str(R.string.common_error), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                    Text(state.message, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onRetry) { Text(str(R.string.common_retry)) }
                }
            }
        }
    }
}

@Composable
private fun NoPermission(permanentlyDenied: Boolean, onRequest: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.NoPhotography, null, tint = Color.White, modifier = Modifier.size(56.dp))
        Spacer(Modifier.size(16.dp))
        Text(
            str(R.string.scanner_permission_title),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(8.dp))
        Text(
            str(R.string.scanner_permission_text),
            color = Color.White.copy(alpha = 0.8f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(20.dp))
        if (permanentlyDenied) {
            Button(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
            }) { Text(str(R.string.scanner_open_settings)) }
        } else {
            Button(onClick = onRequest) { Text(str(R.string.scanner_allow_camera)) }
        }
    }
}

@Composable
private fun ManualEntryDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.scanner_manual_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(str(R.string.scanner_manual_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (text.isNotBlank()) onConfirm(text) }),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text(str(R.string.common_open)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_cancel)) } },
    )
}

private fun shouldShowRationale(context: android.content.Context): Boolean =
    (context as? Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) ?: false
