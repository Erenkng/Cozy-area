package com.eren.muzik.radio

/** Türlerin renkleri: zemin ve üst üste binen iki plak. */
object GenreColors {
    private val ALL = listOf(
        Triple(0xFF7A1F3D, 0xFFFF4D6D, 0xFFFFB04D), Triple(0xFF1E3A5F, 0xFF3FA7FF, 0xFF7DF0C8), Triple(0xFF5A2A12, 0xFFFF7A2F, 0xFFFFD25E), Triple(0xFF23403A, 0xFF35C29A, 0xFFF2E06B),
        Triple(0xFF3C2466, 0xFF8E6BFF, 0xFFFF7DC8), Triple(0xFF4A2C0D, 0xFFE0A126, 0xFFFF6A4D), Triple(0xFF123F4A, 0xFF22B8CF, 0xFFB6F05E), Triple(0xFF571A4B, 0xFFE64DC1, 0xFF7AA8FF),
    )

    fun of(index: Int): Triple<Long, Long, Long> = ALL[index % ALL.size]
}
