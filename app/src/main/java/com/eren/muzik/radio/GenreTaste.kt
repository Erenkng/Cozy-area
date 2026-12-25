package com.eren.muzik.radio

import com.eren.muzik.core.TextKey
import kotlin.math.pow

/** Bir sanatçının zevke katkısı. [weight] kaç şarkısı var ve ne kadar dinlendi; [place] ülkesi ya da şehri; [titles] birkaç şarkı adı. */
data class ArtistTaste(val name: String, val weight: Double, val place: String? = null, val genres: List<String> = emptyList(), val titles: List<String> = emptyList())

/**
 * Kitaplığına ve dinlediklerine bakınca hangi türler öne gelsin? [order] tür kartlarının sırası (dizideki yerleri),
 * [turkish] dinlediklerinin ne kadarı Türkçe (0-1), [artists] en sevdiğin sanatçılar.
 */
data class GenreTaste(val order: List<Int>, val turkish: Double, val artists: List<String> = emptyList()) {
    companion object {
        /** Kartların tanıdığı tür sözcükleri; sıra `radio_genres` ile aynı. `*` Türkçe şarkı ister. */
        private val WORDS = listOf(
            "*pop", "*hip hop,rap,trap,drill", "*rock,alternative,anatolian rock,punk", "*arabesk,arabesque,fantezi", "*90", "*folk,turku,halk,ozgun",
            "pop,dance pop,teen pop", "hip hop,rap,trap,drill", "rock,punk,grunge,new wave,britpop", "electronic,electro,edm,techno,trance,dubstep,dance,remix,drum and bass,synth", "house",
            "r b,rnb,soul,funk", "lo fi,lofi,chillhop,chillout,ambient,downtempo", "latin,reggaeton,bachata,salsa,urbano,brazilian", "metal,metalcore,hardcore", "jazz,swing,bossa", "k pop,kpop,korean",
            "acoustic,singer songwriter,folk,country", "phonk,montagem,funk mandelao,automotivo", "hyperpop,electropop,bubblegum,art pop,alt pop", "indie,dream pop,shoegaze,bedroom", "synthwave,retrowave,synthpop,darkwave,coldwave",
        ).map { it.startsWith("*") to it.removePrefix("*").split(',') }

        /** Hiçbir şey bilinmezken: listedeki sıra. */
        val PLAIN = GenreTaste(WORDS.indices.toList(), 0.5)

        fun of(artists: List<ArtistTaste>): GenreTaste {
            val whole = artists.sumOf { it.weight }
            if (whole <= 0) return PLAIN
            val scores = DoubleArray(WORDS.size)
            var home = 0.0
            for (artist in artists) {
                val part = artist.weight / whole
                val turkish = isTurkish(artist)
                if (turkish) home += part
                val tags = artist.genres.map(TextKey::norm) + artist.titles.map(TextKey::norm).filter { title -> HINTS.any { it in " $title " } }
                WORDS.forEachIndexed { i, (own, words) ->
                    if (own != turkish) return@forEachIndexed
                    val hit = tags.withIndex().filter { (_, tag) -> words.any { word -> " $word " in " $tag " } }.minByOrNull { it.index }
                    // İlk yazan tür sanatçıyı en çok anlatır.
                    if (hit != null) scores[i] += part * (1.0 - 0.15 * hit.index.coerceAtMost(4))
                }
            }
            // Türü bilinmeyenler için dilin payı: yabancı dinleyene yabancı türler, Türkçe dinleyene Türkçeler önde.
            WORDS.forEachIndexed { i, (own, _) -> scores[i] += (if (own) home else 1 - home) * 0.34 * 0.90.pow(if (own) i else i - 6) }
            return GenreTaste(WORDS.indices.sortedByDescending { scores[it] }, home, artists.sortedByDescending { it.weight }.map { it.name }.take(6))
        }

        /** Şarkı adındaki ipuçları yalnız bunlarsa türden sayılır; "Pop" adlı bir şarkı pop demek değildir. */
        private val HINTS = listOf(" phonk ", " montagem ", " remix ", " funk ", " drill ", " lofi ", " lo fi ", " synthwave ", " hyperpop ", " techno ", " house ")

        private val HOME = setOf("turkiye", "turkey", "istanbul", "ankara", "izmir", "adana", "bursa", "antalya", "eskisehir", "trabzon", "diyarbakir", "gaziantep", "konya", "mersin", "samsun")
        private val SAID = setOf("bir", "ben", "sen", "beni", "seni", "bana", "sana", "ask", "gel", "git", "yar", "gonul", "gece", "yok", "var", "ne", "ve", "gibi", "kadar", "olsun", "deli", "dert", "hayat", "kalbim", "sevda", "yalan", "dunya")

        internal fun isTurkish(artist: ArtistTaste): Boolean {
            artist.place?.let { place -> return TextKey.norm(place).split(' ').any { it in HOME } }
            if (artist.genres.any { "turkish" in it.lowercase() || "arabesk" in it.lowercase() || "anatolian" in it.lowercase() }) return true
            // Bu harfler başka dilde pek yoktur; "ö" ve "ü" Almancada da var, sayılmaz.
            if (artist.name.any { it in "ğĞışŞİ" }) return true
            val signs = artist.titles.count { title -> title.any { it in "ğĞışŞİ" } || TextKey.norm(title).split(' ').count { it in SAID } >= 2 }
            return artist.titles.isNotEmpty() && signs * 3 >= artist.titles.size
        }
    }
}
