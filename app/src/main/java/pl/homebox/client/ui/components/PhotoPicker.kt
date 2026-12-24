// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.components

import pl.homebox.client.util.str
import pl.homebox.client.R
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

/** Uruchamia aparat lub galerię; wynik trafia do onPicked. */
class PhotoPickerLauncher internal constructor(
    val hasCamera: Boolean,
    private val launchCamera: () -> Unit,
    private val launchGallery: () -> Unit,
) {
    fun camera() = launchCamera()
    fun gallery() = launchGallery()
}

/**
 * Wybór zdjęć:
 *  - aparat: systemowa aplikacja aparatu zapisuje zdjęcie do pliku w pamięci podręcznej
 *    (przez FileProvider); wymaga zgody na aparat, bo aplikacja deklaruje to uprawnienie,
 *  - galeria: systemowy „Photo Picker” – bez żadnych uprawnień, do 10 zdjęć naraz.
 */
@Composable
fun rememberPhotoPicker(
    single: Boolean = false,
    onCapture: ((Uri, File) -> Unit)? = null,
    onPicked: (List<Uri>) -> Unit,
): PhotoPickerLauncher {
    val context = LocalContext.current
    val currentCapture by rememberUpdatedState(onCapture)
    val currentOnPicked by rememberUpdatedState(onPicked)
    // Ścieżka pliku dla aparatu – zapamiętana także, gdyby system zamknął aplikację w tle.
    var pendingCapture by rememberSaveable { mutableStateOf<String?>(null) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val path = pendingCapture
        pendingCapture = null
        if (success && path != null) {
            val capture = File(path)
            val uri = fileUri(context, capture)
            currentCapture?.invoke(uri, capture) ?: currentOnPicked(listOf(uri))
        } else if (path != null) {
            File(path).delete()
        }
    }

    fun startCamera() {
        val file = File(File(context.cacheDir, "photos").apply { mkdirs() }, "aparat_${System.currentTimeMillis()}.jpg")
        pendingCapture = file.absolutePath
        runCatching { takePicture.launch(fileUri(context, file)) }.onFailure {
            pendingCapture = null
            file.delete()
            Toast.makeText(context, str(R.string.photo_no_camera_app), Toast.LENGTH_LONG).show()
        }
    }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            startCamera()
        } else {
            Toast.makeText(
                context,
                str(R.string.photo_camera_denied),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    val pickOne = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) currentOnPicked(listOf(uri))
    }
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
        if (uris.isNotEmpty()) currentOnPicked(uris)
    }

    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    return remember(hasCamera, single) {
        PhotoPickerLauncher(
            hasCamera = hasCamera,
            launchCamera = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    startCamera()
                } else {
                    cameraPermission.launch(Manifest.permission.CAMERA)
                }
            },
            launchGallery = {
                val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                if (single) pickOne.launch(request) else pickMedia.launch(request)
            },
        )
    }
}

private const val MAX_PICK = 10

fun fileUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, context.packageName + ".files", file)
