package com.eren.muzik

import android.content.Context
import android.os.SystemClock
import com.eren.muzik.core.Clock
import com.eren.muzik.download.AndroidYtDlpRunner
import com.eren.muzik.download.MeasurementLog
import com.eren.muzik.download.RunJournal
import com.eren.muzik.download.YtDlpRunner
import java.io.File

/** Elle bağımlılık enjeksiyonu. */
class AppContainer(context: Context) {
    val clock: Clock = object : Clock {
        override fun elapsedMs() = SystemClock.elapsedRealtime()
        override fun wallMs() = System.currentTimeMillis()
    }
    val ytDlpRunner: YtDlpRunner = AndroidYtDlpRunner(context)
    val measurementLog = MeasurementLog(File(context.filesDir, "olcum/olcumler.csv"))
    val runJournal = RunJournal(File(context.filesDir, "olcum/gunluk.txt"))
}
