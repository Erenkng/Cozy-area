package com.eren.muzik.ui.player

import android.content.Context
import android.media.MediaRouter2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/** Sesin çıktığı yerin sistemdeki adı: telefon, kulaklık, hoparlör. Kulaklık takılınca kendiliğinden değişir. */
@Composable
fun rememberOutputName(): String? {
    val context = LocalContext.current
    val router = remember { MediaRouter2.getInstance(context) }
    var name by remember { mutableStateOf(router.outputName()) }
    DisposableEffect(router) {
        val callback = object : MediaRouter2.ControllerCallback() {
            override fun onControllerUpdated(controller: MediaRouter2.RoutingController) {
                name = router.outputName()
            }
        }
        router.registerControllerCallback(ContextCompat.getMainExecutor(context), callback)
        name = router.outputName()
        onDispose { router.unregisterControllerCallback(callback) }
    }
    return name
}

/** Android'in kendi "ses çıkışı" penceresi. */
fun openOutputSwitcher(context: Context) {
    MediaRouter2.getInstance(context).showSystemOutputSwitcher()
}

private fun MediaRouter2.outputName(): String? = systemController.selectedRoutes.firstOrNull()?.name?.toString()
