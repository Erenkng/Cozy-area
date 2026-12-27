package com.eren.muzik.player

/**
 * Kulaklık çıkınca duran müzik, kulaklık az sonra geri takılınca sürer. Yalnız o yüzden durduysa: kullanıcının durdurduğu
 * müzik kendiliğinden başlamaz.
 */
class Unplugged(private val now: () -> Long) {
    private var at: Long? = null

    fun paused() { at = now() }

    /** Kullanıcı çaldı, durdurdu ya da başka şarkıya geçti. */
    fun forget() { at = null }

    /** Kulaklık takıldı; çalmalı mı? */
    fun returned(): Boolean = (at?.let { now() - it < KEEPS_MS } == true).also { at = null }

    companion object {
        const val KEEPS_MS = 5 * 60_000L
    }
}
