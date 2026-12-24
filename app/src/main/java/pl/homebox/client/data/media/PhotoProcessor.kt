// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.media

import pl.homebox.client.util.str
import pl.homebox.client.R
import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/** Zdjęcie gotowe do wysłania. */
class PreparedPhoto(val bytes: ByteArray, val fileName: String, val mimeType: String)

class PhotoTooLargeException(val sizeBytes: Long) : IOException("File too large: $sizeBytes B")

/**
 * Przygotowuje zdjęcie do wysłania na serwer.
 *
 * Domyślnie zmniejsza je do [MAX_DIMENSION] px na dłuższym boku i zapisuje jako JPEG
 * (zwykle ~0,5–1,5 MB zamiast 4–10 MB z aparatu). Uwzględnia obrót z danych EXIF,
 * żeby zdjęcie nie wylądowało na serwerze „na boku”.
 */
@Singleton
class PhotoProcessor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val resolver: ContentResolver get() = context.contentResolver

    suspend fun prepare(uri: Uri, compress: Boolean): PreparedPhoto = withContext(Dispatchers.IO) {
        // Systemowy wybór zdjęć podaje czasem samą liczbę (np. "18.jpg") – wtedy nadaj czytelną nazwę.
        val originalName = displayName(uri)?.takeUnless { it.substringBeforeLast('.').all(Char::isDigit) }
        val mime = resolver.getType(uri) ?: "image/jpeg"
        if (!compress) {
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException(str(R.string.error_read_file))
            if (bytes.size <= SERVER_LIMIT_BYTES) {
                return@withContext PreparedPhoto(bytes, originalName ?: defaultName(extensionFor(mime)), mime)
            }
            // Oryginał przekracza limit serwera – mimo ustawienia trzeba go zmniejszyć.
        }
        val bitmap = decodeScaled(uri, MAX_DIMENSION)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        bitmap.recycle()
        val bytes = out.toByteArray()
        if (bytes.size > SERVER_LIMIT_BYTES) throw PhotoTooLargeException(bytes.size.toLong())
        val name = (originalName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: defaultName(null).removeSuffix(".jpg")) + ".jpg"
        PreparedPhoto(bytes, name, "image/jpeg")
    }

    internal fun decodeScaled(uri: Uri, maxDim: Int): Bitmap =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // ImageDecoder sam obraca zdjęcie wg EXIF.
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = maxDim.toFloat() / max(w, h)
                if (scale < 1f) decoder.setTargetSize((w * scale).roundToInt(), (h * scale).roundToInt())
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            decodeScaledLegacy(uri, maxDim)
        }

    /** Android 8–8.1: BitmapFactory + ręczny obrót wg EXIF. */
    private fun decodeScaledLegacy(uri: Uri, maxDim: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IOException(str(R.string.error_read_photo))

        val rotation = resolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val scale = (maxDim.toFloat() / max(decoded.width, decoded.height)).coerceAtMost(1f)
        if (rotation == 0f && scale == 1f) return decoded
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation)
        }
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
            if (it != decoded) decoded.recycle()
        }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun extensionFor(mime: String) = when (mime) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/heic", "image/heif" -> "heic"
        else -> "jpg"
    }

    private fun defaultName(ext: String?): String =
        str(R.string.photo_file_prefix) + "_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + "." + (ext ?: "jpg")

    companion object {
        const val MAX_DIMENSION = 2560
        const val JPEG_QUALITY = 85
        /** Limit serwera HomeBox zmierzony na instancji 0.27.1 (domyślna konfiguracja): 11 534 336 B (11 MiB). */
        const val SERVER_LIMIT_BYTES = 11_534_336
    }
}
