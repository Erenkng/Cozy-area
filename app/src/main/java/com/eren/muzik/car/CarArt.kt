package com.eren.muzik.car

import androidx.core.content.ContextCompat
import androidx.core.graphics.withClip
import androidx.core.net.toUri
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import com.eren.muzik.R
import com.eren.muzik.library.CoverStore
import com.eren.muzik.radio.GenreColors
import com.eren.muzik.ui.theme.ReadableColor
import java.io.File
import java.io.IOException

/**
 * Araç ekranındaki kartların resimleri. Ekranı Android Auto çizer, uygulama yalnız resim verebilir; bu yüzden DJ, mix ve
 * tür kartları telefondaki kartların diliyle burada resme çizilir. Yazıyı araç resmin altına koyar, resimde yazı yoktur.
 * Dosyalar yalnız [READERS]'a, tek tek ve okumaya açılır.
 */
class CarArt(private val context: Context, private val covers: CoverStore) {
    private val dir = File(context.cacheDir, "oto")

    fun cover(key: String?): Uri? = key?.let { covers.large(it).takeIf(File::exists) ?: covers.small(it).takeIf(File::exists) }?.let(::share)

    /** Sekme simgesi; araç kendi rengine boyar. */
    fun icon(@DrawableRes id: Int): Uri = "android.resource://${context.packageName}/$id".toUri()

    fun genre(index: Int): Uri? = tile("tur-$index") { canvas ->
        val (ground, one, two) = GenreColors.of(index)
        canvas.drawColor(ground.toInt())
        val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
        canvas.drawCircle(SIZE * 0.38f, SIZE * 0.56f, SIZE * 0.29f, disc.apply { color = one.toInt() })
        canvas.drawCircle(SIZE * 0.64f, SIZE * 0.44f, SIZE * 0.29f, disc.apply { color = two.toInt() })
    }

    /** DJ'in ufku: üstte kapağın ışığı, aşağıda gece. */
    fun dj(color: Int?): Uri? = action("dj", color, R.drawable.ic_headphones)

    fun action(name: String, color: Int?, @DrawableRes icon: Int): Uri? {
        val base = ReadableColor.vivid(color ?: IDLE)
        return tile("$name-${Integer.toHexString(base)}") { canvas ->
            canvas.drawColor(NIGHT)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(0f, 0f, 0f, SIZE.toFloat(), intArrayOf(ReadableColor.mix(base, WHITE, 0.10), base, ReadableColor.mix(base, NIGHT, 0.82)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            canvas.drawPaint(paint)
            paint.shader = RadialGradient(SIZE * 0.22f, SIZE * 0.10f, SIZE * 0.75f, ReadableColor.mix(base, WHITE, 0.42), ReadableColor.mix(base, WHITE, 0.42) and 0xFFFFFF, Shader.TileMode.CLAMP)
            canvas.drawPaint(paint)
            glyph(canvas, icon, WHITE, 0.40f)
        }
    }

    fun liked(): Uri? = tile("begendiklerim") { canvas ->
        canvas.drawColor(CREAM)
        glyph(canvas, R.drawable.ic_heart_filled, NIGHT, 0.42f)
    }

    fun plain(name: String, @DrawableRes icon: Int): Uri? = tile("duz-$name") { canvas ->
        canvas.drawColor(SLATE)
        glyph(canvas, icon, WHITE, 0.38f)
    }

    /** Üst üste üç kapak, zemini ilkinin renginde; ana ekrandaki karışım kartının aynısı. */
    fun stack(songs: List<Pair<String, Int?>>): Uri? {
        val shown = songs.distinctBy { it.first }.take(3)
        if (shown.isEmpty()) return null
        return tile("deste-" + shown.joinToString("-") { it.first.take(12) }) { canvas ->
            val first = ReadableColor.vivid(shown[0].second ?: IDLE)
            val last = ReadableColor.vivid(shown.last().second ?: IDLE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), first, ReadableColor.mix(last, NIGHT, 0.35), Shader.TileMode.CLAMP)
            canvas.drawPaint(paint)
            shown.indices.reversed().forEach { i ->
                val side = SIZE * (0.62f - 0.09f * i)
                val left = SIZE * (0.09f + 0.19f * i)
                picture(canvas, shown[i].first, RectF(left, (SIZE - side) / 2, left + side, (SIZE + side) / 2), SIZE * 0.075f)
            }
        }
    }

    /** Listenin kapağı: dört ayrı kapağı varsa dörtlü, yoksa tek. */
    fun collage(keys: List<String>): Uri? {
        val shown = keys.distinct().take(4)
        if (shown.size < 4) return cover(shown.firstOrNull())
        return tile("dortlu-" + shown.joinToString("-") { it.take(12) }) { canvas ->
            val half = SIZE / 2f
            shown.forEachIndexed { i, key -> RectF(0f, 0f, half, half).let { it.offset(half * (i % 2), half * (i / 2)); picture(canvas, key, it, 0f) } }
        }
    }

    private fun picture(canvas: Canvas, key: String, at: RectF, corner: Float) {
        val bitmap = BitmapFactory.decodeFile((covers.large(key).takeIf(File::exists) ?: covers.small(key)).path) ?: return
        canvas.withClip(Path().apply { addRoundRect(at, corner, corner, Path.Direction.CW) }) { drawBitmap(bitmap, null, at, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }
        bitmap.recycle()
    }

    private fun glyph(canvas: Canvas, @DrawableRes icon: Int, color: Int, part: Float) {
        val side = (SIZE * part).toInt()
        val from = (SIZE - side) / 2
        checkNotNull(ContextCompat.getDrawable(context, icon)).mutate().apply {
            setTint(color)
            setBounds(from, from, from + side, from + side)
        }.draw(canvas)
    }

    private fun tile(name: String, draw: (Canvas) -> Unit): Uri? {
        val file = File(dir, "$name.png")
        if (!file.exists()) {
            val bitmap = createBitmap(SIZE, SIZE)
            draw(Canvas(bitmap))
            try {
                dir.mkdirs()
                // Yarım yazılmış dosya okunmasın.
                val part = File(dir, "$name.${System.nanoTime()}")
                part.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                part.renameTo(file)
            } catch (_: IOException) {
                return null
            }
        }
        return share(file)
    }

    private fun share(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file).also { uri ->
        READERS.forEach { context.grantUriPermission(it, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    companion object {
        /** Android Auto ve araca gömülü Android'in medya ekranı. */
        val READERS = listOf("com.google.android.projection.gearhead", "com.android.car.media", "com.google.android.carassistant")
        private const val SIZE = 512
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val NIGHT = 0xFF121214.toInt()
        private const val CREAM = 0xFFF4F0E6.toInt()
        private const val SLATE = 0xFF2E2E33.toInt()
        private const val IDLE = 0xFFFF7A1F.toInt()
    }
}
