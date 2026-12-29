package com.eren.muzik.dj

import androidx.annotation.StringRes
import com.eren.muzik.R
import kotlin.math.exp
import kotlin.math.ln

/** Şarkının ölçülen hali: [energy] kitaplığın ortalamasına göre hareketliliği (yaklaşık -2 ile 2), [minor] tonu; bilinmiyorsa null. */
data class DjFeel(val energy: Double, val minor: Boolean? = null, /** Dakikadaki vuruş; belirsizse null. */ val bpm: Double? = null)

/** DJ'e verilen duygu. [energy] aranan hareketlilik, [minor] yakışan ton, [until] en yeni yıl. [words] internette aranacak liste adları. */
enum class DjMood(@param:StringRes val label: Int, val color: Long, val energy: Double, val minor: Boolean?, val words: List<String>, val until: Int? = null) {
    ENERGETIC(R.string.mood_energetic, 0xFFED987D, 1.4, null, listOf("enerjik", "workout energy")),
    PARTY(R.string.mood_party, 0xFFED88B8, 1.0, null, listOf("parti", "party hits")),
    HAPPY(R.string.mood_happy, 0xFFEDCA7D, 0.6, false, listOf("neşeli", "feel good")),
    ROMANTIC(R.string.mood_romantic, 0xFFEDA0B3, -0.5, null, listOf("romantik", "love songs")),
    PEACEFUL(R.string.mood_peaceful, 0xFFB6E3B9, -1.0, false, listOf("huzurlu", "peaceful")),
    CALM(R.string.mood_calm, 0xFF8AD6C3, -1.2, null, listOf("sakin", "chill")),
    FOCUS(R.string.mood_focus, 0xFFA3C1ED, -0.7, null, listOf("odaklanma", "focus")),
    SAD(R.string.mood_sad, 0xFF9EACED, -0.8, true, listOf("hüzünlü", "sad songs")),
    MELANCHOLIC(R.string.mood_melancholic, 0xFFB8C2E0, -0.4, true, listOf("melankolik", "melancholy")),
    DARK(R.string.mood_dark, 0xFFD08B9B, 0.5, true, listOf("karanlık", "dark")),
    NIGHT(R.string.mood_night, 0xFFB3A1ED, -0.2, true, listOf("gece", "late night")),
    NOSTALGIC(R.string.mood_nostalgic, 0xFFD9B692, -0.1, null, listOf("nostalji", "throwback"), until = 2009);

    /** Şarkı bu duyguya ne kadar uyuyor, 0-1. Ölçülmemiş şarkı ne iyi ne kötü sayılır. */
    fun fits(feel: DjFeel?, year: Int?): Double {
        val away = feel?.let { (it.energy - energy) / 0.8 }
        val beat = if (away == null) 0.3 else exp(-away * away / 2)
        val key = if (minor == null || feel?.minor == null || feel.minor == minor) 1.0 else 0.6
        val age = if (until == null) 1.0 else if (year == null) 0.35 else if (year <= until) 1.0 else 0.15
        return beat * key * age
    }
}

/** Seçilen duygular ve payları (toplam 100), seçildikleri sırayla. */
data class DjBlend(val parts: Map<DjMood, Int> = emptyMap()) {
    val moods: List<DjMood> get() = parts.keys.toList()

    /** Seçer ya da bırakır; payları eşitler. En çok [MOST] duygu: dördüncüsü ilk seçileni çıkarır. */
    fun toggle(mood: DjMood): DjBlend = of(if (mood in parts) moods - mood else (moods + mood).takeLast(MOST))

    /** İki duyguda ilkinin payı. */
    fun share(first: Int): DjBlend = if (parts.size != 2) this else DjBlend(linkedMapOf(moods[0] to first.coerceIn(10, 90), moods[1] to 100 - first.coerceIn(10, 90)))

    /** Harman: şarkı hepsine birden uymalı, bu yüzden toplanmaz çarpılır. Payı büyük olanın sözü daha çok geçer. */
    fun fits(feel: DjFeel?, year: Int?): Double = if (parts.isEmpty()) 1.0 else exp(parts.entries.sumOf { (mood, share) -> share / 100.0 * ln(mood.fits(feel, year).coerceAtLeast(1e-6)) })

    fun save(): String = parts.entries.joinToString(",") { "${it.key.name}:${it.value}" }

    companion object {
        const val MOST = 3

        fun of(moods: List<DjMood>): DjBlend = DjBlend(moods.withIndex().associateTo(LinkedHashMap()) { (i, mood) -> mood to 100 / moods.size + if (i < 100 % moods.size) 1 else 0 })

        /** Bozuk ya da tanınmayan kayıt boş sayılır. */
        fun restore(text: String?): DjBlend {
            val parts = text?.split(',').orEmpty().mapNotNull { part ->
                val mood = DjMood.entries.find { it.name == part.substringBefore(':') } ?: return@mapNotNull null
                part.substringAfter(':', "").toIntOrNull()?.takeIf { it in 1..100 }?.let { mood to it }
            }.take(MOST)
            return if (parts.sumOf { it.second } == 100) DjBlend(parts.toMap(LinkedHashMap())) else of(parts.map { it.first }.distinct())
        }
    }
}
