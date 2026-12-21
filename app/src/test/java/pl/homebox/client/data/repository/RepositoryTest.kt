// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.repository

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import pl.homebox.client.data.remote.dto.EntityListDto
import pl.homebox.client.data.remote.dto.EntitySummaryDto
import pl.homebox.client.data.remote.dto.ExportDto

class RepositoryTest {
    @Test
    fun childrenSpanMultipleServerLimitedPages() = runBlocking {
        val all = List(1003) { EntitySummaryDto(it.toString()) }
        val pages = all.chunked(250)
        val result = collectEntityPages { page ->
            EntityListDto(items = pages[page - 1], page = page, total = all.size)
        }
        assertEquals(all, result)
    }

    @Test
    fun repeatedOrMissingPageStopsDeletion() {
        for (repeat in listOf(true, false)) {
            assertThrows(IncompleteEntityListException::class.java) {
                runBlocking {
                    collectEntityPages {
                        val items = if (it == 1 || repeat) listOf(EntitySummaryDto("one")) else emptyList()
                        EntityListDto(items = items, total = 2)
                    }
                }
            }
        }
    }

    private val running = ExportDto(id = "test", status = "running")

    @Test
    fun missingImportOrConnectionLossHasBoundedRetries() {
        var attempts = 0
        assertThrows(RestoreUnconfirmedException::class.java) {
            runBlocking {
                awaitImport(running, {}) {
                    if (++attempts % 2 == 0) throw IOException()
                    null
                }
            }
        }
        assertEquals(10, attempts)
    }

    @Test
    fun importRecoversAfterTemporaryAbsence() = runBlocking {
        var attempts = 0
        awaitImport(running, {}) {
            when (++attempts) {
                9 -> running
                18 -> running.copy(status = "completed")
                else -> null
            }
        }
        assertEquals(18, attempts)
    }

    @Test
    fun serverFailureIsDistinctFromMissingConfirmation() {
        assertThrows(BackupRestoreException::class.java) {
            runBlocking { awaitImport(running, {}) { running.copy(status = "failed") } }
        }
    }
}
