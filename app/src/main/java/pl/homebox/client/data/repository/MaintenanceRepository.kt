// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.repository

import pl.homebox.client.data.offline.NetworkStatus
import pl.homebox.client.data.remote.HomeBoxApi
import pl.homebox.client.data.remote.dto.MaintenanceEntryDto
import pl.homebox.client.data.remote.dto.MaintenanceWriteDto
import pl.homebox.client.domain.model.MaintenanceEntry
import pl.homebox.client.domain.model.MaintenanceForm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import retrofit2.HttpException
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Konserwacja (przeglądy, serwis, wymiany) – dziennik przy przedmiocie i terminy w całej kolekcji.
 * Działa tylko z połączeniem (nie ma jej w kopii offline).
 */
@Singleton
class MaintenanceRepository @Inject constructor(
    private val api: HomeBoxApi,
    private val network: NetworkStatus,
) {
    private val _changes = MutableStateFlow(0L)
    /** Licznik zmian wpisów – ekrany (szczegóły, lista) odświeżają się po dodaniu/edycji/usunięciu. */
    val changes: StateFlow<Long> = _changes.asStateFlow()

    private suspend fun <T> online(block: suspend () -> T): T {
        if (!network.isOnline && !network.probe()) throw RequiresConnectionException()
        return block()
    }

    private suspend fun <T> write(block: suspend () -> T): T = online(block).also { _changes.value++ }

    /** Wszystkie wpisy jednego obiektu. */
    suspend fun entriesOf(entityId: String): List<MaintenanceEntry> = online {
        api.maintenanceOf(entityId).map { it.toDomain() }
    }

    /** Zaplanowane (jeszcze niewykonane) wpisy w całej kolekcji. */
    suspend fun scheduled(): List<MaintenanceEntry> = online {
        api.allMaintenance(status = "scheduled").map { it.toDomain() }
    }

    suspend fun create(entityId: String, form: MaintenanceForm): MaintenanceEntry = write {
        api.createMaintenance(entityId, form.toDto()).toDomain()
    }

    suspend fun update(id: String, form: MaintenanceForm): MaintenanceEntry = write {
        api.updateMaintenance(id, form.toDto()).toDomain()
    }

    /** Oznacza zaplanowany wpis jako wykonany dzisiaj (termin zostaje w historii). */
    suspend fun markDone(entry: MaintenanceEntry, date: LocalDate = LocalDate.now()): MaintenanceEntry = write {
        api.updateMaintenance(
            entry.id,
            MaintenanceWriteDto(
                name = entry.name,
                description = entry.description,
                completedDate = date.toString(),
                scheduledDate = entry.scheduled?.toString().orEmpty(),
                cost = entry.cost.toPlainCost(),
            ),
        ).toDomain()
    }

    suspend fun delete(id: String) = write {
        val response = api.deleteMaintenance(id)
        if (!response.isSuccessful && response.code() != 404) throw HttpException(response)
    }
}

internal fun MaintenanceEntryDto.toDomain() = MaintenanceEntry(
    id = id,
    name = name,
    description = description,
    completed = completedDate.toLocalDateOrNull(),
    scheduled = scheduledDate.toLocalDateOrNull(),
    cost = cost.toDoubleOrNull() ?: 0.0,
    itemId = itemId,
    itemName = itemName,
)

internal fun MaintenanceForm.toDto() = MaintenanceWriteDto(
    name = name.trim(),
    description = description.trim(),
    completedDate = completedDate,
    scheduledDate = scheduledDate,
    cost = (costValue ?: 0.0).toPlainCost(),
)

private fun Double.toPlainCost(): String = toBigDecimal().stripTrailingZeros().toPlainString()

/** "2026-12-03" albo "2026-12-03T00:00:00Z" → data; pusty tekst i „zerowa” data Go → null. */
private fun String.toLocalDateOrNull(): LocalDate? =
    runCatching { LocalDate.parse(take(10)) }.getOrNull()?.takeIf { it.year > 1 }
