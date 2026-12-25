package com.eren.muzik.car

/** Araç ekranındaki bir öğe: [list] hangi liste ya da eylem, [song] onun içindeki şarkı. */
data class CarId(val list: String, val song: Long? = null) {
    // Klasör adında her işaret olabilir; o yüzden liste en sondadır.
    fun save() = "$PREFIX${song ?: ""}:$list"

    companion object {
        private const val PREFIX = "oto:"

        fun restore(text: String): CarId? {
            if (!text.startsWith(PREFIX)) return null
            val rest = text.removePrefix(PREFIX)
            if (':' !in rest) return null
            return CarId(rest.substringAfter(':'), rest.substringBefore(':').ifEmpty { null }?.let { it.toLongOrNull() ?: return null })
        }
    }
}
