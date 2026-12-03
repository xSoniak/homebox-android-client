package pl.homebox.client.data.repository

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
