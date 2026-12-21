// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.offline

internal class CollectionBusyException : Exception()

/** Nie odkładaj zapisu na później: po zmianie kolekcji trafiłby do innego zbioru. */
internal class CollectionAccess {
    private var writers = 0
    private var switching = false

    suspend fun <T> write(block: suspend () -> T): T {
        synchronized(this) {
            if (switching) throw CollectionBusyException()
            writers++
        }
        try {
            return block()
        } finally {
            synchronized(this) { writers-- }
        }
    }

    suspend fun <T> switch(block: suspend () -> T): T {
        synchronized(this) {
            if (switching || writers != 0) throw CollectionBusyException()
            switching = true
        }
        try {
            return block()
        } finally {
            synchronized(this) { switching = false }
        }
    }
}
