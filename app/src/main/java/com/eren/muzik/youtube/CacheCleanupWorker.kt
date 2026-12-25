package com.eren.muzik.youtube

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.eren.muzik.MuzikApp
import java.util.concurrent.TimeUnit

/** Günde bir kez 30 günü geçen arama sonuçlarını ve çevrimiçi şarkı satırlarını siler; uygulama hiç açılmasa da. */
class CacheCleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as MuzikApp).container
        container.youTubeRepo.deleteOldCache()
        container.libraryRepo.deleteOldOnline(container.clock.wallMs())
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "arama-onbellegi", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<CacheCleanupWorker>(1, TimeUnit.DAYS).build(),
            )
        }
    }
}
