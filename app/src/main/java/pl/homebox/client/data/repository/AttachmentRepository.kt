// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.repository

import pl.homebox.client.util.plural
import pl.homebox.client.util.str
import pl.homebox.client.R
import pl.homebox.client.data.files.replaceCachedFile
import pl.homebox.client.data.files.DownloadsSaver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.media.PhotoProcessor
import pl.homebox.client.data.media.PreparedPhoto
import pl.homebox.client.data.offline.LocalIds
import pl.homebox.client.data.offline.NetworkStatus
import pl.homebox.client.data.offline.OfflineOp
import pl.homebox.client.data.offline.OfflineStore
import pl.homebox.client.data.offline.PendingPhoto
import pl.homebox.client.data.offline.isNotDelivered
import pl.homebox.client.data.remote.HomeBoxApi
import pl.homebox.client.data.remote.ServerUrls
import pl.homebox.client.data.remote.dto.AttachmentUpdateDto
import pl.homebox.client.domain.model.Attachment
import pl.homebox.client.domain.model.AttachmentType
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/** Operacja wymaga połączenia z serwerem (nie da się jej odłożyć na później). */
class RequiresConnectionException : IOException(str(R.string.error_requires_connection))

/** Zdjęcia i inne załączniki przedmiotów. */
@Singleton
class AttachmentRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: HomeBoxApi,
    private val client: OkHttpClient,
    private val photoProcessor: PhotoProcessor,
    private val settings: SettingsRepository,
    private val entities: EntityRepository,
    private val store: OfflineStore,
    private val network: NetworkStatus,
) {
    /**
     * Wysyła zdjęcia po kolei. onProgress(wysłane, wszystkie) – do paska postępu.
     * Pierwsze zdjęcie staje się główne, jeśli przedmiot nie miał jeszcze żadnego.
     *
     * Bez połączenia (albo gdy przedmiot sam czeka na wysłanie) zdjęcia są zmniejszane,
     * zapisywane w telefonie i trafiają do kolejki – wyślą się same po powrocie sieci.
     */
    suspend fun uploadPhotos(
        entityId: String,
        uris: List<Uri>,
        hasPrimaryPhoto: Boolean,
        receipt: String? = null,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): UploadResult = store.access.write {
        val compress = settings.compressPhotos.first()
        val realId = store.resolveId(entityId)
        var needPrimary = !hasPrimaryPhoto
        var failed = 0
        var lastError: Throwable? = null
        val toQueue = mutableListOf<PendingPhoto>()
        var queueFirstPrimary = false
        var direct = network.isOnline && !LocalIds.isLocal(realId) && !store.hasPending()

        uris.forEachIndexed { index, uri ->
            onProgress(index, uris.size)
            try {
                val photo = photoProcessor.prepare(uri, compress)
                var sent = false
                if (direct) {
                    try {
                        upload(realId, photo.bytes, photo.fileName, photo.mimeType, needPrimary)
                        needPrimary = false
                        sent = true
                    } catch (e: Exception) {
                        if (e is CancellationException || !e.isNotDelivered()) throw e
                        direct = false // serwer zniknął w trakcie – reszta do kolejki
                    }
                }
                if (!sent) {
                    if (toQueue.isEmpty()) queueFirstPrimary = needPrimary
                    needPrimary = false
                    toQueue += savePending(photo)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                failed++
                lastError = e
            }
        }
        if (toQueue.isNotEmpty()) {
            val name = runCatching { store.entity(realId)?.detail?.name }.getOrNull().orEmpty()
            store.enqueue(
                OfflineOp.Photos(realId, toQueue, firstIsPrimary = queueFirstPrimary, receipt = receipt),
                plural(R.plurals.queue_photos, toQueue.size, toQueue.size, name),
            )
        }
        onProgress(uris.size, uris.size)
        // Usuń kopie zdjęć z aparatu – są już na serwerze albo w kolejce.
        cleanupCaptures()
        entities.notifyExternalChange()
        return@write UploadResult(failed = failed, queued = toQueue.size, lastError = lastError)
    }

    /** Wysłanie jednego zdjęcia z kolejki offline. */
    suspend fun remoteUploadPending(entityId: String, photo: PendingPhoto, primary: Boolean) {
        val bytes = withContext(Dispatchers.IO) { File(photo.path).readBytes() }
        upload(entityId, bytes, photo.fileName, photo.mimeType, primary)
    }

    private suspend fun upload(entityId: String, bytes: ByteArray, fileName: String, mimeType: String, primary: Boolean) {
        val filePart = MultipartBody.Part.createFormData("file", fileName, bytes.toRequestBody(mimeType.toMediaType()))
        api.uploadAttachment(
            id = entityId,
            file = filePart,
            type = "photo".toTextPart(),
            primary = primary.toString().toTextPart(),
            name = fileName.toTextPart(),
        )
    }

    private suspend fun savePending(photo: PreparedPhoto): PendingPhoto = withContext(Dispatchers.IO) {
        val ext = photo.fileName.substringAfterLast('.', "jpg")
        val file = File(store.photosDir(), "${UUID.randomUUID()}.$ext")
        file.writeBytes(photo.bytes)
        PendingPhoto(file.absolutePath, photo.fileName, photo.mimeType)
    }

    /**
     * Wysyła dokument (np. instrukcję lub paragon w PDF) wybrany z telefonu.
     * Wymaga połączenia – dokumenty nie trafiają do kolejki offline.
     */
    suspend fun uploadDocument(entityId: String, uri: Uri, type: AttachmentType, title: String) {
        val realId = store.resolveId(entityId)
        if (LocalIds.isLocal(realId) || (!network.isOnline && !network.probe())) throw RequiresConnectionException()
        val (bytes, mimeType) = withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException(str(R.string.attachment_read_failed))
            bytes to (resolver.getType(uri) ?: "application/pdf")
        }
        if (bytes.size > MAX_DOCUMENT_BYTES) {
            throw IOException(str(R.string.attachment_too_large, MAX_DOCUMENT_BYTES / (1024 * 1024)))
        }
        val name = title.trim().ifEmpty { displayName(uri) ?: "document.pdf" }
        val filePart = MultipartBody.Part.createFormData("file", displayName(uri) ?: name, bytes.toRequestBody(mimeType.toMediaType()))
        api.uploadAttachment(
            id = realId,
            file = filePart,
            type = type.apiValue.toTextPart(),
            primary = "false".toTextPart(),
            name = name.toTextPart(),
        )
        entities.notifyExternalChange()
    }

    /** Nazwa pliku wybranego w systemowym oknie wyboru (np. „instrukcja.pdf”). */
    fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    suspend fun setPrimary(entityId: String, attachment: Attachment) {
        if (!network.isOnline) throw RequiresConnectionException()
        val response = api.updateAttachment(
            entityId,
            attachment.id,
            AttachmentUpdateDto(title = attachment.title, type = attachment.type.apiValue, primary = true),
        )
        if (!response.isSuccessful) throw HttpException(response)
        entities.notifyExternalChange()
    }

    /**
     * Usuwa załącznik. Serwer po usunięciu zdjęcia głównego nie wybiera nowego (przedmiot
     * traci miniaturę na liście), więc wtedy ustawiamy jako główne pierwsze z pozostałych.
     */
    suspend fun delete(entityId: String, attachment: Attachment, remainingPhotos: List<Attachment>) {
        if (!network.isOnline) throw RequiresConnectionException()
        val response = api.deleteAttachment(entityId, attachment.id)
        if (!response.isSuccessful) throw HttpException(response)
        if (attachment.primary) {
            remainingPhotos.firstOrNull { it.id != attachment.id }?.let { next ->
                runCatching {
                    api.updateAttachment(entityId, next.id, AttachmentUpdateDto(next.title, next.type.apiValue, primary = true))
                }
            }
        }
        entities.notifyExternalChange()
    }

    /**
     * Pobiera załącznik (np. instrukcję PDF) do pamięci podręcznej, żeby otworzyć go
     * w innej aplikacji. Idzie przez ten sam OkHttp (token + przełączanie adresów).
     * Raz pobrany plik otwiera się potem także bez połączenia.
     */
    suspend fun download(entityId: String, attachment: Attachment): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "attachments/${attachment.id}").apply { mkdirs() }
        val safeName = DownloadsSaver.safeName(attachment.title.ifBlank { attachment.id })
        val target = File(dir, safeName)
        if (target.exists() && target.length() > 0 && !network.isOnline) return@withContext target
        val request = Request.Builder().url(ServerUrls.attachmentUrl(entityId, attachment.id)).build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                replaceCachedFile(target, response.body.byteStream(), response.body.contentLength())
            }
        } catch (e: IOException) {
            if (target.exists() && target.length() > 0) return@withContext target
            throw e
        }
        target
    }

    /** Plik na zdjęcie z aparatu (aplikacja aparatu zapisze do niego zdjęcie). */
    fun newCaptureFile(): File {
        val dir = File(context.cacheDir, "photos").apply { mkdirs() }
        return File(dir, "aparat_${System.currentTimeMillis()}.jpg")
    }

    private fun cleanupCaptures() {
        runCatching {
            File(context.cacheDir, "photos").listFiles()?.forEach { f ->
                // Zostaw pliki z ostatniej godziny (mogą czekać na wysłanie w formularzu).
                if (System.currentTimeMillis() - f.lastModified() > 60 * 60 * 1000) f.delete()
            }
        }
    }

    private companion object {
        /** Limit serwera HomeBox na jeden plik (ok. 11 MB). */
        const val MAX_DOCUMENT_BYTES = 11_534_336
    }

    private fun String.toTextPart() = toRequestBody("text/plain".toMediaType())
}

/** failed – nie udało się (np. uszkodzony plik), queued – czekają w kolejce offline. */
class UploadResult(val failed: Int, val queued: Int, val lastError: Throwable?)
