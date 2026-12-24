package com.eren.muzik

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade

class MuzikApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    /** Yüklenen kapak kendi renginin üstünde 150 ms'de belirir; bellekteyse hemen gelir [M17]. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context).crossfade(150).build()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
