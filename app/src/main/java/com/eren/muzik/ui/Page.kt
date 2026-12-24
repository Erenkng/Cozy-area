package com.eren.muzik.ui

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
            text == "summary" -> Summary
            text == "key" -> ApiKey
            text == "deepl" -> DeepL
            text == "engine" -> EngineTest
            else -> Settings
        }
    }
}
