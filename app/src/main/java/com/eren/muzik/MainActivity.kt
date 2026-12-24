package com.eren.muzik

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        // Sistemin logosu tam altındaki açılış animasyonuna atlamadan geçsin.
        splashScreen.setOnExitAnimationListener { it.remove() }
        if (savedInstanceState == null) readShared(intent)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { container.keepArtistsFresh() }
        }
        val covers = container.coverStore
        setContent {
            MuzikTheme {
                CompositionLocalProvider(LocalCovers provides CoverFiles(covers::small, covers::large)) {
                    val library: LibraryViewModel = viewModel()
                    val songs by library.songs.collectAsStateWithLifecycle()
                    val welcomed by container.settings.welcomed.collectAsStateWithLifecycle(null)
                    Intro(ready = welcomed == false || (welcomed == true && songs != null)) { Root(welcomed) }
                }
            }
        }
    }

    @Composable
    private fun Root(welcomed: Boolean?) {
        var openKey by rememberSaveable { mutableStateOf(false) }
        val shared by sharedText.collectAsStateWithLifecycle()
        fun setWelcomed(value: Boolean) {
            lifecycleScope.launch { container.settings.setWelcomed(value) }
        }
        Crossfade(welcomed, animationSpec = tween(350), label = "karşılama") { seen ->
            when {
                seen == null -> Unit
                !seen -> WelcomeScreen(onDone = { openKey = it; setWelcomed(true) })
                else -> AppScreen(
                    openKey, shared,
                    onSharedTextRead = { sharedText.value = null },
                    onWelcome = { openKey = false; setWelcomed(false) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readShared(intent)
    }

    private fun readShared(intent: Intent) {
        // Son uygulamalardan dönünce Android eski paylaşımı yeniden verir; o sayılmaz.
        if (intent.action != Intent.ACTION_SEND || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        // Bağlantı birkaç yüz harftir; uzun metin taranmaz.
        sharedText.value = intent.getStringExtra(Intent.EXTRA_TEXT)?.take(2_000)
    }

    override fun onStart() {
        super.onStart()
        container.playerConnection.connect()
    }

    override fun onStop() {
        container.playerConnection.release()
        super.onStop()
    }
}
