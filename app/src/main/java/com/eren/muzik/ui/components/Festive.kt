package com.eren.muzik.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Işıkların ve topların renkleri. */
private val LAMPS = listOf(Color(0xFFFFC65C), Color(0xFFFF5B5B), Color(0xFF6FD6FF), Color(0xFFFF8AD0), Color(0xFF8CF0A0))

/**
 * Az çokgenli yılbaşı ağacı: beş kat dal, uçları karlı, üstünde yıldız; kendi ekseninde ağır ağır döner. Bütün yüzler
 * tek çağrıda çizilir, karede yaklaşık üç yüz üçgen eder. Saati kardan alır: kar kapalıysa ağaç da yoktur.
 */
@Composable
fun ChristmasTree(snow: Snow, modifier: Modifier, shift: () -> Float = { 0f }) {
    val mesh = remember { TreeMesh() }
    val tick by rememberTick(snow)
    Spacer(modifier.graphicsLayer { translationY = shift() }.drawBehind { if (snow.on) with(mesh) { draw(tick / RATE) } })
}

/** Ağır dönen ağaçla sönüp yanan ışıklara saniyede yirmi kare yeter; arada çizilmezler. */
private const val RATE = 20f

@Composable
private fun rememberTick(snow: Snow): State<Int> = remember(snow) { derivedStateOf { (snow.time * RATE).toInt() } }

private class TreeMesh {
    private class Point(val x: Float, val y: Float, val z: Float)

    private val spots = ArrayList<Offset>(1_200)
    private val inks = ArrayList<Color>(1_200)
    private val paint = Paint()

    private fun hash(i: Int) = sin(i * 91.7f + 4.3f).let { (it * 43758.547f).let { v -> v - floor(v) } }

