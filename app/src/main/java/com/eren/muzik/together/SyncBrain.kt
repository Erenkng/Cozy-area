package com.eren.muzik.together

import kotlin.math.abs
import kotlin.math.sign

/**
 * Konuk telefonun sesi önderinkinden ne kadar ileri ya da geri, ne yapmalı? Küçük fark duyulmayacak kadar az
 * hızlanıp yavaşlayarak kapanır, büyüğünde şarkıda atlanır. Atlamanın kaç milisaniye sürdüğü telefona göre değişir;
 * ilk atlamadan öğrenilir.
 */
class SyncBrain {
    sealed interface Act {
        data object Stay : Act
        data class Rate(val value: Float) : Act

        /** Hedefin [leadMs] ilerisine atla, sonra [jumped] de. */
        data object Jump : Act
    }

    /** Atlayıp ses çıkana dek geçen süre. */
    var leadMs = 250L
        private set

    /** Kulağın ayıramayacağı kadar yakın. */
    var tuned = false
        private set

    private val errors = ArrayList<Long>()
    private var quietUntil = 0L
    private var nudgeUntil = 0L
    private var learning = false
    private var jumps = 0

    fun jumped(nowMs: Long) {
        errors.clear()
        nudgeUntil = 0
        quietUntil = nowMs + leadMs + SETTLE_MS
        learning = true
        tuned = false
        jumps++
    }

    /** [errorMs]: bu telefonun yeri eksi olması gereken yer. Çalarken sık sık çağrılır. */
    fun step(errorMs: Long, nowMs: Long): Act {
        if (nudgeUntil != 0L) {
            if (nowMs < nudgeUntil) return Act.Stay
            nudgeUntil = 0
            errors.clear()
            // Hız değişimi, biriken ses çalınınca duyulur.
            quietUntil = nowMs + SETTLE_MS
            return Act.Rate(1f)
        }
        if (nowMs < quietUntil) return Act.Stay
        errors += errorMs
        if (errors.size < SAMPLES) return Act.Stay
        // Oynatıcının söylediği yer arada bir oynar; ortancası oynamaz.
        val middle = errors.sorted()[SAMPLES / 2]
        errors.clear()
        if (learning) {
            learning = false
            leadMs = (leadMs - middle).coerceIn(0, MOST_LEAD_MS)
        }
        val far = abs(middle)
        tuned = far <= TUNED_MS
        if (far <= GOOD_MS) {
            jumps = 0
            return Act.Stay
        }
        if (far > (if (jumps < MOST_JUMPS) JUMP_MS else 2_000L)) return Act.Jump
        val rate = if (far > 60) 0.04f else 0.02f
        nudgeUntil = nowMs + (far / rate).toLong()
        return Act.Rate(1f - middle.sign * rate)
    }

    private companion object {
        const val SAMPLES = 5
        const val GOOD_MS = 12L
        const val TUNED_MS = 25L
        const val JUMP_MS = 220L
        const val SETTLE_MS = 900L
        const val MOST_LEAD_MS = 2_000L

        /** Atlayarak tutturamayan telefonda art arda ses kesilmesin. */
        const val MOST_JUMPS = 4
    }
}
