// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.files

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun supportsUnknownLengthAndMultipleBuffers() {
        val bytes = ByteArray(150_000) { it.toByte() }
        val out = ByteArrayOutputStream()
        val progress = mutableListOf<Long>()
        copyVerified(bytes.inputStream(), out, -1) { progress.add(it) }
        assertArrayEquals(bytes, out.toByteArray())
        assertEquals(bytes.size.toLong(), progress.last())
    }

    @Test
    fun truncatedAndOversizedStreamsFail() {
        for (size in listOf(2L, 4L)) {
            assertThrows(IncompleteTransferException::class.java) {
                copyVerified(byteArrayOf(1, 2, 3).inputStream(), ByteArrayOutputStream(), size)
            }
        }
    }

    @Test
    fun connectionLossPreservesCacheAndCleansTemporaryFile() {
        val target = File(folder.root, "manual.pdf").apply { writeText("old") }
        val broken = object : InputStream() {
            var remaining = 100
            override fun read(): Int = if (remaining-- > 0) 1 else throw IOException("interrupted")
        }
        assertThrows(IOException::class.java) { replaceCachedFile(target, broken, -1) }
        assertEquals("old", target.readText())
        assertEquals(listOf("manual.pdf"), folder.root.list()?.toList())
        replaceCachedFile(target, "new".byteInputStream(), 3)
        assertEquals("new", target.readText())
    }
}
