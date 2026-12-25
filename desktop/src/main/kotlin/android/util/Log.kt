package android.util

/** Ortak kodun günlüğü; bilgisayarda hata çıktısına gider. Anahtar ve adres zaten hiç yazılmaz. */
object Log {
    fun w(tag: String, text: String, cause: Throwable? = null): Int = say(tag, text, cause)
    fun e(tag: String, text: String, cause: Throwable? = null): Int = say(tag, text, cause)

    private fun say(tag: String, text: String, cause: Throwable?): Int {
        System.err.println("$tag: $text" + cause?.let { " (${it::class.simpleName})" }.orEmpty())
        return 0
    }
}
