// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.offline

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.repository.SessionManager
import pl.homebox.client.data.repository.SessionState
import java.util.concurrent.TimeUnit

/**
 * Wysyłanie kolejki offline w tle – także gdy aplikacja jest zamknięta.
 *
 * Gdy w kolejce pojawia się zmiana, planujemy jedno zadanie WorkManagera z warunkiem
 * „jest sieć”. System uruchomi je po powrocie zasięgu (np. po wyjściu z piwnicy).
 * Jeśli serwer jeszcze nie odpowiada (np. tylko adres w sieci domowej, a telefon jest poza domem),
 * zadanie ponawia się z rosnącymi odstępami, aż kolejka się wyśle.
 * Użytkownik może to wyłączyć w Ustawieniach (wtedy kolejka wysyła się tylko przy otwartej aplikacji).
 */
object BackgroundSync {
    private const val WORK_NAME = "offline-queue-sync"

    fun schedule(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        // KEEP: zaplanowane zadanie i tak wyśle całą kolejkę, także zmiany dodane później.
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

/** Zależności dla [SyncWorker] (WorkManager tworzy go sam, poza Hiltem). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface SyncWorkerEntryPoint {
    fun syncManager(): SyncManager
    fun offlineStore(): OfflineStore
    fun sessionManager(): SessionManager
    fun settings(): SettingsRepository
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, SyncWorkerEntryPoint::class.java)
        // Wysyłanie w tle wyłączone w ustawieniach – kolejka poczeka na otwarcie aplikacji.
        if (!deps.settings().backgroundSync.first()) return Result.success()
        // Po zimnym starcie sesja wczytuje się chwilę z zaszyfrowanego magazynu.
        val session = deps.sessionManager().state.first { it !is SessionState.Loading }
        if (session !is SessionState.LoggedIn) return Result.success()
        val store = deps.offlineStore()
        if (!store.hasPending()) return Result.success()
        deps.syncManager().syncNow()
        // Zostały zmiany (serwer nieosiągalny) – spróbuj później. Zmiany odrzucone przez serwer
        // nie liczą się do hasPending(): czekają na decyzję użytkownika w aplikacji.
        return if (store.hasPending()) Result.retry() else Result.success()
    }
}
