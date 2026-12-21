// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.files

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import pl.homebox.client.data.offline.NetworkStatus
import pl.homebox.client.data.remote.ServerUrls
import pl.homebox.client.data.repository.RequiresConnectionException
import pl.homebox.client.di.ApplicationScope
import pl.homebox.client.ui.components.fileUri
import pl.homebox.client.util.toUserMessage
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Plik zapisany w folderze „Pobrane” telefonu. [uri] – do otwarcia w innej aplikacji. */
data class SavedFile(val name: String, val uri: Uri, val mimeType: String)

/** Stan pobierania z serwera do „Pobranych” (null = nic się nie dzieje). */
sealed interface SaveState {
    val fileName: String

    /** [total] = -1, gdy serwer nie podał rozmiaru. */
    data class Running(override val fileName: String, val done: Long, val total: Long) : SaveState
    data class Done(val file: SavedFile) : SaveState { override val fileName: String get() = file.name }
    data class Failed(override val fileName: String, val message: String) : SaveState
}

/**
 * Zapisuje pliki do publicznego folderu „Pobrane” (Download) – tam, gdzie zapisują inne aplikacje
 * i gdzie pokazuje je menedżer plików.
 *
 * Wcześniej pobieraniem zajmował się systemowy DownloadManager. On działa poza aplikacją: nie zna
 * przełączania na adres zapasowy, a na Androidzie 17 nie ma też zgody na sieć lokalną, którą daje
 * się aplikacji – u użytkownika kopia „pobierała się”, ale pliku nigdzie nie było. Teraz plik idzie
 * przez ten sam OkHttp co reszta aplikacji (token, kolekcja, oba adresy serwera).
 *
 * Android 10+ – MediaStore (bez żadnych uprawnień). Android 8–9 – bezpośrednio do katalogu
 * Download (wymaga WRITE_EXTERNAL_STORAGE, o które prosi ekran – zob. `rememberDownloadsAccess`).
 */
