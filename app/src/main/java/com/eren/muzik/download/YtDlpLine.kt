package com.eren.muzik.download

/** yt-dlp çıktısındaki, bizim için anlamı olan satırlar. */
sealed interface YtDlpLine {
    data class Progress(val downloaded: Long?, val total: Long?, val etaSeconds: Long?) : YtDlpLine
    data class PostProcess(val step: String, val status: String) : YtDlpLine
    data class Output(val path: String) : YtDlpLine
    data class Info(
        val videoId: String,
        val formatId: String,
        val ext: String,
        val durationSeconds: Long?,
        val title: String,
    ) : YtDlpLine

    /** `[info] <kimlik>: Downloading 1 format(s): 140` */
    data class ChosenFormat(val videoId: String, val formatId: String) : YtDlpLine

    /** Motor eski: hızlı moddaki istemciyi tanımıyor ve sessizce varsayılana dönüyor. */
    data object UnsupportedClient : YtDlpLine
    data class Other(val text: String) : YtDlpLine

    companion object {
        private val CHOSEN = Regex("""^\[info] (\S+): Downloading \d+ format\(s\): (\S+)""")

        fun parse(line: String): YtDlpLine {
            val known = when {
                line.startsWith("DL|") -> line.split('|').takeIf { it.size == 4 }?.let {
                    Progress(it[1].number(), it[2].number(), it[3].number())
                }
                line.startsWith("PP|") -> line.split('|').takeIf { it.size == 4 }?.let {
                    PostProcess(it[2], it[3])
                }
                line.startsWith("FILE|") -> Output(line.removePrefix("FILE|"))
                line.startsWith("INFO|") -> line.split('|', limit = 6).takeIf { it.size == 6 }?.let {
                    Info(it[1], it[2], it[3], it[4].number(), it[5])
                }
                "Skipping unsupported client" in line -> UnsupportedClient
                else -> CHOSEN.find(line)?.let { ChosenFormat(it.groupValues[1], it.groupValues[2]) }
            }
            return known ?: Other(line)
        }

        /** Bilinmeyen değer "NA" gelir; eta ondalıklı olabilir. */
        private fun String.number(): Long? = toDoubleOrNull()?.toLong()
    }
}
