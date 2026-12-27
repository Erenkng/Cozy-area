package com.eren.muzik.quick

/** Uygulama simgesine basılı tutunca ve hızlı ayarlardan istenenler. Dışarıdan da gelebilir; hiçbiri veri taşımaz. */
enum class QuickAsk(val action: String) {
    DJ("com.eren.muzik.quick.DJ"),
    SHUFFLE("com.eren.muzik.quick.SHUFFLE"),
    SEARCH("com.eren.muzik.quick.SEARCH"),
    TOGETHER("com.eren.muzik.quick.TOGETHER"),
    ;

    companion object {
        fun of(action: String?): QuickAsk? = entries.find { it.action == action }
    }
}
