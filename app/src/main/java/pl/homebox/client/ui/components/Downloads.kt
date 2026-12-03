// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.components

import android.Manifest
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import pl.homebox.client.R
import pl.homebox.client.data.files.SavedFile
import pl.homebox.client.util.str

/**
 * Zapis do „Pobranych”: na Androidzie 10+ od razu, na 8–9 najpierw zgoda na zapis w pamięci.
 * Zwraca funkcję, której podaje się czynność do wykonania po uzyskaniu zgody.
 */
@Composable
fun rememberDownloadsAccess(): (() -> Unit) -> Unit {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return { it() }
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pending?.invoke()
        else Toast.makeText(context, str(R.string.downloads_permission_denied), Toast.LENGTH_LONG).show()
        pending = null
    }
    return { action ->
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        if (granted) action() else {
            pending = action
            launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
}

/** Otwiera zapisany plik w innej aplikacji (podgląd PDF, arkusz…). */
fun openSavedFile(context: Context, file: SavedFile) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(file.uri, file.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, str(R.string.detail_open_with)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, str(R.string.detail_no_app), Toast.LENGTH_LONG).show()
    }
}

/** Otwiera folder „Pobrane” w systemowym menedżerze plików. */
fun showDownloadsFolder(context: Context) {
    try {
        context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, str(R.string.detail_no_app), Toast.LENGTH_LONG).show()
    }
}
