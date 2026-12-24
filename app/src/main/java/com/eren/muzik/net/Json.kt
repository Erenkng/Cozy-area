package com.eren.muzik.net

import java.io.IOException

class JsonException(message: String) : IOException(message)

/** Salt okunur JSON nesnesi. Olmayan ya da başka türden alan null döner; cevap değişince uygulama çökmez. */
class JsonObject internal constructor(private val fields: Map<String, Any?>) {
    val names: Set<String> get() = fields.keys

    fun obj(name: String): JsonObject? = fields[name] as? JsonObject
    fun objects(name: String): List<JsonObject> = (fields[name] as? List<*>).orEmpty().filterIsInstance<JsonObject>()
    fun list(name: String): List<Any?> = (fields[name] as? List<*>).orEmpty()

    /** Boş metin de null sayılır. */
    fun text(name: String): String? = (fields[name] as? String)?.ifEmpty { null }
    fun bool(name: String): Boolean = fields[name] == true
    fun double(name: String): Double? = fields[name] as? Double
    fun long(name: String): Long? = (fields[name] as? Double)?.toLong()
    fun int(name: String): Int? = (fields[name] as? Double)?.toInt()
}

/** Cevap okumak için küçük JSON okuyucu; Android'in org.json'ı bilgisayardaki testlerde çalışmıyor. */
object Json {
    /** Metni JSON içinde yazılacak hale getirir. */
    fun quote(text: String?): String = if (text == null) "null" else buildString {
        append('"')
        text.forEach { c ->
            when {
                c == '"' || c == '\\' -> append('\\').append(c)
                c < ' ' -> append("\\u%04x".format(c.code))
                else -> append(c)
            }
        }
        append('"')
    }

    fun parse(text: String): JsonObject {
        val reader = Reader(text)
        val value = reader.value(0)
        reader.end()
        return value as? JsonObject ?: throw JsonException("Nesne bekleniyordu")
    }

    private class Reader(private val text: String) {
        private var at = 0

        fun value(depth: Int): Any? {
            if (depth > MAX_DEPTH) fail()
            skipSpace()
            return when (val c = text.getOrNull(at)) {
                '{' -> obj(depth)
                '[' -> array(depth)
                '"' -> string()
                't' -> word("true", true)
                'f' -> word("false", false)
                'n' -> word("null", null)
                else -> if (c != null && (c == '-' || c in '0'..'9')) number() else fail()
            }
        }

        fun end() {
            skipSpace()
            if (at != text.length) fail()
        }

        private fun obj(depth: Int): JsonObject {
            val fields = LinkedHashMap<String, Any?>()
            at++
            if (peek() == '}') return JsonObject(fields).also { at++ }
            while (true) {
                if (peek() != '"') fail()
                val name = string()
                if (peek() != ':') fail()
                at++
                fields[name] = value(depth + 1)
                when (peek()) {
                    ',' -> at++
                    '}' -> return JsonObject(fields).also { at++ }
                    else -> fail()
                }
            }
        }

        private fun array(depth: Int): List<Any?> {
            val items = ArrayList<Any?>()
            at++
            if (peek() == ']') return items.also { at++ }
            while (true) {
                items += value(depth + 1)
                when (peek()) {
                    ',' -> at++
                    ']' -> return items.also { at++ }
                    else -> fail()
                }
            }
        }

        private fun string(): String {
            val out = StringBuilder()
            at++
            while (true) {
                when (val c = text.getOrNull(at++) ?: fail()) {
                    '"' -> return out.toString()
                    '\\' -> when (val escaped = text.getOrNull(at++) ?: fail()) {
                        '"', '\\', '/' -> out.append(escaped)
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            val code = text.substring(at, minOf(at + 4, text.length)).takeIf { it.length == 4 }?.toIntOrNull(16) ?: fail()
                            out.append(code.toChar())
                            at += 4
                        }
                        else -> fail()
                    }
                    else -> out.append(c)
                }
            }
        }

        private fun number(): Double {
            val start = at
            while (at < text.length && text[at] in "+-0123456789.eE") at++
            return text.substring(start, at).toDoubleOrNull() ?: fail()
        }

        private fun <T> word(word: String, value: T): T {
            if (!text.startsWith(word, at)) fail()
            at += word.length
            return value
        }

        private fun peek(): Char? {
            skipSpace()
            return text.getOrNull(at)
        }

        private fun skipSpace() {
            while (at < text.length && text[at] in " \t\r\n") at++
        }

        // Cevabın kendisi iletiye yazılmaz; içinde ne olduğu bilinmez.
        private fun fail(): Nothing = throw JsonException("JSON okunamadı, yer: $at")
    }

    private const val MAX_DEPTH = 100
}
