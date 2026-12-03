// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ValueSummaryTest {
    private fun loc(id: String, parent: String? = null) = ValueEntity(id, id, parent, isLocation = true, archived = false, quantity = 1.0, price = 0.0)
    private fun item(id: String, parent: String?, price: Double, qty: Double = 1.0, archived: Boolean = false) =
        ValueEntity(id, id, parent, isLocation = false, archived = archived, quantity = qty, price = price)

    @Test
    fun totalCountsQuantityAndSkipsArchived() {
        val s = computeValueSummary(
            listOf(
                loc("Dom"),
                item("tv", "Dom", 2000.0),
                item("baterie", "Dom", 5.0, qty = 4.0),
                item("stary", "Dom", 999.0, archived = true),
                item("bez ceny", "Dom", 0.0),
            ),
        )
        assertEquals(2020.0, s.total, 0.001)
        assertEquals(3, s.items)
        assertEquals(2, s.priced)
    }

    @Test
    fun singleRootIsSplitIntoRoomsIncludingBoxes() {
        val s = computeValueSummary(
            listOf(
                loc("Dom"),
                loc("Salon", "Dom"),
                loc("Piwnica", "Dom"),
                item("pudełko", "Piwnica", 0.0),
                item("wiertarka", "pudełko", 300.0),
                item("tv", "Salon", 2000.0),
            ),
        )
        assertEquals(listOf("Salon" to 2000.0, "Piwnica" to 300.0), s.topLocations.map { it.name to it.total })
    }

    @Test
    fun emptyPlacesAreHidden() {
        val s = computeValueSummary(listOf(loc("A"), loc("B"), item("x", "A", 10.0)))
        assertEquals(listOf("A"), s.topLocations.map { it.id })
    }
}
