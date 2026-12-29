package com.eren.muzik.ui

import com.eren.muzik.ui.settings.SettingsPart
import com.eren.muzik.ui.collection.CollectionRef

/** Sekmelerin üstüne açılan sayfalar. Metne çevrilir ki ekran yeniden kurulunca açık kalsın. */
sealed interface Page {
    fun save(): String

    data class Collection(val ref: CollectionRef) : Page {
        override fun save() = "c:" + ref.save()
    }

    data class YouTubeList(val id: String) : Page {
        override fun save() = "y:$id"
    }

    /** Ana ekrandaki hazır liste. */
    data class Chart(val id: String) : Page {
        override fun save() = "l:$id"
    }

    /** Ana ekrandaki karışım. */
    data class Mix(val id: String) : Page {
        override fun save() = "m:$id"
    }

    /** Şarkının başka sanatçılardaki yorumları. */
    data class Covers(val title: String, val artist: String?) : Page {
        override fun save() = "k:$title\u001F${artist.orEmpty()}"
    }

    /** Oda taklidi. */
    data object Room : Page {
        override fun save() = "room"
    }

    /** Canlı duvar kâğıdı. */
    data object Wall : Page {
        override fun save() = "wall"
    }

    data object Looks : Page {
        override fun save() = "looks"
    }

    /** Telefonun tam ekran oynatıcısının tasarımı. */
    data object PhoneLooks : Page {
        override fun save() = "phonelooks"
    }

    data object Hearing : Page {
        override fun save() = "hearing"
    }

    /** Kullanıcının indirme kaynakları. */
    data object Sources : Page {
        override fun save() = "sources"
    }

    /** Kitaplığın gökyüzü. */
    data object Map : Page {
        override fun save() = "map"
    }

    data object Dj : Page {
        override fun save() = "dj"
    }

    /** Şarkıdan ya da türden bitmeyen mix. */
    data object Radio : Page {
        override fun save() = "radio"
    }

    /** Çalma listesinde iki şarkının arası. */
    data class MixEdit(val list: Long, val from: Long, val to: Long) : Page {
        override fun save() = "x:$list,$from,$to"
    }

    /** Elle çevrilen plak. */
    data object Deck : Page {
        override fun save() = "deck"
    }

    /** Bası hissetmenin ayarı. */
    data object Bass : Page {
        override fun save() = "bass"
    }

    data object Sound : Page {
        override fun save() = "sound"
    }

    /** Aynı şarkının kopyaları. */
    /** Albümleri toplu düzenleme. */
    data object Albums : Page {
        override fun save() = "albums"
    }

    data object Twins : Page {
        override fun save() = "twins"
    }

    data class Setting(val part: SettingsPart) : Page {
        override fun save() = "s:${part.name}"
    }

    /** Yanındaki telefonla paylaşma. */
    data object Share : Page {
        override fun save() = "n:"
    }

    /** Ad, fotoğraf ve arkadaşlar. */
    data object Profile : Page {
        override fun save() = "profile"
    }

    /** Yan yana iki telefonda aynı anda dinleme. */
    data object Together : Page {
        override fun save() = "together"
    }

    /** Başka müzik uygulamasından liste. [text] paylaşılan bağlantı; elle girilecekse boş. */
    data class Transfer(val text: String) : Page {
        override fun save() = "t:$text"
    }

    /** Spotify hesabından listeler. */
    data object Spotify : Page {
        override fun save() = "spotify"
    }

    data object Summary : Page {
        override fun save() = "summary"
    }

    data object Settings : Page {
        override fun save() = "settings"
    }

    data object ApiKey : Page {
        override fun save() = "key"
    }

    data object DeepL : Page {
        override fun save() = "deepl"
    }

    data object EngineTest : Page {
        override fun save() = "engine"
    }

    companion object {
        fun restore(text: String): Page = when {
            text.startsWith("c:") -> Collection(CollectionRef.restore(text.drop(2)))
            text.startsWith("y:") -> YouTubeList(text.drop(2))
            text.startsWith("l:") -> Chart(text.drop(2))
            text.startsWith("m:") -> Mix(text.drop(2))
            text.startsWith("t:") -> Transfer(text.drop(2))
            text.startsWith("x:") -> text.drop(2).split(',').mapNotNull(String::toLongOrNull).let { if (it.size == 3) MixEdit(it[0], it[1], it[2]) else Settings }
            text.startsWith("k:") -> text.drop(2).split('\u001F').let { Covers(it[0], it.getOrNull(1)?.ifEmpty { null }) }
            text == "n:" -> Share
            text == "room" -> Room
            text == "hearing" -> Hearing
            text == "wall" -> Wall
            text == "looks" -> Looks
            text == "phonelooks" -> PhoneLooks
            text.startsWith("s:") -> SettingsPart.entries.find { it.name == text.drop(2) }?.let(::Setting) ?: Settings
            text == "dj" -> Dj
            text == "map" -> Map
            text == "together" -> Together
            text == "profile" -> Profile
            text == "sound" -> Sound
            text == "bass" -> Bass
            text == "deck" -> Deck
            text == "radio" -> Radio
            text == "sources" -> Sources
            text == "twins" -> Twins
            text == "albums" -> Albums
            text == "summary" -> Summary
            text == "spotify" -> Spotify
            text == "key" -> ApiKey
            text == "deepl" -> DeepL
            text == "engine" -> EngineTest
            else -> Settings
        }
    }
}
