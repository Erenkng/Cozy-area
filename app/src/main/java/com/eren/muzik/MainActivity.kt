package com.eren.muzik

import androidx.compose.material3.dynamicDarkColorScheme
import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.transfer.SpotifyAccount
import com.eren.muzik.ui.player.TimeLook
import com.eren.muzik.ui.player.LocalTimeLook
import com.eren.muzik.ui.motion.Power
import com.eren.muzik.quick.QuickAsk
import com.eren.muzik.ui.FrameWatch
import android.provider.MediaStore
import android.app.SearchManager
import androidx.compose.runtime.remember
import com.eren.muzik.ui.onboarding.NewsScreen
import com.eren.muzik.ui.onboarding.News
import com.eren.muzik.data.SongListItem
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import androidx.core.content.IntentCompat
import android.nfc.Tag
import android.nfc.NfcAdapter
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.ui.AppScreen
import com.eren.muzik.ui.components.CoverFiles
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.library.LibraryViewModel
import com.eren.muzik.ui.onboarding.Intro
import com.eren.muzik.ui.onboarding.WelcomeScreen
import com.eren.muzik.ui.theme.MuzikTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val container get() = (application as MuzikApp).container
    private val sharedText = MutableStateFlow<String?>(null)

    private val frames by lazy { FrameWatch(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        // Sistemin logosu tam altındaki açılış animasyonuna atlamadan geçsin.
        splashScreen.setOnExitAnimationListener { view ->
            // Plak durmadan kaldırma.
            val start = view.iconAnimationStart
            val length = view.iconAnimationDuration
            val left = if (start == null || length == null) 0 else Duration.between(Instant.now(), start.plus(length)).toMillis().coerceIn(0, 900)
            view.postDelayed({ view.remove(); splashGone.value = true }, left)
        }
        if (savedInstanceState == null) holdSplash()
        if (savedInstanceState == null) readShared(intent)
        // Açılış ekranı kalkmadan bilinir; renkler duvar kâğıdından gelir, o değişince sistem ekranı yeniden kurar.
        lifecycleScope.launch { container.settings.theme.collect { Skin.wear(it, dynamicDarkColorScheme(this@MainActivity)) } }
        lifecycleScope.launch { container.settings.effects.collect { frames.mode = it } }
        lifecycleScope.launch {
            container.power.collect { saver ->
                Power.saver = saver
                window.attributes = window.attributes.apply { preferredRefreshRate = saver.frames.toFloat() }
            }
        }
        lifecycleScope.launch { frames.report.collect { container.frames.value = it } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { container.keepFresh() }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { container.findUpdate() }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { container.keepEngineWarm() }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { container.keepLyricsFiles() }
        }
        // Yakındaki arkadaşı yalnız ekrandayken arar.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                combine(container.settings.nearFriends, container.settings.welcomed) { on, welcomed -> on && welcomed }.distinctUntilChanged().collectLatest { on -> if (on) container.nearFriends.run() }
            }
        }
        // Yanına gelen telefonu yalnız ekrandayken dinler.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                combine(container.settings.nearShare, container.settings.welcomed) { on, welcomed -> on && welcomed }.distinctUntilChanged().collectLatest { on ->
                    if (!on) return@collectLatest
                    try {
                        while (true) {
                            // NFC sonradan açılmış olabilir.
                            container.shareRadar.start(this@MainActivity)
                            delay(2_000)
                        }
                    } finally {
                        container.shareRadar.stop(this@MainActivity)
                    }
                }
            }
        }
        val covers = container.coverStore
        setContent {
            MuzikTheme {
                val library: LibraryViewModel = viewModel()
                val totalTime by library.totalTime.collectAsStateWithLifecycle()
                CompositionLocalProvider(LocalCovers provides CoverFiles(covers::small, covers::large), LocalTimeLook provides TimeLook(totalTime, library::toggleTotalTime)) {
                    val songs by library.songs.collectAsStateWithLifecycle()
                    val welcomed by container.settings.welcomed.collectAsStateWithLifecycle(null)
                    val newsSeen by container.settings.newsSeen.collectAsStateWithLifecycle(null)
                    val gone by splashGone.collectAsStateWithLifecycle()
                    LaunchedEffect(welcomed, songs != null) {
                        if (welcomed == null || welcomed == true && songs == null) return@LaunchedEffect
                        // Liste kurulsun, sonra perde açılsın.
                        repeat(4) { withFrameMillis {} }
                        ready = true
                        // Sistem logosu gösterilmediyse (yeniden açılış) bekletme.
                        delay(1_200)
                        splashGone.value = true
                    }
                    Intro(released = gone) {
                        // Yeni kapaklar yenilik ekranındaki örneklerde görünür.
                        val covers = remember(songs) { songs?.songs.orEmpty().filter { it.coverKey != null }.distinctBy { it.coverKey }.take(6) }
                        Root(welcomed, newsSeen, covers)
                    }
                }
            }
        }
    }

    private enum class Stage { WAIT, WELCOME, NEWS, APP }

    private val splashGone = MutableStateFlow(false)
    private var ready = false

    /** Uygulama kurulana dek ilk kareyi çizme; bu sırada sistemin logosu oynar. En çok 1,8 saniye. */
    private fun holdSplash() {
        val until = SystemClock.uptimeMillis() + 1_800
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!ready && SystemClock.uptimeMillis() < until) return false
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }

    @Composable
    private fun Root(welcomed: Boolean?, newsSeen: Int?, covers: List<SongListItem>) {
        val shared by sharedText.collectAsStateWithLifecycle()
        fun setWelcomed(value: Boolean) {
            lifecycleScope.launch { container.settings.setWelcomed(value) }
        }
        // İlk kurulumda karşılamanın arkasından, güncellemede açılışta: görülmemiş yenilikler bir kez.
        val stage = if (welcomed == null || newsSeen == null) Stage.WAIT else if (!welcomed) Stage.WELCOME else if (newsSeen < News.latest) Stage.NEWS else Stage.APP
        Crossfade(stage, animationSpec = tween(if (stage == Stage.WAIT) 0 else 350), label = "karşılama") { shown ->
            when (shown) {
                Stage.WAIT -> Unit
                Stage.WELCOME -> WelcomeScreen(onDone = { setWelcomed(true) })
                Stage.NEWS -> {
                    // Kapanırken boşalmasın diye açıldığı andaki liste kalır.
                    val news = remember { News.after(newsSeen ?: 0) }
                    NewsScreen(news, covers) { lifecycleScope.launch { container.settings.setNewsSeen(News.latest) } }
                }
                Stage.APP -> AppScreen(
                    shared,
                    onSharedTextRead = { sharedText.value = null },
                    onWelcome = {
                        lifecycleScope.launch {
                            container.settings.setNewsSeen(0)
                            container.settings.setWelcomed(false)
                        }
                    },
                    onNews = { lifecycleScope.launch { container.settings.setNewsSeen(0) } },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        IntentCompat.getParcelableExtra(intent, NfcAdapter.EXTRA_TAG, Tag::class.java)?.let { return container.shareRadar.found(it) }
        readShared(intent)
    }

    private fun readShared(intent: Intent) {
        // Son uygulamalardan dönünce Android eski isteği yeniden verir; o sayılmaz.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        QuickAsk.of(intent.action)?.let { container.quickAsk.value = it }
        // Sistem duvar kâğıdının ayarlarını eylemsiz açar.
        if (intent.component?.className?.endsWith(".WallpaperSettings") == true) container.quickAsk.value = QuickAsk.WALL
        if (intent.action == MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) container.playerConnection.ask(intent.getStringExtra(SearchManager.QUERY).orEmpty())
        if (intent.action == Intent.ACTION_VIEW) intent.dataString?.takeIf { it.startsWith(SpotifyAccount.REDIRECT) }?.let { container.spotifyAnswer.value = it }
        if (intent.action != Intent.ACTION_SEND) return
        // Bağlantı birkaç yüz harftir; uzun metin taranmaz.
        sharedText.value = intent.getStringExtra(Intent.EXTRA_TEXT)?.take(2_000)
    }

    override fun onStart() {
        super.onStart()
        frames.start()
        container.screenOpen = true
        container.pcLink.onScreen.value = true
        container.resumeUpdate()
        container.playerConnection.connect()
    }

    override fun onPause() {
        // Ekran henüz öndeyken bırakılmalı.
        container.shareRadar.stop(this)
        super.onPause()
    }

    override fun onStop() {
        frames.stop()
        container.screenOpen = false
        container.pcLink.onScreen.value = false
        container.playerConnection.release()
        super.onStop()
    }
}
