package com.eren.muzik.quick

import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.eren.muzik.MainActivity
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.player.DJ
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Hızlı ayarlardaki düğme. Panel açıkken durumunu izler. */
abstract class QuickTile(private val ask: QuickAsk) : TileService() {
    protected val container get() = (application as MuzikApp).container
    private var watching: Job? = null

    /** Açık mı? Yanıp sönmeyi bu belirler. */
    protected abstract suspend fun watch(show: (on: Boolean, detail: String?) -> Unit)

    override fun onStartListening() {
        watching?.cancel()
        watching = CoroutineScope(Dispatchers.Main.immediate).launch {
            watch { on, detail ->
                qsTile?.run {
                    state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                    subtitle = detail
                    updateTile()
                }
            }
        }
    }

    override fun onStopListening() {
        watching?.cancel()
        watching = null
    }

    override fun onClick() = open()

    /** Android arka plandan ses başlatmaya izin vermez; ekran açılır, iş orada başlar. */
    protected fun open() {
        val open = PendingIntent.getActivity(this, ask.ordinal, Intent(this, MainActivity::class.java).setAction(ask.action), PendingIntent.FLAG_IMMUTABLE)
        startActivityAndCollapse(open)
    }
}

/** DJ'i başlatır; DJ çalıyorsa duraklatır, durmuşsa sürdürür. */
class DjTile : QuickTile(QuickAsk.DJ) {
    override suspend fun watch(show: (Boolean, String?) -> Unit) = combine(container.playing, container.playbackQueue.state) { playing, queue -> playing && queue.context == DJ }
        .collect { on -> show(on, getString(if (on) R.string.tile_playing else R.string.tile_dj_start)) }

    override fun onClick() {
        // Çalarken servis zaten ayaktadır; durdurmak için ekran açılmaz.
        if (container.playing.value && container.playbackQueue.state.value.context == DJ) container.playerConnection.togglePlay() else open()
    }
}

class TogetherTile : QuickTile(QuickAsk.TOGETHER) {
    override suspend fun watch(show: (Boolean, String?) -> Unit) = container.together.state.collect { now -> show(now != null, now?.peer?.name ?: getString(R.string.tile_together_start)) }
}

/** Android düğmeyi panele eklemeyi kullanıcıya sorar. */
fun askForTile(context: Context, tile: Class<out QuickTile>, label: Int, icon: Int, onAnswer: (added: Boolean) -> Unit) {
    context.getSystemService(StatusBarManager::class.java).requestAddTileService(
        ComponentName(context, tile), context.getString(label), Icon.createWithResource(context, icon), context.mainExecutor,
    ) { answer -> if (answer == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || answer == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) onAnswer(true) else onAnswer(false) }
}
