// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import pl.homebox.client.data.offline.NetworkStatus
import pl.homebox.client.data.offline.OfflineStore
import pl.homebox.client.data.remote.AdminApi
import pl.homebox.client.domain.model.ValueSummary
import javax.inject.Inject
import javax.inject.Singleton

/** Wartość inwentarza z walutą kolekcji. */
data class ValueOverview(val summary: ValueSummary, val currency: String?)

/**
 * Dane do kart nad listą przedmiotów: wartość inwentarza (z kopii w telefonu, działa offline)
 * i waluta kolekcji (z serwera, zapamiętywana na czas bez połączenia).
 */
@Singleton
class OverviewRepository @Inject constructor(
    private val adminApi: AdminApi,
    private val store: OfflineStore,
    private val network: NetworkStatus,
) {
    /**
     * Sygnał „kopia offline się zmieniła” odczytywany z bazy – nie gubi pierwszego pobrania po
     * zalogowaniu (jednorazowe zdarzenie mogło przyjść, zanim ekran zaczął słuchać).
     */
    fun snapshotUpdates(): Flow<Unit> = store.observeSnapshotAt().distinctUntilChanged().map { }

    suspend fun values(): ValueOverview? {
        if (!store.hasSnapshot()) return null
        if (network.isOnline) {
            runCatching { adminApi.group().currency }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { store.saveCurrency(it) }
        }
        return ValueOverview(store.valueSummary(), store.currency())
    }

    /** Waluta kolekcji zapamiętana przy ostatnim połączeniu (np. do kosztów konserwacji). */
    suspend fun currency(): String? = store.currency()
}
