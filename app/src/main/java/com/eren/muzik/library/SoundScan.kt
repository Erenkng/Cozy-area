package com.eren.muzik.library

import java.io.FileNotFoundException
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.db.SongDao
import com.eren.muzik.player.Loudness
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** Kitaplığın ses ölçümü (yükseklik, vuruşlar, giriş ve bitiş): sıradakiler hemen, gerisi şarjdayken ya da kullanıcı isteyince. */
class SoundScan(private val dao: SongDao, private val sound: SongSound, private val scope: CoroutineScope) {
    private val turn = Mutex()
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running
    val counts = dao.measuredCount()
    private var job: Job? = null

    /** Ölçülmemiş olanları ölçer; zaten ölçülene dokunmaz. */
    suspend fun measure(ids: List<Long>) = dao.unmeasured(ids).forEach { one(it.id, it.mediaUri) }

    /** Kalanların hepsi; yarıda kesilirse ölçülenler kalır. */
    suspend fun measureAll() {
        val away = HashSet<Long>()
        while (true) dao.unmeasured(BATCH + away.size).filter { it.id !in away }.ifEmpty { return }.forEach { if (!one(it.id, it.mediaUri)) away += it.id }
    }

    /** Dosyaya şimdi ulaşılamıyorsa false; sonra yeniden denenir. */
    private suspend fun one(id: Long, uri: String): Boolean = turn.withLock {
        // Beklerken başkası ölçmüş olabilir.
        if (dao.unmeasured(listOf(id)).isEmpty()) return@withLock true
        val found = try {
            sound.measure(uri) ?: SongMeasure(Loudness(Loudness.UNKNOWN, 0.0), null)
        } catch (_: FileNotFoundException) {
            return@withLock false
        }
        dao.setMeasure(id, found.loudness, found.shape)
        true
    }

    fun toggle() {
        if (job?.isActive == true) {
            job?.cancel()
            return
        }
        job = scope.launch {
            _running.value = true
            try {
                measureAll()
            } finally {
                _running.value = false
            }
        }
    }

    private companion object {
        const val BATCH = 20
    }
}

/** Şarjdayken kalan şarkıları ölçer. Android bir işe en çok on dakika verir; bitmezse az sonra sürer. */
class SoundScanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as MuzikApp).container
        return if (withTimeoutOrNull(TURN_MS) { container.soundScan.measureAll() } == null) Result.retry() else Result.success()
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
