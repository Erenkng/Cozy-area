package com.eren.muzik.ui.components

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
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
 * Sayfa kayınca ya da dokununca ağaç esner, topları sarkaç gibi savrulur, sert savrulursa üstünden kar dökülür.
 */
@Composable
fun ChristmasTree(snow: Snow, modifier: Modifier, shift: () -> Float = { 0f }) {
    val mesh = remember { TreeMesh() }
    val tick by rememberTick(snow)
    var place by remember { mutableStateOf(Offset.Zero) }
    Spacer(modifier.onGloballyPositioned { place = it.positionInRoot() }.graphicsLayer { translationY = shift() }.drawBehind {
        if (!snow.on && !snow.festive) return@drawBehind
        val now = tick / RATE
        mesh.move(snow, now, place + Offset(0f, shift()), size, 1.dp.toPx())
        with(mesh) { draw(now, beat(snow)) }
    })
}

/** Ağır dönen ağaçla sönüp yanan ışıklara saniyede yirmi kare yeter; yalnız savrulurken her karede çizilirler. */
private const val RATE = 60f

@Composable
private fun rememberTick(snow: Snow): State<Int> = remember(snow) {
    derivedStateOf { (snow.time * RATE).toInt().let { if (snow.time - snow.stirred < 6f) it else if (beat(snow) > 0.03f) it / 2 * 2 else it / 3 * 3 } }
}

/** Vuruş saatle birlikte okunur; her değişmesi ayrıca çizim istemez. */
private fun beat(snow: Snow) = Snapshot.withoutReadObservation { snow.pulse() }

/** Ampulün parlaklığı: kendi ağır sönüp yanması, müzik çalarken vuruşla. Tek ve çift ampuller sırayla coşar. */
private fun lit(i: Int, time: Float, speed: Float, pulse: Float): Float {
    val calm = (0.5f + 0.5f * sin(time * speed + i * 1.9f)).let { it * it }
    val turn = if ((i + (time / 1.6f).toInt()) % 2 == 0) 1f else 0.35f
    return (0.32f + 0.68f * calm * (1 - 0.55f * pulse) + 0.85f * pulse * turn).coerceIn(0f, 1.15f)
}

private class TreeMesh {
    private class Point(val x: Float, val y: Float, val z: Float)

    private val spots = ArrayList<Offset>(1_200)
    private val inks = ArrayList<Color>(1_200)
    private val paint = Paint()

    /** Beşi bir katta, yirmi beş top; altıncı sıradaki tek sarkaç ağacın kendisi. */
    private val balls = Swings(TIERS * 5, { 46f + 26f * hash(it + 70) }, 0.85f)
    private val trunk = Swings(1, { 62f }, 1.9f)
    private val pace = Pace()
    private val jolt = Jolt()
    private var shedAt = -9f

    fun move(snow: Snow, now: Float, place: Offset, size: Size, dp: Float) {
        val push = jolt.read(snow, now) / dp
        val hard = push.getDistance()
        if (hard > 8f) {
            trunk.push(0, (push.x * 0.0011f + push.y * 0.0007f).coerceIn(-0.9f, 0.9f))
            // Dikey sarsıntı her topu kendi yanına atar.
            for (i in 0 until balls.count) balls.push(i, (-push.x * 0.0048f + push.y * 0.0042f * (hash(i * 3 + 1) * 2 - 1)).coerceIn(-5f, 5f))
        }
        if (snow.time - snow.fingerAt < 0.05f) {
            val at = snow.finger - place
            if (at.x > 0 && at.x < size.width && at.y > 0 && at.y < size.height) {
                val side = if (at.x < size.width / 2) 1f else -1f
                val by = (snow.fingerSpeed.x / dp * 0.0012f).coerceIn(-1.2f, 1.2f)
                trunk.push(0, 0.10f * side + by * 0.16f)
                for (i in 0 until balls.count) balls.push(i, 0.7f * (hash(i * 5 + 2) * 2 - 1) + by)
                if (now - shedAt > 1.2f) { shedAt = now; snow.shed(Rect(place + Offset(size.width * 0.28f, size.height * 0.25f), Size(size.width * 0.44f, size.height * 0.55f)), 16) }
            }
        }
        if (hard > 900f && now - shedAt > 2f && place.y > -size.height * 0.5f) { shedAt = now; snow.shed(Rect(place + Offset(size.width * 0.28f, size.height * 0.25f), Size(size.width * 0.44f, size.height * 0.55f)), 12) }
        pace.run(now) { trunk.step(it); balls.step(it) }
    }

