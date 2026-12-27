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

    /** Bası hissetmenin ayarı. */
    data object Bass : Page {
        override fun save() = "bass"
    }

    data object Sound : Page {
        override fun save() = "sound"
    }

    /** Aynı şarkının kopyaları. */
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
            text == "n:" -> Share
            text.startsWith("s:") -> SettingsPart.entries.find { it.name == text.drop(2) }?.let(::Setting) ?: Settings
            text == "dj" -> Dj
            text == "map" -> Map
            text == "together" -> Together
            text == "profile" -> Profile
            text == "sound" -> Sound
            text == "bass" -> Bass
            text == "radio" -> Radio
            text == "sources" -> Sources
            text == "twins" -> Twins
            text == "summary" -> Summary
            text == "key" -> ApiKey
            text == "deepl" -> DeepL
            text == "engine" -> EngineTest
            else -> Settings
        }
    }
}
