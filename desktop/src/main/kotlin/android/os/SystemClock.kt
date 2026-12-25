package android.os

/** Ortak kodun saati. */
object SystemClock {
    fun elapsedRealtime(): Long = System.nanoTime() / 1_000_000
}
