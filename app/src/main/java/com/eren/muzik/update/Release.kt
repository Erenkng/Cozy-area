package com.eren.muzik.update

import com.eren.muzik.net.Json

/** GitHub'daki sürüm. [sha256] dosyanın parmak izi; tutmayan dosya kurulmaz. */
data class Release(val version: String, val url: String, val size: Long, val sha256: String, val notes: String) {
    val megabytes: Int get() = (size / 1_000_000).toInt()

    /** [installed] "0.19.0" biçiminde. */
    fun isNewerThan(installed: String): Boolean {
        val mine = numbers(installed)
        val theirs = numbers(version)
        for (i in 0 until maxOf(mine.size, theirs.size)) {
            val a = theirs.getOrElse(i) { 0 }
            val b = mine.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    companion object {
        private val VERSION = Regex("v?(\\d{1,4}(?:\\.\\d{1,4}){1,3})")
        private val DIGEST = Regex("sha256:([0-9a-f]{64})")

        private fun numbers(version: String) = version.split('.').map { it.toIntOrNull() ?: 0 }

        /** Kurulabilecek bir şey yoksa null. */
        fun parse(text: String, repository: String): Release? {
            val json = Json.parse(text)
            if (json.bool("draft") || json.bool("prerelease")) return null
            val version = VERSION.matchEntire(json.text("tag_name").orEmpty())?.groupValues?.get(1) ?: return null
            val file = json.objects("assets").find { it.text("name")?.endsWith(".apk") == true } ?: return null
            // GitHub adresi hesabın ve deponun yazıldığı gibi verir; büyük küçük harf ayırmaz.
            val url = file.text("browser_download_url")?.takeIf { it.startsWith("https://github.com/$repository/releases/download/", ignoreCase = true) } ?: return null
            val digest = DIGEST.matchEntire(file.text("digest").orEmpty())?.groupValues?.get(1) ?: return null
            return Release(version, url, file.long("size") ?: return null, digest, json.text("body").orEmpty().trim().take(1_500))
        }
    }
}
