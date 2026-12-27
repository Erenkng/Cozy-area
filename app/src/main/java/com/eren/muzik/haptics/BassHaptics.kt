package com.eren.muzik.haptics

import com.eren.muzik.core.Clock
import com.eren.muzik.player.BeatMeter
import kotlinx.coroutines.delay

/** Titreşim motoru. Testte sahtesi kullanılır. */
interface Shaker {
    val works: Boolean
    fun shake(pulse: BassPulse)
}

/** Bas vuruşlarını duyuldukları anda titreştirir. Ses hoparlöre gitmeden önce ölçüldüğü için vuruşun zamanı önceden bilinir. */
class BassHaptics(private val meter: BeatMeter, private val shaker: Shaker, private val clock: Clock) {
    /** İptal edilene dek sürer. */
    suspend fun run(tuning: () -> BassTuning, outlet: () -> Outlet) {
        meter.use()
        try {
            var last = Long.MIN_VALUE
            var turn = meter.turn
            while (true) {
                if (turn != meter.turn) {
                    // Sarıldı ya da şarkı değişti: ses zamanı geriye gidebilir.
                    turn = meter.turn
                    last = Long.MIN_VALUE
                }
                val beat = meter.after(last)
                if (beat == null) {
                    delay(IDLE_MS)
                    continue
                }
                val now = tuning()
                val wait = (beat.first - meter.audibleUs(clock.elapsedMs())) / 1_000 - now.lagMs + now.shift(outlet())
                if (wait > SOON_MS) {
                    delay((wait - SOON_MS / 2).coerceAtMost(IDLE_MS * 2))
                    continue
                }
                last = beat.first
                if (wait < -LATE_MS) continue
                if (wait > 0) delay(wait)
                now.pulse(beat.second)?.let(shaker::shake)
            }
        } finally {
            meter.release()
        }
    }

    private companion object {
        const val IDLE_MS = 12L
        const val SOON_MS = 16L

        /** Bundan çok gecikmiş vuruş hiç titretilmez; yanlış yerde titremektense susar. */
        const val LATE_MS = 45L
    }
}
