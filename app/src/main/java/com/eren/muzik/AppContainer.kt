package com.eren.muzik

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.room.Room
import com.eren.muzik.core.Clock
import com.eren.muzik.data.CollectionRepo
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.QueueRepo
import com.eren.muzik.data.db.MuzikDatabase
import com.eren.muzik.download.AndroidYtDlpRunner
import com.eren.muzik.download.MeasurementLog
import com.eren.muzik.download.RunJournal
import com.eren.muzik.download.YtDlpRunner
import com.eren.muzik.library.CoverStore
import com.eren.muzik.library.LibraryScanner
import com.eren.muzik.library.MediaStoreAudioSource
import com.eren.muzik.player.MediaItems
import com.eren.muzik.player.PlaybackQueue
import com.eren.muzik.player.PlayerConnection
import com.eren.muzik.player.SleepTimer
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.eren.muzik.settings.SettingsStore
import java.io.File

/** Elle bağımlılık enjeksiyonu. */
class AppContainer(context: Context) {
    val clock: Clock = object : Clock {
        override fun elapsedMs() = SystemClock.elapsedRealtime()
        override fun wallMs() = System.currentTimeMillis()
    }

    private val database by lazy { Room.databaseBuilder(context, MuzikDatabase::class.java, "muzik.db").build() }
    val libraryRepo by lazy { LibraryRepo(database.songDao()) }
    val collectionRepo by lazy { CollectionRepo(database.collectionDao(), clock) }
    val sleepTimer = SleepTimer(clock)
    val settings = SettingsStore(context)
    val coverStore = CoverStore(context)
    val libraryScanner by lazy {
        LibraryScanner(MediaStoreAudioSource(context.contentResolver), libraryRepo, coverStore)
    }

    /** Ekranlardan ve servisten uzun yaşayan işler. */
    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, error -> Log.e("Uygulama", "Beklenmeyen hata", error) },
    )
    private val queueRepo by lazy { QueueRepo(database.playbackDao(), clock) }
    val playbackQueue by lazy { PlaybackQueue(queueRepo, appScope) }
    val mediaItems by lazy { MediaItems(libraryRepo, coverStore) }
    val playerConnection by lazy { PlayerConnection(context, libraryRepo, playbackQueue, mediaItems, appScope) }

    val ytDlpRunner: YtDlpRunner by lazy { AndroidYtDlpRunner(context) }
    val measurementLog = MeasurementLog(File(context.filesDir, "olcum/olcumler.csv"))
    val runJournal = RunJournal(File(context.filesDir, "olcum/gunluk.txt"))
}
