// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.files

import android.Manifest
import android.app.DownloadManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import pl.homebox.client.MainActivity
import pl.homebox.client.R
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.repository.BackupRestore
import pl.homebox.client.data.repository.RestoreState
import pl.homebox.client.di.ApplicationScope
import pl.homebox.client.util.str
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Uruchamia [TransferService], gdy zaczyna się pobieranie do „Pobranych” albo przywracanie kopii –
 * o ile w Narzędziach włączono „w tle” (domyślnie tak).
 */
@Singleton
class BackgroundTransfers @Inject constructor(
    @ApplicationContext private val context: Context,
    settings: SettingsRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    @Volatile private var enabled = true

    init {
        scope.launch { settings.backgroundTransfers.collect { enabled = it } }
    }

    fun start() {
        if (!enabled) return
        // Wywoływane po kliknięciu użytkownika (aplikacja na ekranie), więc Android pozwala uruchomić usługę.
        runCatching { ContextCompat.startForegroundService(context, Intent(context, TransferService::class.java)) }
    }
}

/**
 * Usługa na pierwszym planie, która trzyma aplikację przy życiu, gdy kopia zapasowa się pobiera albo
 * przywraca (duża kopia to kilka minut). Sama praca dzieje się w [DownloadsSaver] i [BackupRestore];
 * tutaj tylko powiadomienie z postępem, a po zakończeniu – powiadomienie z wynikiem.
 */
@AndroidEntryPoint
class TransferService : Service() {
    @Inject lateinit var saver: DownloadsSaver
    @Inject lateinit var restorer: BackupRestore

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel(this)
        // Przy ponowieniu poprzedni błąd nie dotyczy już bieżącej próby.
        NotificationManagerCompat.from(this).cancel(ID_RESULT)
        ServiceCompat.startForeground(
            this,
            ID_PROGRESS,
            progressNotification(saver.state.value, restorer.state.value),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        if (job == null) {
            job = scope.launch {
                // startForeground już opublikował pierwszy stan. Zbyt częste aktualizacje
                // powodują odrzucanie powiadomień przez Androida, także wyniku transferu.
                var lastProgressAt = SystemClock.elapsedRealtime()
                combine(saver.state, restorer.state) { save, restore -> save to restore }.collect { (save, restore) ->
                    val active = save is SaveState.Running || restore is RestoreState.Uploading || restore is RestoreState.Processing
                    if (active) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastProgressAt >= PROGRESS_INTERVAL_MS) {
                            notify(ID_PROGRESS, progressNotification(save, restore))
                            lastProgressAt = now
                        }
                    } else {
                        ServiceCompat.stopForeground(this@TransferService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        resultNotification(save, restore)?.let { notify(ID_RESULT, it) }
                        stopSelf()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun progressNotification(save: SaveState?, restore: RestoreState?): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openApp())
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        when {
            restore is RestoreState.Uploading -> {
                val pct = if (restore.total > 0) (restore.sent * 100 / restore.total).toInt().coerceIn(0, 100) else -1
                builder.setSmallIcon(R.drawable.ic_stat_upload)
                    .setContentTitle(str(R.string.transfer_restoring))
                    .setContentText(if (pct >= 0) str(R.string.backup_restore_uploading, pct) else null)
                    .setProgress(100, pct.coerceAtLeast(0), pct < 0)
            }
            restore is RestoreState.Processing -> builder.setSmallIcon(R.drawable.ic_stat_upload)
                .setContentTitle(str(R.string.transfer_restoring))
                .setContentText(str(R.string.backup_restore_processing, restore.progress))
                .setProgress(100, restore.progress, false)
            save is SaveState.Running -> {
                val pct = if (save.total > 0) (save.done * 100 / save.total).toInt().coerceIn(0, 100) else -1
                builder.setSmallIcon(R.drawable.ic_stat_download)
                    .setContentTitle(save.fileName)
                    .setContentText(if (pct >= 0) str(R.string.transfer_percent, pct) else null)
                    .setProgress(100, pct.coerceAtLeast(0), pct < 0)
            }
            else -> builder.setSmallIcon(R.drawable.ic_stat_download).setContentTitle(str(R.string.transfer_channel))
        }
        return builder.build()
    }

    /** Wynik: zapisany plik (stuknięcie otwiera go / folder „Pobrane”), przywrócona kopia albo błąd. */
    private fun resultNotification(save: SaveState?, restore: RestoreState?): Notification? {
        val builder = NotificationCompat.Builder(this, CHANNEL).setAutoCancel(true)
        when {
            restore is RestoreState.Done -> builder.setSmallIcon(R.drawable.ic_stat_upload)
                .setContentTitle(str(R.string.transfer_restoring))
                .setContentText(restore.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(restore.message))
                .setContentIntent(openApp())
            restore is RestoreState.Failed -> builder.setSmallIcon(R.drawable.ic_stat_upload)
                .setContentTitle(str(R.string.transfer_restoring))
                .setContentText(restore.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(restore.message))
                .setContentIntent(openApp())
            save is SaveState.Done -> {
                val file = save.file
                val view = if (file.name.endsWith(".zip")) {
                    Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
                } else {
                    Intent(Intent.ACTION_VIEW).setDataAndType(file.uri, file.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                builder.setSmallIcon(R.drawable.ic_stat_download)
                    .setContentTitle(str(R.string.downloads_saved, file.name))
                    .setContentIntent(PendingIntent.getActivity(this, 1, view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PENDING_FLAGS))
            }
            save is SaveState.Failed -> builder.setSmallIcon(R.drawable.ic_stat_download)
                .setContentTitle(str(R.string.downloads_failed, save.fileName, save.message))
                .setContentIntent(openApp())
            else -> return null
        }
        return builder.build()
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PENDING_FLAGS,
    )

    private fun notify(id: Int, notification: Notification) {
        // Bez zgody na powiadomienia (Android 13+) usługa i tak działa – tylko nie widać postępu.
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        NotificationManagerCompat.from(this).notify(id, notification)
    }

    private companion object {
        const val CHANNEL = "transfers"
        const val PROGRESS_INTERVAL_MS = 500L
        const val ID_PROGRESS = 41
        const val ID_RESULT = 42
        const val PENDING_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        fun ensureChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, str(R.string.transfer_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
    }
}
