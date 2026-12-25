package com.eren.muzik.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Room'un ürettiği şema (app/schemas) docs/sema.sql ile aynı mı? İki metin ortak bir biçime çevrilip
 * karşılaştırılır. Room'un farklı yazdığı ama aynı anlama gelen iki şey eşitlenir: UNIQUE kısıtı (Room'da
 * benzersiz dizin) ve sütun yanındaki REFERENCES (Room'da FOREIGN KEY satırı). CHECK Room'da yok; onu
 * PlayerStateEntity denetler.
 */
class SchemaTest {
    private data class Table(val name: String, val parts: Set<String>)

    @Test
    fun `room semasi belgeyle ayni`() {
        val documented = File("../docs/sema.sql").readText().replace(Regex("--.*"), "")
        val expected = describe(statements(documented))
        val actual = describe(roomStatements())
        assertEquals(expected.keys, actual.keys)
        expected.forEach { (name, parts) -> assertEquals(name, parts.sorted(), actual.getValue(name).sorted()) }
    }

    /** Tetikleyicinin gövdesinde de ; var, orada bölünmez. */
    private fun statements(sql: String): List<String> =
        Regex("CREATE TRIGGER.*?END;|CREATE [^;]+;", RegexOption.DOT_MATCHES_ALL).findAll(sql).map { it.value }.toList()

    private fun roomStatements(): List<String> {
        val json = File("schemas/com.eren.muzik.data.db.MuzikDatabase").listFiles()!!.maxBy { it.nameWithoutExtension.toInt() }.readText()
        val strings = "\"((?:[^\"\\\\]|\\\\.)*)\""
        var table = ""
        return Regex("\"tableName\": $strings|\"createSql\": $strings|\"(CREATE TRIGGER (?:[^\"\\\\]|\\\\.)*)\"")
            .findAll(json)
            .mapNotNull { match ->
                val (name, create, trigger) = match.destructured
                if (name.isNotEmpty()) table = name
                (create + trigger).ifEmpty { null }?.replace("\${TABLE_NAME}", table)?.replace("\\\"", "\"")
            }.toList()
    }

    private fun describe(statements: List<String>): Map<String, Set<String>> {
        val tables = statements.map(::normalize).mapNotNull(::table)
        val result = tables.associateTo(LinkedHashMap()) { it.name to it.parts.toMutableSet() }
        for (sql in statements.map(::normalize)) {
            Regex("create (unique )?index \\S+ on (\\w+) ?\\((.*)\\)").matchEntire(sql)?.let { match ->
                val (unique, name, columns) = match.destructured
                result.getValue(name) += (if (unique.isEmpty()) "index" else "unique") + " (${columns.replace(" asc", "")})"
            }
            Regex("create trigger \\S+ (before|after) (\\w+) on (\\w+) begin (.*?);? end").matchEntire(sql)?.let { match ->
                val (time, event, name, body) = match.destructured
                result.getValue(name) += "trigger $time $event: $body"
            }
        }
        return result
    }

    private fun table(sql: String): Table? {
        Regex("create virtual table (\\w+) using fts4 ?\\((.*)\\)").matchEntire(sql)?.let {
            val columns = it.groupValues[2].replace(" text not null", "")
            return Table(it.groupValues[1], setOf("fts4 $columns"))
        }
        val match = Regex("create table (\\w+) ?\\((.*)\\)").matchEntire(sql) ?: return null
        val parts = mutableSetOf<String>()
        for (raw in splitTopLevel(match.groupValues[2])) {
            var item = raw.replace(" on update no action", "").replace(Regex(" ?check ?\\(.*\\)"), "")
            val column = item.substringBefore(' ')
            Regex("references (\\w+) ?\\((\\w+)\\)( on delete [a-z ]+)?").find(item)?.let { ref ->
                val owner = Regex("foreign key ?\\((\\w+)\\)").find(item)?.groupValues?.get(1) ?: column
                parts += "fk $owner -> ${ref.groupValues[1]}(${ref.groupValues[2]})${ref.groupValues[3].trimEnd()}"
                item = item.removeRange(ref.range).trim()
            }
            when {
                item.startsWith("foreign key") -> Unit
                item.startsWith("primary key") -> parts += item.replace("key (", "key(")
                item.startsWith("unique") -> parts += "unique (${item.substringAfter('(')}"
                else -> {
                    if (item.endsWith(" unique")) parts += "unique ($column)"
                    parts += column(item.removeSuffix(" unique"))
                }
            }
        }
        return Table(match.groupValues[1], parts)
    }

    /** "id integer primary key autoincrement not null" ile sıra farkı olan yazımları eşitler. */
    private fun column(item: String): String {
        val words = item.split(' ')
        val primary = " primary key" in item
        return listOfNotNull(
            words[0],
            words[1],
            "primary key".takeIf { primary },
            "autoincrement".takeIf { it in words },
            // Birincil anahtar zaten boş olamaz.
            "not null".takeIf { it in item || primary },
            Regex("default (\\S+)").find(item)?.value,
        ).joinToString(" ")
    }

    private fun normalize(sql: String): String = sql.replace("`", "").replace("if not exists ", "", ignoreCase = true)
        .replace(Regex("\\s+"), " ").replace(Regex(" ?, ?"), ", ").replace("( ", "(").replace(" )", ")")
        .trim().removeSuffix(";").trim().lowercase().replace(Regex("(docid|rowid) ?= ?"), "$1=")
        // Tek sütunlu birincil anahtar Room'da ayrı satırdır; aşağıda sütuna geri taşınır.
        .let { text ->
            val key = Regex(", primary key ?\\((\\w+)\\)").find(text) ?: return@let text
            text.removeRange(key.range).replaceFirst(Regex("([(, ])${key.groupValues[1]} (\\w+)"), "$1${key.groupValues[1]} $2 primary key")
        }
        .replace(" values(", " values (").replace("songs_fts(", "songs_fts (")

    private fun splitTopLevel(body: String): List<String> {
        val parts = mutableListOf(StringBuilder())
        var depth = 0
        for (c in body) {
            if (c == '(') depth++
            if (c == ')') depth--
            if (c == ',' && depth == 0) parts += StringBuilder() else parts.last().append(c)
        }
        return parts.map { it.trim().toString() }
    }
}
