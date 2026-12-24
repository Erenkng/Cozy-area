package com.eren.muzik.download

import java.io.File

/** Bir denemenin ölçümü; olcumler.csv dosyasında bir satır. Bilinmeyen değer boş yazılır. */
data class Measurement(
    val time: String,
    val action: Action,
    val mode: ResolveMode,
    val network: String,
    val videoId: String?,
    /** İndirmede ilk DL satırına, çözmede INFO satırına kadar geçen süre. */
    val resolveMs: Long?,
    val totalMs: Long,
    val format: String?,
    val sizeBytes: Long?,
    val exitCode: Int?,
    /** Başarılıysa boş, iptalde IPTAL, değilse [DownloadError] adı. */
    val error: String?,
    val engineVersion: String?,
    val container: String?,
    val cover: String?,
    val title: String?,
    val artist: String?,
    val durationMs: Long?,
    /** İptalden 3 saniye sonra yaşayan motor süreci sayısı; iptal yoksa boş [Q16]. */
    val processesAfterCancel: Int?,
    /** Motor hızlı istemciyi tanımadıysa ölçüm geçersizdir. */
    val note: String?,
) {
    enum class Action(val csvName: String) { RESOLVE("coz"), DOWNLOAD("indir") }

    val succeeded get() = error == null
    val counted get() = action == Action.DOWNLOAD && error != CANCELLED && note != NOTE_OLD_ENGINE

    fun toRow(): List<String?> = listOf(
        time, action.csvName, mode.csvName, network, videoId, resolveMs?.toString(), totalMs.toString(), format,
        sizeBytes?.toString(), exitCode?.toString(), error, engineVersion, container, cover, title, artist,
        durationMs?.toString(), processesAfterCancel?.toString(), note,
    )

    companion object {
        const val CANCELLED = "IPTAL"
        const val NOTE_OLD_ENGINE = "ESKI_MOTOR"

        val HEADER = listOf(
            "zaman", "islem", "mod", "ag", "video_id", "cozumleme_ms", "toplam_ms", "bicim", "boyut_bayt",
            "cikis_kodu", "hata_kodu", "motor", "kap", "kapak", "ad", "sanatci", "sure_ms",
            "iptal_sonrasi_surec", "not",
        )

        fun fromRow(row: List<String>): Measurement? {
            if (row.size != HEADER.size) return null
            fun text(i: Int) = row[i].ifEmpty { null }
            return Measurement(
                time = row[0],
                action = Action.entries.find { it.csvName == row[1] } ?: return null,
                mode = ResolveMode.entries.find { it.csvName == row[2] } ?: return null,
                network = row[3],
                videoId = text(4),
                resolveMs = row[5].toLongOrNull(),
                totalMs = row[6].toLongOrNull() ?: return null,
                format = text(7),
                sizeBytes = row[8].toLongOrNull(),
                exitCode = row[9].toIntOrNull(),
                error = text(10),
                engineVersion = text(11),
                container = text(12),
                cover = text(13),
                title = text(14),
                artist = text(15),
                durationMs = row[16].toLongOrNull(),
                processesAfterCancel = row[17].toIntOrNull(),
                note = text(18),
            )
        }
    }
}

/** Kabul ölçütüyle karşılaştırılan özet: yalnız indirmeler, iptaller hariç. */
data class ModeSummary(val succeeded: Int, val attempted: Int, val medianResolveMs: Long?) {
    companion object {
        fun of(measurements: List<Measurement>, mode: ResolveMode): ModeSummary {
            val runs = measurements.filter { it.mode == mode && it.counted }
            val times = runs.filter { it.succeeded }.mapNotNull { it.resolveMs }.sorted()
            val middle = times.size / 2
            val median = when {
                times.isEmpty() -> null
                times.size % 2 == 1 -> times[middle]
                else -> (times[middle - 1] + times[middle]) / 2
            }
            return ModeSummary(runs.count { it.succeeded }, runs.size, median)
        }
    }
}

/** Ölçümlerin tek kaydı bu CSV dosyası; uygulama kapanınca kaybolmaz. */
class MeasurementLog(val file: File) {
    fun load(): List<Measurement> =
        if (file.exists()) Csv.parse(file.readText()).drop(1).mapNotNull(Measurement::fromRow) else emptyList()

    fun append(measurement: Measurement) {
        if (!file.exists()) {
            file.parentFile?.mkdirs()
            // BOM: Excel Türkçe harfleri doğru açsın.
            file.writeText("\uFEFF" + Csv.line(Measurement.HEADER))
        }
        file.appendText(Csv.line(measurement.toRow()))
    }
}

/** RFC 4180: virgül, tırnak ya da satır sonu içeren alan tırnaklanır. */
object Csv {
    fun line(fields: List<String?>): String = fields.joinToString(",", postfix = "\r\n") { field ->
        val text = field.orEmpty()
        if (text.any { it in ",\"\r\n" }) "\"" + text.replace("\"", "\"\"") + "\"" else text
    }

    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        val input = text.removePrefix("\uFEFF")
        while (i < input.length) {
            val c = input[i]
            when {
                quoted && c == '"' && input.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
                c == '"' -> quoted = !quoted
                quoted -> field.append(c)
                c == ',' -> { row += field.toString(); field.clear() }
                c == '\n' -> { row += field.toString(); field.clear(); rows += row; row = mutableListOf() }
                c != '\r' -> field.append(c)
            }
            i++
        }
        return rows
    }
}
