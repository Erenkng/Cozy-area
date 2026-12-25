package com.eren.muzik.download

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.eren.muzik.MainActivity
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/** Kuyruğu ekran kapalıyken de indirir. Ağ yoksa Android başlatmaz, ağ giderse durdurur ve gelince yeniden çağırır. */
class DownloadWorker(private val context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val container = (context.applicationContext as MuzikApp).container
    private val notifications = context.getSystemService(NotificationManager::class.java)

    override suspend fun doWork(): Result = coroutineScope {
        // Yapacak iş yoksa bildirim göstermeden bitir.
        if (container.downloadRepo.unfinishedIds().isEmpty()) return@coroutineScope Result.success()
        try {
            setForeground(info(emptyList()))
        } catch (e: ForegroundServiceStartNotAllowedException) {
            // Uygulama arkadayken Android izin vermeyebilir; iş yine çalışır, yalnız daha kısa süre.
            Log.w("Indirme", "Ön plana geçemedi: ${e.javaClass.simpleName}")
        } catch (e: IllegalStateException) {
            Log.w("Indirme", "Ön plana geçemedi: ${e.javaClass.simpleName}")
        }
        val updates = launch {
            container.downloadEngine.active.filter { it.isNotEmpty() }
                .map { list -> list.map { it.copy(progress = it.progress?.let { share -> (share * 20).toInt() / 20f }) } }
                .distinctUntilChanged()
                .collect { notifications.notify(NOTIFICATION, notification(it)) }
        }
        val result = try {
            container.downloadEngine.drain()
        } finally {
            updates.cancel()
        }
        if (result is DrainResult.Again) start(context, container.wifiOnly(), result.afterMs)
        Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info(emptyList())

    private fun info(active: List<ActiveDownload>) = ForegroundInfo(NOTIFICATION, notification(active), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

    private fun notification(all: List<ActiveDownload>): Notification {
        val active = all.singleOrNull()
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.tab_downloads), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val percent = active?.progress?.let { (it * 100).toInt() }
        val step = if (all.size > 1) all.joinToString(", ") { it.title } else context.getString(active?.step.label())
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(active?.title ?: if (all.isEmpty()) context.getString(R.string.tab_downloads) else context.resources.getQuantityString(R.plurals.downloading_songs, all.size, all.size))
            .setContentText(if (percent == null) step else context.getString(R.string.step_percent, step, percent))
            .setProgress(100, percent ?: 0, percent == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
    }

    companion object {
        private const val CHANNEL = "indirme"
        private const val NOTIFICATION = 41
        private const val WORK = "indirme"
        private const val WORK_LATER = "indirme-sonra"

        /** Zaten çalışıyorsa arkasına eklenir; yeni eklenen satır gözden kaçmaz. */
        fun start(context: Context, wifiOnly: Boolean, afterMs: Long = 0) {
            val network = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                .setInitialDelay(afterMs, TimeUnit.MILLISECONDS)
                .build()
            val manager = WorkManager.getInstance(context)
            if (afterMs > 0) manager.enqueueUniqueWork(WORK_LATER, ExistingWorkPolicy.REPLACE, request)
            else manager.enqueueUniqueWork(WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        /** İnen kısım kalır, satırlar kuyrukta bekler. */
        fun stop(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK)
            WorkManager.getInstance(context).cancelUniqueWork(WORK_LATER)
        }
    }
}

fun DownloadStep?.label(): Int = when (this) {
    null, DownloadStep.RESOLVING -> R.string.step_resolving
    DownloadStep.DOWNLOADING -> R.string.step_downloading
    DownloadStep.PROCESSING -> R.string.step_processing
    DownloadStep.IMPORTING -> R.string.step_importing
}
