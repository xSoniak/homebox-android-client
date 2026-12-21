// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote


import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonContentTypeInterceptorTest {
    private val interceptor = JsonContentTypeInterceptor()

    @Test
    fun multipartUploadCannotBeReplayedAndKeepsBoundaryAndBytes() {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", "photo.jpg", byteArrayOf(1, 2, 3).toRequestBody("image/jpeg".toMediaType()))
            .build()
        val request = Request.Builder().url("https://example.org/attachments").post(body).build()
        val upload = checkNotNull(interceptor.prepare(request).body)
        assertTrue(upload.isOneShot())
        assertEquals(body.contentType(), upload.contentType())
        assertEquals(body.contentLength(), upload.contentLength())
        assertEquals(Buffer().also { body.writeTo(it) }, Buffer().also { upload.writeTo(it) })
    }

    @Test
    fun loginKeepsPlainJsonAndOriginalRetryPolicy() {
        val body = "{}".toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder().url("https://example.org/login").post(body).build()
        val prepared = checkNotNull(interceptor.prepare(request).body)
        assertEquals("application/json", prepared.contentType().toString())
        assertFalse(prepared.isOneShot())
    }
}