    fun DrawScope.draw(time: Float) {
        val tall = size.height * 0.90f
        val cx = size.width / 2
        val top = size.height * 0.085f
        val turn = time * 0.22f
        // Hafifçe yukarıdan bakış.
        val lean = 0.20f
        fun put(p: Point) = Offset(cx + (p.x * cos(turn) + p.z * sin(turn)) * tall, top + (p.y + (-p.x * sin(turn) + p.z * cos(turn)) * lean) * tall)
        fun depth(p: Point) = -p.x * sin(turn) + p.z * cos(turn)
        spots.clear(); inks.clear()
        fun face(a: Point, b: Point, c: Point, ink: Color, shine: Float = 0.62f, twoSided: Boolean = false) {
            val pa = put(a); val pb = put(b); val pc = put(c)
            // Arkaya bakan yüz çizilmez.
            val cross = (pb.x - pa.x) * (pc.y - pa.y) - (pb.y - pa.y) * (pc.x - pa.x)
            if (!twoSided && cross <= 0) return
            val ux = b.x - a.x; val uy = b.y - a.y; val uz = b.z - a.z
            val vx = c.x - a.x; val vy = c.y - a.y; val vz = c.z - a.z
            var nx = uy * vz - uz * vy; val ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
            val rx = nx * cos(turn) + nz * sin(turn); nz = -nx * sin(turn) + nz * cos(turn); nx = rx
            val long = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
            val side = if (twoSided && nz < 0) -1 else 1
            // Işık sol üstten, önden; alttan kapak renginin sıcak yansıması.
            val lit = ((-0.55f * nx - 0.62f * ny + 0.56f * nz) * side / long).coerceIn(0f, 1f)
            val shade = lerp(lerp(Color.Black, ink, 0.34f), lerp(ink, Color.White, 0.16f), (0.12f + shine * 1.35f * lit).coerceIn(0f, 1f))
            spots += pa; spots += pb; spots += pc
            repeat(3) { inks += shade }
        }
        fun flush() {
            if (spots.isEmpty()) return
            drawIntoCanvas { it.drawVertices(Vertices(VertexMode.Triangles, spots, spots, inks, List(spots.size) { i -> i }), BlendMode.Dst, paint) }
            spots.clear(); inks.clear()
        }

        val beat = 0.5f + 0.5f * sin(time * 0.9f)
        drawCircle(Brush.radialGradient(0f to Color(0xFFFFC978).copy(alpha = 0.20f + 0.05f * beat), 1f to Color.Transparent, center = Offset(cx, top + tall * 0.55f), radius = tall * 0.62f), tall * 0.62f, Offset(cx, top + tall * 0.55f))

        // Katlar alttan üste: üstteki alttakinin tepesini örter.
        for (tier in TIERS - 1 downTo 0) {
            val k = tier / (TIERS - 1f)
            val apex = Point(0f, 0.045f + 0.155f * tier, 0f)
            val base = apex.y + 0.235f + 0.05f * k
            val wide = 0.115f + 0.205f * k
            fun rim(i: Int, far: Float = 1f): Point {
                val at = i.mod(RIM)
                val a = at * 2 * PI.toFloat() / RIM + tier * 0.37f
                val tip = at % 2 == 0
                val r = wide * (if (tip) 1f + 0.10f * hash(at + tier * 31) else 0.76f) * far
                val y = base + (if (tip) 0.030f + 0.012f * hash(at * 3 + tier) else -0.012f)
                return Point(sin(a) * r, apex.y + (y - apex.y) * far, cos(a) * r)
            }
            for (i in 0 until RIM) {
                val green = lerp(Color(0xFF14583C), Color(0xFF2C8A58), hash(i * 7 + tier * 13))
                face(apex, rim(i + 1), rim(i), green)
            }
            // Dal uçlarında kar: her uçta ortası kabarık küçük bir yastık.
            for (i in 0 until RIM step 2) {
                val tip = rim(i)
                if (depth(tip) < -0.03f) continue
                val a = i * 2 * PI.toFloat() / RIM + tier * 0.37f
                fun on(far: Float, way: Float, up: Float) = Point(sin(a + way) * wide * far, apex.y + (base - apex.y) * far + 0.010f - up, cos(a + way) * wide * far)
                val end = Point(tip.x * 1.02f, tip.y + 0.004f, tip.z * 1.02f)
                val peak = on(0.93f, 0f, 0.026f)
                val left = on(0.90f, -0.17f, 0.004f)
                val right = on(0.90f, 0.17f, 0.004f)
                val back = on(0.76f, 0f, 0.012f)
                face(peak, end, left, Color(0xFFDDE8F6), 0.8f, twoSided = true)
                face(peak, right, end, Color(0xFFF4F8FF), 0.8f, twoSided = true)
                face(peak, left, back, Color(0xFFEAF1FB), 0.8f, twoSided = true)
                face(peak, back, right, Color(0xFFFFFFFF), 0.8f, twoSided = true)
            }
            // Toplar dal uçlarından sarkar.
            for (i in 0 until RIM step 4) {
                val tip = rim(i + tier % 2 * 2)
                if (depth(tip) < 0.01f) continue
                val r = 0.019f + 0.008f * k
                val c = Point(tip.x, tip.y + r * 1.5f, tip.z)
                val ink = LAMPS[(i / 4 + tier) % LAMPS.size]
                val ring = List(6) { j -> val g = j * PI.toFloat() / 3 + time * 0.3f; Point(c.x + sin(g) * r, c.y, c.z + cos(g) * r) }
                for (j in 0 until 6) {
                    face(Point(c.x, c.y - r, c.z), ring[(j + 1) % 6], ring[j], ink, 0.95f)
                    face(Point(c.x, c.y + r, c.z), ring[j], ring[(j + 1) % 6], ink, 0.7f)
                }
            }
            flush()
        }

        // Işık dizisi: tepeden aşağı sarmal; yalnız öndekiler, sırayla parlar.
        for (i in 0 until BULBS) {
            val k = (i + 0.5f) / BULBS
            val a = k * 2 * PI.toFloat() * 4.4f
            val r = 0.025f + 0.285f * k.pow(0.92f)
            val p = Point(sin(a) * r, 0.10f + 0.80f * k, cos(a) * r)
            val near = depth(p)
            if (near < -0.01f) continue
            val at = put(p)
            val ink = LAMPS[i % LAMPS.size]
            val lit = 0.35f + 0.65f * (0.5f + 0.5f * sin(time * 1.9f + i * 1.7f)).pow(2)
            val big = tall * (0.030f + 0.018f * lit)
            drawCircle(Brush.radialGradient(0f to ink.copy(alpha = 0.55f * lit), 1f to Color.Transparent, center = at, radius = big), big, at)
            drawCircle(lerp(ink, Color.White, 0.55f * lit), tall * 0.0062f, at)
        }

        // Yıldız: on yüz, ortası öne çıkık.
        val s = 0.052f
        val middle = 0.030f
        val spin = -turn + sin(time * 0.5f) * 0.5f
        fun star(i: Int): Point { val g = i * PI.toFloat() / 5; val r = if (i % 2 == 0) s else s * 0.44f; val x = sin(g) * r; return Point(x * cos(spin), middle - cos(g) * r, x * sin(spin)) }
        val glow = put(Point(0f, middle, 0f))
        drawCircle(Brush.radialGradient(0f to Color(0xFFFFE08A).copy(alpha = 0.55f + 0.2f * beat), 1f to Color.Transparent, center = glow, radius = tall * 0.13f), tall * 0.13f, glow)
        val front = Point(-sin(spin) * 0.016f, middle, cos(spin) * 0.016f)
        for (i in 0 until 10) face(front, star(i + 1), star(i), if (i % 2 == 0) Color(0xFFFFD04A) else Color(0xFFFFEBA6), 0.9f, twoSided = true)
        flush()
    }