@Singleton
class DownloadsSaver @Inject constructor(
    @ApplicationContext private val context: Context,
    client: OkHttpClient,
    private val network: NetworkStatus,
    @ApplicationScope private val scope: CoroutineScope,
    private val background: BackgroundTransfers,
) {
    // Eksport CSV serwer składa chwilę, a duża kopia ZIP płynie długo – dłuższy limit na odczyt.
    private val client = client.newBuilder().readTimeout(2, TimeUnit.MINUTES).build()

    private val _state = MutableStateFlow<SaveState?>(null)
    val state: StateFlow<SaveState?> = _state.asStateFlow()

    private var job: Job? = null
    val isRunning: Boolean get() = job?.isActive == true

    /**
     * Pobiera `path` z serwera (np. `api/v1/group/exports/{id}/download`) do „Pobranych”.
     * Działa w zasięgu aplikacji – nie przerywa się po wyjściu z ekranu; postęp w [state]. Gdy włączone
     * „w tle”, [TransferService] trzyma aplikację przy życiu także po jej zamknięciu (powiadomienie z postępem).
     */
    fun download(path: String, fileName: String, mimeType: String) {
        if (isRunning) return
        _state.value = SaveState.Running(fileName, 0, -1)
        background.start()
        job = scope.launch {
            _state.value = try {
                SaveState.Done(fetch(path, fileName, mimeType))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SaveState.Failed(fileName, e.toUserMessage())
            }
        }
    }

    fun dismiss() {
        if (!isRunning) _state.value = null
    }

    /** Kopiuje gotowy plik (np. pobrany wcześniej załącznik) do „Pobranych”. */
    suspend fun saveCopy(source: File, fileName: String, mimeType: String): SavedFile = withContext(Dispatchers.IO) {
        source.inputStream().use { input -> write(fileName, mimeType, input, source.length()) {} }
    }

    private suspend fun fetch(path: String, fileName: String, mimeType: String): SavedFile = withContext(Dispatchers.IO) {
        if (!network.isOnline && !network.probe()) throw RequiresConnectionException()
        val request = Request.Builder().url(ServerUrls.PLACEHOLDER_BASE + path.trimStart('/')).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val total = response.body.contentLength()
            var last = 0L
            write(fileName, mimeType, response.body.byteStream(), total) { done ->
                // Odświeżamy co ~1% (albo co 1 MB, gdy rozmiar nieznany), żeby nie zalewać ekranu.
                val step = if (total > 0) total / 100 else 1L shl 20
                if (done - last >= step) {
                    last = done
                    _state.value = SaveState.Running(fileName, done, total)
                }
            }
        }
    }

    private fun write(fileName: String, mimeType: String, input: InputStream, total: Long, onProgress: (Long) -> Unit): SavedFile {
        val name = safeName(fileName)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeMediaStore(name, mimeType, input, total, onProgress)
        } else {
            writeLegacy(name, mimeType, input, total, onProgress)
        }.also { if (total > 0) onProgress(total) }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeMediaStore(name: String, mimeType: String, input: InputStream, total: Long, onProgress: (Long) -> Unit): SavedFile {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            // Dopóki plik się zapisuje, inne aplikacje go nie widzą (nie ma „połówek”).
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore")
        try {
            val out = resolver.openOutputStream(uri) ?: throw IOException("MediaStore")
            out.use { copyVerified(input, it, total, onProgress) }
            val published = resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            if (published != 1) throw IOException("MediaStore")
        } catch (e: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        // System mógł dopisać „(1)”, gdy plik o tej nazwie już jest – pokazujemy prawdziwą nazwę.
        val finalName = resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: name
        return SavedFile(finalName, uri, mimeType)
    }

    @Suppress("DEPRECATION")
    private fun writeLegacy(name: String, mimeType: String, input: InputStream, total: Long, onProgress: (Long) -> Unit): SavedFile {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
        val target = uniqueFile(dir, name)
        val tmp = File.createTempFile(".homebox-", ".part", dir)
        try {
            tmp.outputStream().use { copyVerified(input, it, total, onProgress) }
            if (!tmp.renameTo(target)) throw IOException(target.path)
        } finally {
            tmp.delete()
        }
        MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf(mimeType), null)
        return SavedFile(target.name, fileUri(context, target), mimeType)
    }

    companion object {
        /** Bez znaków, których nie lubią systemy plików (nazwy załączników pochodzą od użytkownika). */
        fun safeName(name: String): String =
            name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trimStart('.').ifBlank { "homebox-file" }

        /** „plik.pdf” → „plik (1).pdf”, gdy nazwa jest zajęta. */
        fun uniqueFile(dir: File, name: String): File {
            var file = File(dir, name)
            if (!file.exists()) return file
            val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
            val base = name.substring(0, dot)
            val ext = name.substring(dot)
            var i = 1
            while (file.exists()) file = File(dir, "$base (${i++})$ext")
            return file
        }
    }
}

/** Nie publikuj pliku, jeżeli strumień skończył się przed deklarowaną długością. */
internal fun copyVerified(input: InputStream, out: OutputStream, expected: Long, onProgress: (Long) -> Unit = {}) {
    val buffer = ByteArray(64 * 1024)
    var done = 0L
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        done += n
        if (expected >= 0 && done > expected) throw IncompleteTransferException()
        out.write(buffer, 0, n)
        onProgress(done)
    }
    if (expected >= 0 && done != expected) throw IncompleteTransferException()
}

internal class IncompleteTransferException : IOException()

/** Zastąp poprzednią kopię dopiero po odebraniu całości. */
internal fun replaceCachedFile(target: File, input: InputStream, expected: Long) {
    val tmp = File.createTempFile(".homebox-", ".part", target.parentFile)
    try {
        tmp.outputStream().use { copyVerified(input, it, expected) }
        if (!tmp.renameTo(target)) throw IOException("rename")
    } finally {
        tmp.delete()
    }
}
