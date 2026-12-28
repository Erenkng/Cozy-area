package com.eren.muzik.ui.wallpaper

import android.animation.ValueAnimator
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.eren.muzik.MuzikApp
import com.eren.muzik.ui.motion.Effects
import com.eren.muzik.ui.motion.EffectsLevel
import com.eren.muzik.widget.WidgetButtons
import com.eren.muzik.settings.EffectsMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.pow

/**
 * Canlı duvar kâğıdı. Yalnız görünürken çizer; müzik durunca akış yavaşlayıp durur ve yeni kare çizilmez. Çizim kendi iş
 * parçacığındadır, uygulamanın ekranını bekletmez.
 */
class WallService : WallpaperService() {
    override fun onCreateEngine(): Engine = WallEngine()

    private inner class WallEngine : Engine() {
        private val container = (application as MuzikApp).container
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val thread = HandlerThread("duvar").apply { start() }
        private val pen = Handler(thread.looper)
        private val power = getSystemService(PowerManager::class.java)

        // Bundan sonrası yalnız çizen iş parçacığında.
        private val scene = WallScene(WallFeed.PLAIN)
        private val painter = WallPainter()
        private var tuning: WallTuning? = null
        private var cover: Bitmap? = null
        private var beatPercent = 25
        private var lightEffects = false
        private var width = 0
        private var height = 0
        private var slide = 0.5f
        private var ready = false
        private var visible = false
        private var measuring = false
        private var lastAt = 0L
        private var drawnOnce = false
        private val taps = DoubleTap()

        private val frame = Runnable { tick() }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setOffsetNotificationsEnabled(true)
            scope.launch { container.settings.wall.collect { on { tuning = it; wake() } } }
            scope.launch { container.settings.beatPercent.collect { on { beatPercent = it } } }
            scope.launch { container.settings.effects.collect { on { lightEffects = it == EffectsMode.LIGHT } } }
            scope.launch { container.playing.collect { on { wake() } } }
            scope.launch { container.power.collect { on { wake() } } }
            scope.launch {
                WallFeed.songs(container).collect { song ->
                    on {
                        cover = song.cover
                        // İlk renkler ve görünmezken değişen şarkı geçişsiz gelir.
                        scene.recolor(song.colors, soft = drawnOnce && visible && moves())
                        wake()
                    }
                }
            }
        }

        private fun on(action: () -> Unit) { pen.post(action) }

        private fun moves() = ValueAnimator.areAnimatorsEnabled() && !power.isPowerSaveMode && container.power.value.flows

        private fun wake() {
            pen.removeCallbacks(frame)
            if (visible && ready) pen.post(frame)
        }

        private fun measure(on: Boolean) {
            if (on == measuring) return
            measuring = on
            if (on) container.beatMeter.use() else container.beatMeter.release()
        }

        private fun tick() {
            val tuning = tuning
            if (!visible || !ready || tuning == null) return measure(false)
            val playing = container.playing.value
            val saver = container.power.value
            val moves = moves()
            measure(playing && moves && saver.beats && beatPercent > 0)
            val now = SystemClock.elapsedRealtime()
            val beat = if (measuring) container.beatMeter.pulse(now) * (beatPercent / 100f).pow(0.6f) else 0f
            scene.step((now - lastAt) / 1_000f, WallPace.flow(playing, tuning.always, moves), beat)
            lastAt = now
            val light = lightEffects || saver.lightness >= 2 || Effects.level == EffectsLevel.LIGHT
            paint(tuning, light, black = saver.black)
            if (scene.still && !(playing && moves)) return
            pen.removeCallbacks(frame)
            pen.postDelayed(frame, (WallPace.gapMs(playing, light) - (SystemClock.elapsedRealtime() - now)).coerceAtLeast(4))
        }

        private fun paint(tuning: WallTuning, light: Boolean, black: Boolean) {
            val holder = surfaceHolder
            // Yüzey bu arada kapanmış olabilir.
            val canvas = try { holder.lockHardwareCanvas() } catch (_: IllegalStateException) { null } catch (_: IllegalArgumentException) { null } ?: return
            try {
                if (black) canvas.drawColor(Color.BLACK) else painter.draw(canvas, width, height, scene, tuning, cover, slide, coarse = light)
                drawnOnce = true
            } finally {
                try { holder.unlockCanvasAndPost(canvas) } catch (_: IllegalStateException) { ready = false }
            }
        }

        override fun onVisibilityChanged(shown: Boolean) = on {
            visible = shown
            lastAt = SystemClock.elapsedRealtime()
            if (shown) wake() else {
                pen.removeCallbacks(frame)
                measure(false)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, wide: Int, high: Int) {
            super.onSurfaceChanged(holder, format, wide, high)
            on { width = wide; height = high; ready = true; wake() }
        }

        /** Yüzey dönüşte kapanır: süren çizim bitmeden dönülmez. */
        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            val done = java.util.concurrent.CountDownLatch(1)
            pen.postAtFrontOfQueue { ready = false; pen.removeCallbacks(frame); measure(false); done.countDown() }
            done.await(500, java.util.concurrent.TimeUnit.MILLISECONDS)
            super.onSurfaceDestroyed(holder)
        }

        override fun onOffsetsChanged(x: Float, y: Float, stepX: Float, stepY: Float, pixelX: Int, pixelY: Int) = on {
            if (x == slide) return@on
            slide = x
            // Akmıyorsa bile sayfa kayarken yerini alsın.
            if (visible && ready && scene.still) wake()
        }

        override fun onCommand(action: String?, x: Int, y: Int, z: Int, extras: Bundle?, wantsResult: Boolean): Bundle? {
            if (action == WallpaperManager.COMMAND_TAP && !isPreview) on {
                val tuning = tuning ?: return@on
                if (moves()) scene.touch(x.toFloat(), y.toFloat())
                if (tuning.tapPlays && taps.hit(x.toFloat(), y.toFloat(), SystemClock.elapsedRealtime(), width * 0.12f)) {
                    // Widget'ın düğmesiyle aynı yol: servis kapalıysa açılır, bağlantı arkada kalmaz.
                    sendBroadcast(Intent(this@WallService, WidgetButtons::class.java).setAction(WidgetButtons.TOGGLE))
                }
                wake()
            }
            return null
        }

        /**
         * Hep aynı koyu renkler. Şarkının renkleri verilseydi sistem her şarkıda bütün uygulamaların temasını değiştirir,
         * açık ekranlar yeniden kurulurdu.
         */
        override fun onComputeColors(): WallpaperColors = WallpaperColors(Color.valueOf(WallFeed.PLAIN[0]), Color.valueOf(WallFeed.PLAIN[1]), Color.valueOf(WallFeed.PLAIN[2]))

        override fun onDestroy() {
            scope.cancel()
            pen.postAtFrontOfQueue { visible = false; pen.removeCallbacksAndMessages(null); measure(false); thread.quitSafely() }
            super.onDestroy()
        }
    }
}
