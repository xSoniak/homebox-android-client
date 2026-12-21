// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okio.BufferedSink
import pl.homebox.client.R
import pl.homebox.client.data.files.BackgroundTransfers
import pl.homebox.client.di.ApplicationScope
import pl.homebox.client.util.str
import pl.homebox.client.util.toUserMessage
import retrofit2.HttpException
import java.io.FileNotFoundException
import javax.inject.Inject
import javax.inject.Singleton

/** Stan przywracania kopii zapasowej (null = nic się nie dzieje). */
sealed interface RestoreState {
    /** Wysyłanie pliku na serwer; [total] = -1, gdy rozmiar nieznany. */
    data class Uploading(val sent: Long, val total: Long) : RestoreState
    /** Serwer odtwarza dane z pliku. */
    data class Processing(val progress: Int) : RestoreState
    data class Done(val collectionName: String, val active: Boolean) : RestoreState {
        val message: String get() = str(
            if (active) R.string.backup_restore_done else R.string.backup_restore_pending,
            collectionName,
        )
    }
    data class Failed(val message: String) : RestoreState
}

/**
 * Przywracanie kopii zapasowej z pliku ZIP. Działa w zasięgu aplikacji, więc nie przerywa się
 * po wyjściu z ekranu Narzędzi (duża kopia może wysyłać się kilka minut).
 */
@Singleton
class BackupRestore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val collections: CollectionRepository,
    @ApplicationScope private val scope: CoroutineScope,
    private val background: BackgroundTransfers,
) {
    private val _state = MutableStateFlow<RestoreState?>(null)
    val state: StateFlow<RestoreState?> = _state.asStateFlow()

    private var job: Job? = null

    val isRunning: Boolean get() = job?.isActive == true

    /** Nazwa i rozmiar pliku (do okna potwierdzenia). */
    fun describe(uri: Uri): Pair<String?, Long?> = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (!c.moveToFirst()) null to null
            else c.getString(0) to (if (c.isNull(1)) null else c.getLong(1).takeIf { it > 0 })
        }
    }.getOrNull() ?: (null to null)

    fun start(uri: Uri, collectionName: String) {
        if (isRunning) return
        val (fileName, size) = describe(uri)
        val total = size ?: -1L
        _state.value = RestoreState.Uploading(0, total)
        background.start()
        job = scope.launch {
            try {
                val body = UriRequestBody(context, uri, total) { sent ->
                    val now = _state.value
                    // Odświeżamy co ~1%, żeby nie zalewać interfejsu zmianami.
                    if (now !is RestoreState.Uploading || total <= 0 || (sent - now.sent) * 100 >= total || sent == total) {
                        _state.value = RestoreState.Uploading(sent, total)
                    }
                }
                val part = MultipartBody.Part.createFormData("file", fileName ?: "homebox-backup.zip", body)
                val info = collections.restoreBackup(collectionName, part) { progress ->
                    _state.value = RestoreState.Processing(progress)
                }
                _state.value = RestoreState.Done(info.name, info.isActive)
            } catch (e: CancellationException) {
                _state.value = null
                throw e
            } catch (e: Exception) {
                _state.value = RestoreState.Failed(errorMessage(e))
            }
        }
    }

    /** Zamyka komunikat o zakończeniu (w trakcie przywracania nic nie robi). */
    fun dismiss() {
        if (!isRunning) _state.value = null
    }

    private fun errorMessage(e: Exception): String = when {
        e is RestoreUnconfirmedException -> str(R.string.restore_unconfirmed)
        e is BackupRestoreException && e.serverError.orEmpty().let { it.contains("zip", true) || it.contains("manifest", true) } ->
            str(R.string.backup_restore_error_not_backup)
        e is BackupRestoreException -> str(R.string.backup_restore_error_server, e.serverError.orEmpty())
        e is HttpException && e.code() == 413 -> str(R.string.backup_restore_error_too_big)
        e is FileNotFoundException -> str(R.string.backup_restore_error_file)
        else -> e.toUserMessage()
    }
}

/** Treść zapytania czytana prosto z pliku (bez wczytywania całej kopii do pamięci). */
private class UriRequestBody(
    private val context: Context,
    private val uri: Uri,
    private val length: Long,
    private val onProgress: (Long) -> Unit,
) : RequestBody() {
    override fun contentType(): MediaType = ZIP

    override fun contentLength(): Long = length

    override fun writeTo(sink: BufferedSink) {
        val input = context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException(uri.toString())
        input.use {
            val buffer = ByteArray(64 * 1024)
            var sent = 0L
            while (true) {
                val n = it.read(buffer)
                if (n < 0) break
                sink.write(buffer, 0, n)
                sent += n
                onProgress(sent)
            }
        }
    }

    private companion object {
        val ZIP = "application/zip".toMediaType()
    }
}
