package com.eren.muzik.pc

import com.eren.muzik.core.Clock

/** Bilgisayarın saati. */
object PcClock : Clock {
    override fun wallMs() = System.currentTimeMillis()
    override fun elapsedMs() = System.nanoTime() / 1_000_000
}
