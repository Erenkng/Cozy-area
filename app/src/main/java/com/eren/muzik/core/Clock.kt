package com.eren.muzik.core

/** Süre ölçümü ve duvar saati. Testte sahtesi kullanılabilsin diye arayüz. */
interface Clock {
    /** Yalnız süre farkı için; saat ayarından etkilenmez. */
    fun elapsedMs(): Long
    fun wallMs(): Long
}
