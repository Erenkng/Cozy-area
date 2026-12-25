package android.content.res

import com.eren.muzik.R
import java.lang.reflect.Modifier
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** Ortak kodun metinleri: telefondaki strings.xml'in kendisi okunur, böylece iki uygulama aynı sözü söyler. */
class Resources {
    fun getString(id: Int): String = texts.strings.getValue(id)
    fun getString(id: Int, vararg args: Any?): String = String.format(TURKISH, getString(id), *args)
    fun getStringArray(id: Int): Array<String> = texts.arrays.getValue(id)

    /** Türkçede sayıdan sonra ad çoğul olmaz; "one" yoksa da "other" vardır. */
    fun getQuantityString(id: Int, count: Int, vararg args: Any?): String {
        val forms = texts.plurals.getValue(id)
        return String.format(TURKISH, (if (count == 1) forms["one"] else null) ?: forms.getValue("other"), *args)
    }

    private class Texts(val strings: Map<Int, String>, val arrays: Map<Int, Array<String>>, val plurals: Map<Int, Map<String, String>>)

    private companion object {
        val TURKISH: Locale = Locale.forLanguageTag("tr")

        fun ids(group: Class<*>): Map<String, Int> = group.fields.filter { Modifier.isStatic(it.modifiers) && it.type == Int::class.java }.associate { it.name to it.getInt(null) }

        /** Android'in yazım kuralları: kaçışlar ve başta sonda atılan boşluk. */
        fun text(raw: String): String {
            val out = StringBuilder()
            val trimmed = raw.trim().replace(Regex("\\s*\\n\\s*"), " ")
            var i = 0
            while (i < trimmed.length) {
                val c = trimmed[i++]
                if (c != '\\' || i == trimmed.length) {
                    if (c != '"') out.append(c)
                    continue
                }
                when (val next = trimmed[i++]) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    'u' -> { out.append(trimmed.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                    else -> out.append(next)
                }
            }
            return out.toString()
        }

        val texts: Texts by lazy {
            fun Element.items() = getElementsByTagName("item").let { list -> List(list.length) { list.item(it) as Element } }
            // İkincisi yalnız bilgisayarda geçen metinler.
            val entries = listOf("/values/strings.xml", "/pc/strings.xml").flatMap { path ->
                val root = checkNotNull(Resources::class.java.getResourceAsStream(path)).use { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it) }.documentElement
                List(root.childNodes.length) { root.childNodes.item(it) }.filterIsInstance<Element>()
            }
            val strings = ids(R.string::class.java)
            val arrays = ids(R.array::class.java)
            val plurals = ids(R.plurals::class.java)
            Texts(
                entries.filter { it.tagName == "string" }.associate { strings.getValue(it.getAttribute("name")) to text(it.textContent) },
                entries.filter { it.tagName == "string-array" }.associate { entry -> arrays.getValue(entry.getAttribute("name")) to entry.items().map { text(it.textContent) }.toTypedArray() },
                entries.filter { it.tagName == "plurals" }.associate { entry -> plurals.getValue(entry.getAttribute("name")) to entry.items().associate { it.getAttribute("quantity") to text(it.textContent) } },
            )
        }
    }
}
