package com.eren.muzik.library

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.eren.muzik.MuzikApp
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** Şarjdayken kalan şarkıları ölçer. Android bir işe en çok on dakika verir; bitmezse az sonra sürer. */
class SoundScanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as MuzikApp).container
        return if (withTimeoutOrNull(TURN_MS) { container.soundScan.measureAll(); container.soundScan.measureSounds() } == null) Result.retry() else Result.success()
    }

    companion object {
        private const val TURN_MS = 9 * 60_000L

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "ses-olcumu", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SoundScanWorker>(1, TimeUnit.DAYS).setConstraints(Constraints.Builder().setRequiresCharging(true).build()).build(),
            )
        }
    }
}
