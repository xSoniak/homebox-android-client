package pl.homebox.client.ui.scanner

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
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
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
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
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
            ViewfinderOverlay()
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

/** Podgląd z aparatu + analiza obrazu przez ML Kit. Aparat działa tylko, gdy ekran jest widoczny. */
@Composable
private fun CameraPreview(onFrame: (List<String>) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnFrame by rememberUpdatedState(onFrame)
    var torchOn by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }

    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        }
    }
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(
                    Barcode.FORMAT_QR_CODE,
                    Barcode.FORMAT_DATA_MATRIX,
                    Barcode.FORMAT_CODE_128,
                    Barcode.FORMAT_EAN_13,
                    Barcode.FORMAT_EAN_8,
                    Barcode.FORMAT_UPC_A,
                )
                .build()
        )
    }

    DisposableEffect(lifecycleOwner) {
        val executor = ContextCompat.getMainExecutor(context)
        controller.setImageAnalysisAnalyzer(
            executor,
            MlKitAnalyzer(listOf(scanner), ImageAnalysis.COORDINATE_SYSTEM_ORIGINAL, executor) { result ->
                // Najpierw kody QR (etykiety HomeBox), potem pozostałe; pusta lista też się liczy.
                val codes = result.getValue(scanner).orEmpty()
                    .filter { !it.rawValue.isNullOrBlank() }
                    .sortedByDescending { it.format == Barcode.FORMAT_QR_CODE }
                    .mapNotNull { it.rawValue }
                currentOnFrame(codes)
            },
        )
        controller.bindToLifecycle(lifecycleOwner)
        controller.initializationFuture.addListener({
            hasFlash = controller.cameraInfo?.hasFlashUnit() == true
        }, executor)
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
        }
    }
    DisposableEffect(Unit) { onDispose { scanner.close() } }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    this.controller = controller
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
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
    }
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
        val side = minOf(size.width, size.height) * 0.62f
        val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f - size.height * 0.05f)
        val radius = CornerRadius(28.dp.toPx())
        drawRect(Color.Black.copy(alpha = 0.5f))
        drawRoundRect(Color.Transparent, topLeft, Size(side, side), radius, blendMode = BlendMode.Clear)
        drawRoundRect(accent, topLeft, Size(side, side), radius, style = Stroke(width = 4.dp.toPx()))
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
