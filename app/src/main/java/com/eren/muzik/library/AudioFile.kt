package com.eren.muzik.library

/** MediaStore'daki bir ses dosyası. Etiket alanları ham; bilinmeyen null. */
data class AudioFile(
    val uri: String,
    val displayName: String,
    val title: String?,
    val artist: String?,
    val album: String?,
    val albumArtist: String?,
    val year: Int?,
    /** Disk numarası varsa disk × 1000 + parça. */
    val trackNo: Int?,
    val durationMs: Long,
    /** Depolama köküne göre, sonda / yok: "Music/Muzik". */
    val folder: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val addedAt: Long,
    val mimeType: String?,
    val bitrate: Int?,
    /** Sistem bu dosyayı ses kaydı, zil sesi, bildirim ya da alarm sayıyor. */
    val isSystemSound: Boolean,
)

/** Ses türü. MediaStore ".opus" dosyasına da yalnız kabının adını verir: "ogg". */
fun codecOf(mimeType: String?, fileName: String): String? =
    mimeType?.substringAfter('/')?.let { if (it.equals("ogg", ignoreCase = true) && fileName.endsWith(".opus", ignoreCase = true)) "opus" else it }

interface AudioSource {
    suspend fun files(): List<AudioFile>

    /** Dosya gerçekten açılabiliyor mu? İzin yüzünden bilinemiyorsa true: şüphede "eksik" denmez. */
    suspend fun exists(uri: String): Boolean

    /** Dosyanın kendi albüm etiketi var mı? Okunamıyorsa true: şüphede albüm kaldırılmaz. */
    suspend fun hasAlbum(uri: String): Boolean
}

object AudioFilter {
    private const val MIN_DURATION_MS = 30_000L
    private val RECORDING_FOLDERS = setOf("recordings", "voice recorder", "call recordings", "sound recordings")

    /** Müzik sayılmayanlar: 30 saniyeden kısa dosyalar, ses kayıtları, zil sesleri, WhatsApp sesleri. */
    fun accepts(file: AudioFile): Boolean {
        val folders = file.folder.lowercase(java.util.Locale.ROOT).split('/')
        return file.durationMs >= MIN_DURATION_MS &&
            !file.isSystemSound &&
            folders.none { "whatsapp" in it || it in RECORDING_FOLDERS }
    }
}
