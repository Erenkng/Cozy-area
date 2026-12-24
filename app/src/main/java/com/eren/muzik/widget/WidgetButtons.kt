package com.eren.muzik.widget

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.DailyMixes
import com.eren.muzik.player.PlayContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

/** Widget düğmeleri. Uygulama kapalıyken de çalışır: sıra diskten gelir, oynatma servisi açılır. */
class WidgetButtons : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as MuzikApp).container
        val player = container.playerConnection
        val done = goAsync()
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                suspend fun all() = container.libraryRepo.songs("").first().filter { !it.online && !it.missing }
                when (intent.action) {
                    TOGGLE -> player.togglePlay()
                    NEXT -> player.next()
                    PREVIOUS -> player.previous()
                    LIKE -> container.playbackQueue.restore().current?.let { container.libraryRepo.toggleLiked(it.songId) }
                    LIKED -> container.collectionRepo.songs(CollectionType.LIKED, "").first().map { it.id }.takeIf { it.isNotEmpty() }
                        ?.let { player.shuffleAll(it, PlayContext(CollectionType.LIKED.dbName)) }
                    ALL -> all().map { it.id }.takeIf { it.isNotEmpty() }?.let { player.shuffleAll(it, PlayContext("all")) }
                    DAILY -> {
                        val songs = all()
                        val mix = withContext(Dispatchers.Default) {
                            DailyMixes.of(songs, container.queueRepo.plays().first(), container.clock.wallMs(), ZoneId.systemDefault()).firstOrNull()
                        }
                        if (mix != null) player.playInOrder(mix.songs.map { it.id }, PlayContext("mix", mix.id))
                        else if (songs.isNotEmpty()) player.shuffleAll(songs.map { it.id }, PlayContext("all"))
                    }
                }
                // Bağlantı kurulup komut işlensin; süreç bu sırada kapatılmasın.
                delay(3_000)
                if (!container.screenOpen) player.release()
            } finally {
                done.finish()
            }
        }
    }

    companion object {
        const val TOGGLE = "com.eren.muzik.widget.TOGGLE"
        const val NEXT = "com.eren.muzik.widget.NEXT"
        const val PREVIOUS = "com.eren.muzik.widget.PREVIOUS"
        const val LIKE = "com.eren.muzik.widget.LIKE"
        const val DAILY = "com.eren.muzik.widget.DAILY"
        const val LIKED = "com.eren.muzik.widget.LIKED"
        const val ALL = "com.eren.muzik.widget.ALL"

        internal fun intent(context: Context, action: String): PendingIntent =
            PendingIntent.getBroadcast(context, 0, Intent(context, WidgetButtons::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)
    }
}
