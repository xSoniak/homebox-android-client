// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import java.time.LocalDate

/**
 * Wpis konserwacji (przegląd, wymiana filtra, serwis…). Wpis jest albo wykonany
 * ([completed] != null), albo tylko zaplanowany na [scheduled].
 */
data class MaintenanceEntry(
    val id: String,
    val name: String,
    val description: String,
    val completed: LocalDate?,
    val scheduled: LocalDate?,
    val cost: Double,
    /** Obiekt, którego dotyczy wpis (wypełnione w liście dla całej kolekcji). */
    val itemId: String? = null,
    val itemName: String? = null,
) {
    fun status(today: LocalDate = LocalDate.now()): MaintenanceStatus = when {
        completed != null -> MaintenanceStatus.DONE
        scheduled != null && scheduled.isBefore(today) -> MaintenanceStatus.OVERDUE
        scheduled != null && !scheduled.isAfter(today.plusDays(SOON_DAYS)) -> MaintenanceStatus.SOON
        else -> MaintenanceStatus.PLANNED
    }

    companion object {
        /** Ile dni naprzód termin liczy się jako „wkrótce”. */
        const val SOON_DAYS = 7L
    }
}

enum class MaintenanceStatus { OVERDUE, SOON, PLANNED, DONE }

/**
 * Kolejność na liście: najpierw zaległe i zaplanowane (od najbliższego terminu),
 * potem wykonane (od najnowszego).
 */
fun List<MaintenanceEntry>.sortedForDisplay(): List<MaintenanceEntry> {
    val (done, open) = partition { it.completed != null }
    return open.sortedWith(compareBy(nullsLast()) { it.scheduled }) +
        done.sortedWith(compareByDescending<MaintenanceEntry> { it.completed })
}

/** Podsumowanie terminów: ile zaległych i ile w najbliższych dniach. */
data class MaintenanceDue(val overdue: Int, val soon: Int) {
    val isEmpty: Boolean get() = overdue == 0 && soon == 0
}

fun List<MaintenanceEntry>.dueSummary(today: LocalDate = LocalDate.now()): MaintenanceDue {
    val statuses = map { it.status(today) }
    return MaintenanceDue(
        overdue = statuses.count { it == MaintenanceStatus.OVERDUE },
        soon = statuses.count { it == MaintenanceStatus.SOON },
    )
}

/** Dane formularza wpisu (daty jako "RRRR-MM-DD" albo ""). */
data class MaintenanceForm(
    val name: String = "",
    val description: String = "",
    val completedDate: String = "",
    val scheduledDate: String = "",
    val cost: String = "",
) {
    val costValue: Double? get() = cost.trim().replace(',', '.').takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val hasDate: Boolean get() = completedDate.isNotBlank() || scheduledDate.isNotBlank()
    val isValid: Boolean get() = name.isNotBlank() && hasDate && (cost.isBlank() || costValue != null)
}

fun MaintenanceEntry.toForm() = MaintenanceForm(
    name = name,
    description = description,
    completedDate = completed?.toString().orEmpty(),
    scheduledDate = scheduled?.toString().orEmpty(),
    cost = if (cost == 0.0) "" else cost.toBigDecimal().stripTrailingZeros().toPlainString(),
)
