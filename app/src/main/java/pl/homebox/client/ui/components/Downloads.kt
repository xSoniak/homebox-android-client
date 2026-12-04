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
 * Zgody potrzebne przed pobieraniem do „Pobranych” / przywracaniem kopii. Zwraca funkcję, której
 * podaje się czynność; wykona się po pytaniu o zgodę (albo od razu, gdy pytać nie trzeba).
 *
 * - Android 8–9: zapis w pamięci (bez niego plik nie trafi do „Pobranych”).
 * - Android 13+ i [askNotifications]: powiadomienia (postęp pobierania w tle). Odmowa nie blokuje
 *   czynności – wtedy po prostu nie widać powiadomienia. Pytamy najwyżej raz na wizytę na ekranie.
 */
@Composable
fun rememberDownloadsAccess(askNotifications: Boolean = false): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var askedNotifications by remember { mutableStateOf(false) }
    val storage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pending?.invoke()
        else Toast.makeText(context, str(R.string.downloads_permission_denied), Toast.LENGTH_LONG).show()
        pending = null
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pending?.invoke()
        pending = null
    }
    return { action ->
        fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !granted(Manifest.permission.WRITE_EXTERNAL_STORAGE) -> {
                pending = action
                storage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            Build.VERSION.SDK_INT >= 33 && askNotifications && !askedNotifications && !granted(Manifest.permission.POST_NOTIFICATIONS) -> {
                askedNotifications = true
                pending = action
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> action()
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
