package com.eren.muzik.ui.wallpaper

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import com.eren.muzik.ui.player.LIQUID_GROUND
import com.eren.muzik.ui.player.eye

/** [WallScene]'i çizer: duvar kâğıdında ve ayar sayfasındaki önizlemede aynı. */
class WallPainter {
    private val shaders = HashMap<WallStyle, RuntimeShader>()
    private val paint = Paint()
    private val art = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val place = Matrix()
    private var picture: Bitmap? = null
    private var small: RenderNode? = null

    /**
     * [slide] ana ekranın kaçıncı sayfası, 0-1. [coarse] yarı boyda çizilip büyütülür. [cover] yalnız plakta.
     * [canvas] ekran kartında olmalı: gölgelendirici başka yerde çizilmez.
     */
    fun draw(canvas: Canvas, width: Int, height: Int, scene: WallScene, tuning: WallTuning, cover: Bitmap?, slide: Float = 0.5f, coarse: Boolean = false) {
        if (width < 1 || height < 1) return
        val shader = shaders.getOrPut(tuning.style) { RuntimeShader(source(tuning.style)) }
        // Sayfalar arasında zemin biraz kayar; plak ortasında kalır.
        val spare = if (tuning.style == WallStyle.RECORD) 0f else width * SPARE
        val wide = width + spare
        shader.setFloatUniform("size", wide, height.toFloat())
        shader.setFloatUniform("time", scene.time)
        shader.setFloatUniform("pulse", scene.pulse)
        shader.setFloatUniform("go", scene.go)
        shader.setFloatUniform("melts", 0f)
        shader.setFloatUniform("from", scene.fromX, scene.fromY * height / wide)
        shader.setFloatUniform("way", scene.way)
        for (i in 0..3) {
            eye(androidx.compose.ui.graphics.Color(scene.now[i])).let { shader.setFloatUniform("c$i", it[0], it[1], it[2]) }
            eye(androidx.compose.ui.graphics.Color(scene.before[i])).let { shader.setFloatUniform("o$i", it[0], it[1], it[2]) }
        }
        paint.shader = shader
        val left = -spare * slide.coerceIn(0f, 1f)
        if (coarse && canvas.isHardwareAccelerated) {
            val node = small ?: RenderNode("duvar").apply { setUseCompositingLayer(true, null) }.also { small = it }
            node.setPosition(0, 0, (wide / 2).toInt() + 1, height / 2 + 1)
            node.beginRecording().apply { scale(0.5f, 0.5f); drawRect(0f, 0f, wide, height.toFloat(), paint) }
            node.endRecording()
            canvas.save()
            canvas.translate(left, 0f)
            canvas.scale(2f, 2f)
            canvas.drawRenderNode(node)
            canvas.restore()
        } else {
            canvas.save()
            canvas.translate(left, 0f)
            canvas.drawRect(0f, 0f, wide, height.toFloat(), paint)
            canvas.restore()
        }
        if (tuning.style == WallStyle.RECORD) label(canvas, width, height, scene, cover)
        if (tuning.shade > 0) canvas.drawColor(Color.argb((tuning.shade * 1.9f).toInt().coerceAtMost(255), 0, 0, 0))
        ripples(canvas, width, scene)
    }

    /** Plağın ortasında dönen kapak. */
    private fun label(canvas: Canvas, width: Int, height: Int, scene: WallScene, cover: Bitmap?) {
        val x = width / 2f
        val y = height / 2f
        val r = width * 0.172f
        if (cover != null && !cover.isRecycled) {
            if (picture !== cover) {
                picture = cover
                art.shader = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            val scale = 2 * r / minOf(cover.width, cover.height)
            place.setTranslate(-cover.width / 2f, -cover.height / 2f)
            place.postScale(scale, scale)
            place.postRotate(scene.turn)
            place.postTranslate(x, y)
            art.shader.setLocalMatrix(place)
            // Yeni kapak renklerle birlikte gelir.
            art.alpha = (255 * (scene.go * 1.6f - 0.3f).coerceIn(0f, 1f)).toInt()
            canvas.drawCircle(x, y, r, art)
        }
        hole.color = Color.argb(235, 16, 16, 19)
        hole.style = Paint.Style.FILL
        canvas.drawCircle(x, y, width * 0.014f, hole)
    }

    private val hole = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun ripples(canvas: Canvas, width: Int, scene: WallScene) {
        for (one in scene.ripples) {
            val part = (one.age / WallScene.RIPPLE_SECONDS).coerceIn(0f, 1f)
            val out = 1 - (1 - part) * (1 - part)
            hole.style = Paint.Style.STROKE
            for (i in 0..1) {
                hole.color = Color.WHITE
                hole.alpha = (110 * (1 - part) * (1 - part) / (i + 1)).toInt()
                hole.strokeWidth = width * (0.012f * (1 - part) + 0.002f)
                canvas.drawCircle(one.x, one.y, width * (0.03f + (0.62f - 0.16f * i) * out), hole)
            }
        }
    }

    private companion object {
        /** Zeminin ekrandan taşan payı. */
        const val SPARE = 0.16f

        fun source(style: WallStyle) = when (style) {
            WallStyle.LIQUID -> LIQUID_GROUND
            WallStyle.SILK -> WALL_SILK
            WallStyle.AURORA -> WALL_AURORA
            WallStyle.PULSE -> WALL_PULSE
            WallStyle.RECORD -> WALL_RECORD
        }
    }
}
