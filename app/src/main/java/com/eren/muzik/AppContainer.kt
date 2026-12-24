package com.eren.muzik

import android.content.Context
import android.os.SystemClock
import androidx.room.Room
import com.eren.muzik.core.Clock
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.db.MuzikDatabase
import com.eren.muzik.download.AndroidYtDlpRunner
import com.eren.muzik.download.MeasurementLog
import com.eren.muzik.download.RunJournal
import com.eren.muzik.download.YtDlpRunner
import com.eren.muzik.library.CoverStore
import com.eren.muzik.library.LibraryScanner
import com.eren.muzik.library.MediaStoreAudioSource
import java.io.File

/** Elle bağımlılık enjeksiyonu. */
class AppContainer(context: Context) {
    val clock: Clock = object : Clock {
        override fun elapsedMs() = SystemClock.elapsedRealtime()
        override fun wallMs() = System.currentTimeMillis()
    }

    private val database by lazy { Room.databaseBuilder(context, MuzikDatabase::class.java, "muzik.db").build() }
    val libraryRepo by lazy { LibraryRepo(database.songDao()) }
    val coverStore = CoverStore(context)
    val libraryScanner by lazy {
        LibraryScanner(MediaStoreAudioSource(context.contentResolver), libraryRepo, coverStore)
    }

    val ytDlpRunner: YtDlpRunner by lazy { AndroidYtDlpRunner(context) }
    val measurementLog = MeasurementLog(File(context.filesDir, "olcum/olcumler.csv"))
    val runJournal = RunJournal(File(context.filesDir, "olcum/gunluk.txt"))
}