    private companion object {
        const val TIERS = 5
        const val RIM = 20
        const val BULBS = 58
    }
}

/** Sayfanın üstünde boydan boya sarkan ışık dizisi. Dokunuşu almaz. */
@Composable
fun FairyLights(snow: Snow, modifier: Modifier) {
    val tick by rememberTick(snow)
    Spacer(modifier.graphicsLayer().drawBehind {
        if (!snow.on) return@drawBehind
        val time = tick / RATE
        val dp = 1.dp.toPx()
        val spans = (size.width / (150 * dp)).toInt().coerceAtLeast(2)
        val step = size.width / spans
        fun hang(x: Float): Float { val k = (x / step).let { it - floor(it) }; return size.height * 0.12f + 4 * k * (1 - k) * (size.height * 0.46f + 1.5f * dp * sin(time * 0.7f + floor(x / step) * 1.9f)) }
        val cord = Path()
        for (i in 0..spans * 14) { val x = size.width * i / (spans * 14); if (i == 0) cord.moveTo(x, hang(x)) else cord.lineTo(x, hang(x)) }
        drawPath(cord, Color(0xFF0B0B0E).copy(alpha = 0.85f), style = Stroke(1.3f * dp))
        drawPath(cord, Color.White.copy(alpha = 0.10f), style = Stroke(0.5f * dp))
        val many = spans * 5
        for (i in 0 until many) {
            val x = size.width * (i + 0.5f) / many
            val at = Offset(x + 0.8f * dp * sin(time * 0.9f + i), hang(x) + 5 * dp)
            val ink = LAMPS[i % LAMPS.size]
            val lit = 0.30f + 0.70f * (0.5f + 0.5f * sin(time * 1.5f + i * 2.1f)).pow(2)
            drawLine(Color(0xFF17171B), Offset(x, hang(x)), Offset(at.x, at.y - 1.5f * dp), 2.2f * dp)
            drawCircle(Brush.radialGradient(0f to ink.copy(alpha = 0.42f * lit), 1f to Color.Transparent, center = at, radius = 17 * dp), 17 * dp, at)
            drawOval(lerp(ink, Color.White, 0.45f * lit), Offset(at.x - 2.2f * dp, at.y - 2.6f * dp), androidx.compose.ui.geometry.Size(4.4f * dp, 6.2f * dp))
        }
    })
}