    private fun hash(i: Int) = sin(i * 91.7f + 4.3f).let { (it * 43758.547f).let { v -> v - floor(v) } }

    fun DrawScope.draw(time: Float, pulse: Float) {
        val tall = size.height * 0.90f
        val cx = size.width / 2
        val top = size.height * 0.085f
        val turn = time * 0.22f
        // Hafifçe yukarıdan bakış.
        val lean = 0.20f
        // Gövde kökünden esner: tepe en çok gider.
        val bend = trunk.angle[0].coerceIn(-0.30f, 0.30f)
        fun put(p: Point) = Offset(cx + (p.x * cos(turn) + p.z * sin(turn) + bend * (1 - p.y).coerceAtLeast(0f).pow(1.7f)) * tall, top + (p.y + (-p.x * sin(turn) + p.z * cos(turn)) * lean) * tall)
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
                val swing = balls.angle[tier * 5 + i / 4]
                // Ekrana göre yana savrulur, dönen ağacın ölçüsüne çevrilir.
                val aside = sin(swing) * r * 2.1f
                val c = Point(tip.x + aside * cos(turn), tip.y + cos(swing) * r * 2.1f, tip.z + aside * sin(turn))
                val hook = put(tip)
                val knot = put(Point(c.x, c.y - r, c.z))
                flush()
                drawLine(Color(0xFFE9D9A6).copy(alpha = 0.7f), hook, knot, tall * 0.0028f)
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
            val lit = lit(i, time, 1.9f, pulse)
            val big = tall * (0.030f + 0.018f * lit)
            drawCircle(Brush.radialGradient(0f to ink.copy(alpha = (0.55f * lit).coerceAtMost(1f)), 1f to Color.Transparent, center = at, radius = big), big, at)
            drawCircle(lerp(ink, Color.White, (0.55f * lit).coerceAtMost(1f)), tall * 0.0062f, at)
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

/** Kaymanın hızındaki değişim: savuran odur, sabit hızla kayan sayfada süsler durulur. */
private class Jolt {
    private var way = Offset.Unspecified
    private var speed = Offset.Zero
    private var at = 0f

    /** Saniyede piksel. */
    fun read(snow: Snow, now: Float): Offset {
        val passed = now - at
        if (way == Offset.Unspecified) { way = snow.rolled; at = now; return Offset.Zero }
        if (passed < 0.005f) return Offset.Zero
        val fresh = if (passed > 0.3f) Offset.Zero else (snow.rolled - way) / passed
        val change = fresh - speed
        way = snow.rolled; speed = fresh; at = now
        return change
    }
}

/** Sayfanın üstünde boydan boya sarkan ışık dizisi: ip gerçekten sarkar, sayfa kayınca ya da parmak değince savrulur. Dokunuşu almaz. */
@Composable
fun FairyLights(snow: Snow, modifier: Modifier) {
    val tick by rememberTick(snow)
    val string = remember { LightString() }
    var place by remember { mutableStateOf(Offset.Zero) }
    Spacer(modifier.onGloballyPositioned { place = it.positionInRoot() }.graphicsLayer().drawBehind {
        if (!snow.on && !snow.festive) return@drawBehind
        val now = tick / RATE
        string.move(snow, now, place, size, 1.dp.toPx())
        with(string) { draw(now, beat(snow)) }
    })
}

private class LightString {
    private var ropes = emptyList<Rope>()
    private var bulbs = Swings(0, { 0f }, 0f)
    private var size = Size.Zero
    private val pace = Pace()
    private val jolt = Jolt()

    fun move(snow: Snow, now: Float, place: Offset, size: Size, dp: Float) {
        if (size != this.size) {
            this.size = size
            val spans = (size.width / (150 * dp)).toInt().coerceAtLeast(2)
            val step = size.width / spans
            ropes = List(spans) { Rope(it * step, (it + 1) * step, size.height * 0.12f, size.height * 0.46f, PARTS, 1_500 * dp) }
            bulbs = Swings(spans * PER, { 95f + 30f * sin(it * 2.3f) }, 1.5f)
        }
        val push = jolt.read(snow, now)
        val thrown = Offset((push.x * 0.16f).coerceIn(-260 * dp, 260 * dp), (push.y * 0.16f).coerceIn(-260 * dp, 260 * dp))
        if (thrown.getDistance() > 3 * dp) ropes.forEachIndexed { r, rope -> for (i in 1 until PARTS) { val own = 0.7f + 0.3f * sin(i * 1.3f + r * 2f); rope.push(i, thrown.x * own + thrown.y * 0.25f * sin(i * 0.9f + r), thrown.y * own) } }
        if (snow.time - snow.fingerAt < 0.05f) {
            val at = snow.finger - place
            val reach = 42 * dp
            for (rope in ropes) for (i in 1 until PARTS) {
                val away = Offset(rope.x[i], rope.y[i]) - at
                val far = away.getDistance()
                if (far >= reach) continue
                val near = 1 - far / reach
                val out = away / far.coerceAtLeast(1f) * (150 * dp * near)
                rope.push(i, (out.x + snow.fingerSpeed.x * 0.22f * near).coerceIn(-380 * dp, 380 * dp), (out.y + snow.fingerSpeed.y * 0.22f * near).coerceIn(-380 * dp, 380 * dp))
            }
        }
        pace.run(now) { dt ->
            ropes.forEachIndexed { r, rope ->
                val before = FloatArray(PER) { rope.speed(2 * it + 1) }
                // Hafif bir esinti hiç durmaz.
                for (i in 1 until PARTS) rope.push(i, 5 * dp * dt * sin(now * 0.8f + i * 0.5f + r * 1.9f), 0f)
                rope.step(dt)
                for (b in 0 until PER) bulbs.push(r * PER + b, -(rope.speed(2 * b + 1) - before[b]) / (9 * dp))
            }
            bulbs.step(dt)
        }
    }

    fun DrawScope.draw(time: Float, pulse: Float) {
        val dp = 1.dp.toPx()
        val cord = Path()
        for (rope in ropes) for (i in 0..PARTS) if (i == 0) cord.moveTo(rope.x[0], rope.y[0]) else cord.lineTo(rope.x[i], rope.y[i])
        drawPath(cord, Color(0xFF0B0B0E).copy(alpha = 0.85f), style = Stroke(1.3f * dp))
        drawPath(cord, Color.White.copy(alpha = 0.10f), style = Stroke(0.5f * dp))
        ropes.forEachIndexed { r, rope ->
            for (b in 0 until PER) {
                val i = r * PER + b
                val hook = Offset(rope.x[2 * b + 1], rope.y[2 * b + 1])
                val swing = bulbs.angle[i]
                val down = Offset(sin(swing), cos(swing))
                val at = hook + down * (5 * dp)
                val ink = LAMPS[i % LAMPS.size]
                val lit = lit(i, time, 1.5f, pulse)
                drawLine(Color(0xFF17171B), hook, hook + down * (3.5f * dp), 2.2f * dp)
                drawCircle(Brush.radialGradient(0f to ink.copy(alpha = (0.42f * lit).coerceAtMost(1f)), 1f to Color.Transparent, center = at, radius = 17 * dp), 17 * dp, at)
                rotate(-swing * 180f / PI.toFloat(), at) { drawOval(lerp(ink, Color.White, 0.45f * lit), Offset(at.x - 2.2f * dp, at.y - 2.6f * dp), Size(4.4f * dp, 6.2f * dp)) }
            }
        }
    }

    private companion object {
        const val PER = 5
        const val PARTS = 10
    }
}
