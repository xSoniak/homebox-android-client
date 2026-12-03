// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MaintenanceTest {
    private val today = LocalDate.of(2026, 12, 3)

    private fun entry(id: String, scheduled: LocalDate? = null, completed: LocalDate? = null) =
        MaintenanceEntry(id, id, "", completed = completed, scheduled = scheduled, cost = 0.0)

    @Test
    fun statusByDates() {
        assertEquals(MaintenanceStatus.OVERDUE, entry("a", scheduled = today.minusDays(1)).status(today))
        assertEquals(MaintenanceStatus.SOON, entry("b", scheduled = today).status(today))
        assertEquals(MaintenanceStatus.SOON, entry("c", scheduled = today.plusDays(7)).status(today))
        assertEquals(MaintenanceStatus.PLANNED, entry("d", scheduled = today.plusDays(8)).status(today))
        // Wykonany po terminie to już historia, nie zaległość.
        assertEquals(MaintenanceStatus.DONE, entry("e", scheduled = today.minusDays(30), completed = today).status(today))
    }

    @Test
    fun openFirstByDateThenHistoryNewestFirst() {
        val list = listOf(
            entry("done-old", completed = today.minusDays(100)),
            entry("later", scheduled = today.plusDays(30)),
            entry("done-new", completed = today.minusDays(1)),
            entry("sooner", scheduled = today.plusDays(2)),
        )
        assertEquals(listOf("sooner", "later", "done-new", "done-old"), list.sortedForDisplay().map { it.id })
    }

    @Test
    fun dueSummaryCountsOverdueAndSoon() {
        val due = listOf(
            entry("a", scheduled = today.minusDays(3)),
            entry("b", scheduled = today.plusDays(3)),
            entry("c", scheduled = today.plusDays(60)),
            entry("d", scheduled = today.minusDays(3), completed = today),
        ).dueSummary(today)
        assertEquals(MaintenanceDue(overdue = 1, soon = 1), due)
        assertTrue(listOf(entry("x", scheduled = today.plusDays(60))).dueSummary(today).isEmpty)
    }

    @Test
    fun formValidation() {
        assertFalse(MaintenanceForm(name = "Filtr").isValid) // brak daty
        assertTrue(MaintenanceForm(name = "Filtr", scheduledDate = "2027-01-01").isValid)
        assertEquals(12.5, MaintenanceForm(cost = "12,50").costValue!!, 0.0001)
        assertFalse(MaintenanceForm(name = "Filtr", completedDate = "2026-01-01", cost = "abc").isValid)
        assertEquals("12.5", entry("x", completed = today).copy(cost = 12.5).toForm().cost)
    }
}
