package com.eren.muzik

import com.eren.muzik.library.SoundScanWorker
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ComposeUiFlags
import com.eren.muzik.update.UpdateWorker
import android.app.Application
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import com.eren.muzik.youtube.CacheCleanupWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MuzikApp : Application(), SingletonImageLoader.Factory, Configuration.Provider {
    lateinit var container: AppContainer
        private set

    /** Yüklenen kapak kendi renginin üstünde 150 ms'de belirir; bellekteyse hemen gelir [M17]. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context).crossfade(150).build()

    /** WorkManager açılışta değil, ilk gerektiğinde kurulur (manifest başlatıcısını kaldırır). */
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().build()

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) container.rest()
    }

    override fun onCreate() {
        super.onCreate()
        // Katlanma açısı ekranda okunsun.
        @OptIn(ExperimentalComposeUiApi::class)
        ComposeUiFlags.isMediaQueryIntegrationEnabled = true
        container = AppContainer(this)
        // Açılışı bekletmesin.
        CoroutineScope(Dispatchers.Default).launch {
            CacheCleanupWorker.schedule(this@MuzikApp)
            UpdateWorker.schedule(this@MuzikApp)
            SoundScanWorker.schedule(this@MuzikApp)
            container.resumeDownloads()
        }
    }
}
