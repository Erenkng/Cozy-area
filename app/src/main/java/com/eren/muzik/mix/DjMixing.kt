package com.eren.muzik.mix

/** DJ'in geçişleri nasıl yapacağı; kullanıcı seçer. Yalnız DJ çalarken ve "usta gibi çalsın" açıkken geçerlidir. */
data class DjMixing(
    val leave: Leave = Leave.LAST_CHORUS,
    val enter: Enter = Enter.START,
    val length: Length = Length.AUTO,
    /** İstenmeyen efektler. */
    val off: Set<MixStyle> = emptySet(),
    /** İki şarkıda da biri söylüyorsa birinin sesi geri çekilsin. */
    val ride: Boolean = true,
    /** Elle geçilen şarkı yankıyla sönsün. */
    val echo: Boolean = true,
) {
    /** Çalan şarkıdan ne zaman çıkılır. */
    enum class Leave { CHORUS, LAST_CHORUS, END }

    /** Sıradakine nereden girilir. */
    enum class Enter { START, CHORUS }

    enum class Length { AUTO, SHORT, LONG }

    /** Hazır biçimler. */
    enum class Preset(val mixing: DjMixing) {
        MASTER(DjMixing()),
        CHORUS(DjMixing(Leave.CHORUS, Enter.CHORUS)),
        CLUB(DjMixing(length = Length.LONG, off = setOf(MixStyle.BRAKE, MixStyle.SPIN, MixStyle.GATE))),
        FAST(DjMixing(Leave.CHORUS, Enter.START, Length.SHORT)),
        CALM(DjMixing(Leave.END, Enter.START, Length.LONG, setOf(MixStyle.JET, MixStyle.ROLL, MixStyle.RISE, MixStyle.GATE, MixStyle.SPIN, MixStyle.BRAKE, MixStyle.LOOP))),
    }

    val preset: Preset? get() = Preset.entries.find { it.mixing == this }

    fun toText(): String = listOf(leave.name, enter.name, length.name, off.sortedBy { it.ordinal }.joinToString(",") { it.name }, if (ride) "1" else "0", if (echo) "1" else "0").joinToString(";")

    companion object {
        /** Kapatılabilen efektler; sade geçiş hep vardır, son çaredir. */
        val EFFECTS = listOf(
            MixStyle.BLEND, MixStyle.WASH, MixStyle.SINK, MixStyle.JET, MixStyle.LOOP, MixStyle.ECHO, MixStyle.REVERB, MixStyle.RISE, MixStyle.ROLL, MixStyle.GATE, MixStyle.BRAKE, MixStyle.SPIN,
        )

        /** Bozuk ya da eksik parça varsayılanıyla okunur. */
        fun of(text: String?): DjMixing {
            val parts = text?.split(';') ?: return DjMixing()
            val usual = DjMixing()
            return DjMixing(
                Leave.entries.find { it.name == parts.getOrNull(0) } ?: usual.leave,
                Enter.entries.find { it.name == parts.getOrNull(1) } ?: usual.enter,
                Length.entries.find { it.name == parts.getOrNull(2) } ?: usual.length,
                parts.getOrNull(3).orEmpty().split(',').mapNotNull { name -> EFFECTS.find { it.name == name } }.toSet(),
                parts.getOrNull(4) != "0", parts.getOrNull(5) != "0",
            )
        }
    }
}

/** Sıradaki şarkıya bu ayarla girilen saniye. */
fun SongShape.enters(mixing: DjMixing): Double = if (entering(mixing) === this) start else entering(mixing).start

/** Nakaratından giriliyorsa şarkı oradan başlıyormuş gibi; nakaratı bilinmiyorsa ya da zaten baştaysa kendisi. */
internal fun SongShape.entering(mixing: DjMixing): SongShape {
    val hook = hook ?: return this
    if (mixing.enter != DjMixing.Enter.CHORUS || hook.from < start + 10 || hook.head == null) return this
    return copy(start = hook.from, bodyStart = minOf(hook.chorus, hook.from + HookFinder.LEAD), head = hook.head)
}

/** Bu ayarla şarkının bırakılacağı saniye; sonuna dek çalacaksa null. Girildikten sonra en az [STAY] saniye çalar. */
fun SongShape.leaves(mixing: DjMixing): Double? {
    val from = enters(mixing)
    val last = leaves()?.takeIf { it > from + STAY }
    return when (mixing.leave) {
        DjMixing.Leave.END -> null
        DjMixing.Leave.LAST_CHORUS -> last
        DjMixing.Leave.CHORUS -> hook?.to?.takeIf { it > from + STAY && bodyEnd - it > 20 } ?: last
    }
}

/** Bu ayarla şarkının ne kadarı duyulur, saniye; baştan sona çalacaksa null. Set süreleri bununla tutar. */
fun SongShape.played(mixing: DjMixing): Double? {
    val from = enters(mixing)
    val to = leaves(mixing)
    // Bırakma yerinden sonra geçişin kendisi sürer.
    return if (to == null && from <= start) null else (to?.plus(4) ?: end) - (if (from > start) from else 0.0)
}

private const val STAY = 40.0
