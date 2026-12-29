package com.eren.muzik.ui.sound

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.exp

/** Yerde kalan ayak izi. [turn] yürüyüşün yönü (radyan), [left] hangi ayak, [age] saniye. */
internal class RoomPrint(val at: Offset, val turn: Float, val left: Boolean) {
    var age = 0f
}

/**
 * Odada yürüyen dinleyici; yerler 0-1. Tutulunca parmağa yapışır, dokunulan yere ise yürüyerek gider: yumuşak kalkar,
 * hızı sınırlıdır, varınca durur. Her an yeni bir yere çevrilebilir, hızı kesilmez. Ses de [at] ile aynı yerden duyulur.
 */
internal class RoomWalk(start: Offset) {
    var at by mutableStateOf(start)
        private set
    var goal = start
        private set
    var held = false
        private set

    /** Yerden kalkması 0-1 ve gidişe doğru eğilmesi, derece. */
    var lift by mutableFloatStateOf(0f)
        private set
    var lean by mutableFloatStateOf(0f)
        private set

    /** Varınca yere yayılan halka, 0-1; 1 ise yok. */
    var landing by mutableFloatStateOf(1f)
        private set
    val prints = ArrayDeque<RoomPrint>()
    private var speed = Offset.Zero
    private var since = 0f
    private var gone = 0f
    private var left = false

    /** Kımıldayan ya da sönen bir şey var mı. */
    val busy: Boolean get() = held || (goal - at).getDistance() > NEAR || speed.getDistance() > SLOW || lift > 0.002f || landing < 1f || prints.isNotEmpty()

    fun hold(to: Offset) {
        held = true
        goal = to
    }

    fun release() {
        held = false
        landing = 0f
    }

    fun go(to: Offset) {
        held = false
        goal = to
        gone = 0f
    }

    fun jump(to: Offset) {
        held = false
        goal = to
        at = to
        speed = Offset.Zero
        lift = 0f
        lean = 0f
        landing = 1f
        prints.clear()
    }

    /** [dt] saniye ilerler. [tall] odanın derinliğinin enine oranı: adımlar planda eşit görünsün. */
    fun step(dt: Float, tall: Float) {
        var left = dt.coerceIn(0f, 0.05f)
        val from = at
        while (left > 0) {
            val part = minOf(left, 0.004f)
            left -= part
            val stiff = if (held) 900f else 46f
            val calm = if (held) 58f else 13.6f
            speed += ((goal - at) * stiff - speed * calm) * part
            val most = if (held) 12f else 1.05f
            if (speed.getDistance() > most) speed *= most / speed.getDistance()
            at += speed * part
        }
        val moved = Offset(at.x - from.x, (at.y - from.y) * tall)
        gone += moved.getDistance()
        since += moved.getDistance()
        val moving = !held && ((goal - at).getDistance() > NEAR || speed.getDistance() > SLOW)
        if (!moving && !held && at != goal) {
            at = goal
            speed = Offset.Zero
            if (gone > 0.06f) landing = 0f
            gone = 0f
        }
        if (since > STEP && moved.getDistance() > 0) {
            since = 0f
            this.left = !this.left
            prints += RoomPrint(at, atan2(moved.y, moved.x) + PI.toFloat() / 2, this.left)
            if (prints.size > MOST) prints.removeFirst()
        }
        prints.forEach { it.age += dt }
        while (prints.isNotEmpty() && prints.first().age > LASTS) prints.removeFirst()
        lift += ((if (held) 1f else if (moving) 0.3f else 0f) - lift) * (1 - exp(-dt * 12))
        lean += ((speed.x * 15).coerceIn(-15f, 15f) - lean) * (1 - exp(-dt * 10))
        if (landing < 1f) landing = (landing + dt / 0.55f).coerceAtMost(1f)
    }

    companion object {
        private const val NEAR = 0.002f
        private const val SLOW = 0.01f

        /** İki adımın arası, odanın enine göre. */
        private const val STEP = 0.055f
        private const val MOST = 40

        /** Ayak izinin silinme süresi, saniye. */
        const val LASTS = 1.5f
    }
}
