package com.eren.muzik.player

/** Çalan dosyanın gerçek ses bilgisi; oynatıcı dosyayı açınca belli olur. */
data class AudioQuality(val sampleRate: Int?, val bits: Int?, /** "opus", "mp4a-latm". */ val codec: String? = null)

data class QualityLabel(val format: String, val kind: Kind, val kbps: Int?) {
    enum class Kind { LOSSY, LOSSLESS, HI_RES }

    companion object {
        /**
         * [codec] MediaStore'un verdiği tür ("flac", "mpeg"). Kayıpsız dosya 48 kHz'in ya da 16 bitin üstündeyse
         * Hi-Res sayılır. Kayıplı biçimde bit derinliği anlamsızdır, bit hızı yazılır.
         */
        fun of(codec: String?, bitrate: Int?, quality: AudioQuality?): QualityLabel? {
            val format = when (codec?.lowercase()?.removePrefix("x-")) {
                null, "" -> return null
                "mpeg", "mp3" -> "MP3"
                "mp4", "m4a", "mp4a-latm", "aac", "aac-adts" -> "AAC"
                "wav", "wave" -> "WAV"
                "alac" -> "ALAC"
                "ogg", "vorbis" -> "OGG"
                else -> codec.removePrefix("x-").uppercase(java.util.Locale.ROOT)
            }
            val lossless = format in setOf("FLAC", "WAV", "ALAC")
            val hiRes = lossless && ((quality?.sampleRate ?: 0) > 48_000 || (quality?.bits ?: 0) > 16)
            val kind = if (hiRes) Kind.HI_RES else if (lossless) Kind.LOSSLESS else Kind.LOSSY
            return QualityLabel(format, kind, bitrate?.takeIf { it > 0 && !lossless }?.let { (it + 500) / 1000 })
        }
    }
}
