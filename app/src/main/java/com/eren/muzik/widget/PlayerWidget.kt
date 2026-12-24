package com.eren.muzik.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import androidx.core.graphics.scale
import com.eren.muzik.MainActivity
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "Şimdi çalan": kare, şerit, geniş ve büyük biçimlerden boyuna uyanı ana ekran kendisi seçer. */
class PlayerWidget : AppWidgetProvider() {
    /** Yeni eklenince ya da telefon açılınca; çalarken [show] servisten çağrılır. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val container = (context.applicationContext as MuzikApp).container
        val done = goAsync()
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                val song = container.playbackQueue.restore().current?.let { container.libraryRepo.song(it.songId).first() }
                show(context, song, container.playing.value)
            } finally {
                done.finish()
            }
        }
    }

    companion object {
        private const val FULL = 700

        suspend fun show(context: Context, song: PlayableSong?, playing: Boolean) {
            val manager = AppWidgetManager.getInstance(context)
            val name = ComponentName(context, PlayerWidget::class.java)
            if (manager.getAppWidgetIds(name).isEmpty()) return
            val covers = (context.applicationContext as MuzikApp).container.coverStore
            val small: Bitmap?
            val large: Bitmap?
            withContext(Dispatchers.IO) {
                small = song?.coverKey?.let { BitmapFactory.decodeFile(covers.small(it).path) }
                large = song?.coverKey?.let { BitmapFactory.decodeFile(covers.large(it).path) }?.let { image ->
                    // Widget'a verilen resimlerin toplamı sınırlı.
                    if (image.width <= FULL) image else image.scale(FULL, FULL * image.height / image.width)
                }
            }
            fun views(@LayoutRes layout: Int, cover: Bitmap?) = RemoteViews(context.packageName, layout).apply {
                setTextViewText(R.id.title, song?.title ?: context.getString(R.string.app_name))
                setTextViewText(R.id.artist, if (song == null) context.getString(R.string.widget_empty) else song.artist ?: context.getString(R.string.unknown_artist))
                val color = song?.coverColor?.let(ReadableColor::background) ?: 0xFF26262A.toInt()
                setColorStateList(android.R.id.background, "setBackgroundTintList", ColorStateList.valueOf(color))
                if (cover != null) setImageViewBitmap(R.id.cover, cover) else setImageViewResource(R.id.cover, R.drawable.ic_launcher_foreground)
                setImageViewResource(R.id.play, if (playing) R.drawable.ic_pause else R.drawable.ic_play)
                setContentDescription(R.id.play, context.getString(if (playing) R.string.pause else R.string.play))
                setOnClickPendingIntent(android.R.id.background, open(context))
                setOnClickPendingIntent(R.id.play, WidgetButtons.intent(context, WidgetButtons.TOGGLE))
                if (layout != R.layout.widget_square) setOnClickPendingIntent(R.id.next, WidgetButtons.intent(context, WidgetButtons.NEXT))
                if (layout == R.layout.widget_wide || layout == R.layout.widget_large) {
                    setOnClickPendingIntent(R.id.previous, WidgetButtons.intent(context, WidgetButtons.PREVIOUS))
                    setOnClickPendingIntent(R.id.like, WidgetButtons.intent(context, WidgetButtons.LIKE))
                    setImageViewResource(R.id.like, if (song?.liked == true) R.drawable.ic_heart_filled else R.drawable.ic_heart)
                    setContentDescription(R.id.like, context.getString(if (song?.liked == true) R.string.unlike else R.string.like))
                    setViewVisibility(R.id.like, if (song == null) View.INVISIBLE else View.VISIBLE)
                }
            }
            val shapes = mapOf(
                SizeF(110f, 110f) to views(R.layout.widget_square, small),
                SizeF(180f, 50f) to views(R.layout.widget_strip, small),
                SizeF(300f, 130f) to views(R.layout.widget_wide, small),
                SizeF(250f, 230f) to views(R.layout.widget_large, large),
            )
            manager.updateAppWidget(name, RemoteViews(shapes))
        }

        internal fun open(context: Context): PendingIntent =
            PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    }
}

/** "Hızlı çal": uygulamayı açmadan günün karışımı, beğenilenler ya da hepsi karışık. */
class QuickWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_quick).apply {
            setOnClickPendingIntent(R.id.daily, WidgetButtons.intent(context, WidgetButtons.DAILY))
            setOnClickPendingIntent(R.id.liked, WidgetButtons.intent(context, WidgetButtons.LIKED))
            setOnClickPendingIntent(R.id.all, WidgetButtons.intent(context, WidgetButtons.ALL))
        }
        manager.updateAppWidget(ids, views)
    }
}
