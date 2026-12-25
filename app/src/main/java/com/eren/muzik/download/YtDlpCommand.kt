package com.eren.muzik.download

import com.eren.muzik.data.DownloadQuality
import java.io.File

enum class ResolveMode(val csvName: String) {
    /** JavaScript çözmeyen istemci. */
    FAST("fast"),

    /** yt-dlp'nin varsayılan istemcileri + QuickJS. */
    COMPAT("compat"),
}

/** docs/mimari.md bölüm 5'teki komut. Belge ile aynı kaldığını YtDlpCommandTest denetler. */
object YtDlpCommand {
    private const val FORMAT = "ba[ext=m4a]/ba"

    /** Opus; kapağı dosyaya gömmek için pakette olmayan bir Python modülü gerekir, kapak yalnız uygulamada durur. */
    private const val BEST = "ba[acodec=opus]/ba"

    fun workDir(cacheDir: File, downloadId: String) = File(cacheDir, "dl/$downloadId")

    fun download(mode: ResolveMode, cacheDir: File, downloadId: String, quality: DownloadQuality = DownloadQuality.COMPATIBLE): List<String> = buildList {
        add("--no-playlist")
        addAll(listOf("--match-filters", "!is_live"))
        addAll(listOf("-f", if (quality == DownloadQuality.COMPATIBLE) FORMAT else BEST))
        addAll(listOf("-x", "--audio-format", "best"))
        addAll(if (quality == DownloadQuality.COMPATIBLE) listOf("--embed-metadata", "--embed-thumbnail", "--write-thumbnail") else listOf("--embed-metadata", "--write-thumbnail"))
        addAll(listOf("--convert-thumbnails", "jpg"))
        addAll(listOf("--ppa", "ThumbnailsConvertor+ffmpeg_o:-vf 'crop=min(iw\\,ih):min(iw\\,ih)'"))
        add("--write-info-json")
        // Ses parça parça geliyorsa parçalar birlikte iner; tek dosyaysa etkisi yok.
        addAll(listOf("--concurrent-fragments", "4"))
        addAll(cache(cacheDir))
        addAll(client(mode))
        add("--newline")
        addAll(
            listOf(
                "--progress-template",
                "download:DL|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.eta)s",
            ),
        )
        addAll(
            listOf(
                "--progress-template",
                "postprocess:PP|%(info.id)s|%(progress.postprocessor)s|%(progress.status)s",
            ),
        )
        addAll(listOf("--print", "after_move:FILE|%(filepath)s"))
        addAll(listOf("--no-simulate", "--no-quiet"))
        addAll(listOf("-o", workDir(cacheDir, downloadId).path + "/%(id)s.%(ext)s"))
    }

    /** İndirmeden yalnız çözümler; seçilen biçimi INFO satırıyla yazar. */
    fun resolve(mode: ResolveMode, cacheDir: File): List<String> = buildList {
        add("--no-playlist")
        addAll(listOf("--match-filters", "!is_live"))
        addAll(listOf("-f", FORMAT))
        addAll(cache(cacheDir))
        addAll(client(mode))
        addAll(listOf("--simulate", "--no-quiet"))
        addAll(listOf("--print", "INFO|%(id)s|%(format_id)s|%(ext)s|%(duration)s|%(title)s"))
    }

    /** Liste arama; yalnız listelerin adı ve resmi. */
    fun lists(cacheDir: File): List<String> =
        listOf("--flat-playlist", "--playlist-end", "20", "--simulate", "--no-quiet") + cache(cacheDir) + listOf("--print", "LISTE|%(.{id,title,channel,uploader,thumbnails})j")

    /** Arama listesi; videolar açılmadığı için hızlıdır. */
    fun search(cacheDir: File, limit: Int = 200): List<String> =
        listOf("--flat-playlist", "--playlist-end", "$limit", "--simulate", "--no-quiet") + cache(cacheDir) + listOf("--print", "VIDEO|%(.{id,title,channel,uploader,duration,live_status})j")

    /** Dinlemek için [formats] içinden ilk bulunan sesin adresi. */
    fun address(mode: ResolveMode, cacheDir: File, formats: String): List<String> = buildList {
        add("--no-playlist")
        addAll(listOf("--match-filters", "!is_live"))
        addAll(listOf("-f", formats))
        addAll(cache(cacheDir))
        addAll(client(mode))
        addAll(listOf("--simulate", "--no-quiet"))
        addAll(listOf("--print", "ADRES|%(.{url,format_id,http_headers})j"))
    }

    private fun cache(cacheDir: File) = listOf("--cache-dir", File(cacheDir, "ytdlp").path)

    private fun client(mode: ResolveMode) = when (mode) {
        ResolveMode.FAST -> listOf("--extractor-args", "youtube:player_client=visionos")
        ResolveMode.COMPAT -> emptyList()
    }
}
