package com.eren.muzik

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.eren.muzik.ui.AppScreen
import com.eren.muzik.ui.components.CoverFiles
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.enginetest.EngineTestScreen
import com.eren.muzik.ui.theme.MuzikTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val container get() = (application as MuzikApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { container.keepArtistsFresh() }
        }
        val covers = container.coverStore
        setContent {
            MuzikTheme {
                CompositionLocalProvider(LocalCovers provides CoverFiles(covers::small, covers::large)) {
                    var engineTest by rememberSaveable { mutableStateOf(false) }
                    BackHandler(engineTest) { engineTest = false }
                    if (engineTest) EngineTestScreen() else AppScreen(onOpenEngineTest = { engineTest = true })
                }
            }
        }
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
