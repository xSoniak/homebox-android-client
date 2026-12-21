// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.repository

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.homebox.client.data.offline.CollectionAccess
import pl.homebox.client.data.offline.CollectionBusyException

class WriteSafetyTest {
    @Test
    fun confirmationChecksIdentityEvenWhenCountIsUnchanged() {
        val ids = setOf("a", "b")
        verifyContents(ids, listOf("b" to "B", "a" to "A"))
        for (current in listOf(listOf("a"), listOf("a", "c"), listOf("a", "b", "c"))) {
            val result = runCatching { verifyContents(ids, current.map { it to it }) }
            assertTrue(result.exceptionOrNull() is ContentsChangedException)
        }
    }

    @Test
    fun switchingAndSavingExcludeEachOtherAndReleaseAfterFailure() = runBlocking {
        val access = CollectionAccess()
        access.write {
            assertTrue(runCatching { access.switch {} }.exceptionOrNull() is CollectionBusyException)
        }
        access.switch {
            assertTrue(runCatching { access.write {} }.exceptionOrNull() is CollectionBusyException)
        }
        runCatching { access.write { error("failed") } }
        access.switch {}
    }
}
