package com.eren.muzik.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Metadata
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment

/** Dosyanın etiketine gömülü söz: MP3'te USLT, M4A'da ©lyr, FLAC ve Opus'ta LYRICS. Oynatıcı dosyayı açınca bellidir. */
@OptIn(UnstableApi::class)
object EmbeddedLyrics {
    private val KEYS = setOf("SYNCEDLYRICS", "LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS")

    fun of(tracks: Tracks): String? = tracks.groups.asSequence()
        .filter { it.type == C.TRACK_TYPE_AUDIO }
        .flatMap { group -> (0 until group.length).asSequence().mapNotNull { group.getTrackFormat(it).metadata } }
        .flatMap { metadata -> (0 until metadata.length()).asSequence().map(metadata::get) }
        .firstNotNullOfOrNull(::text)

    private fun text(entry: Metadata.Entry): String? = when (entry) {
        is VorbisComment -> entry.value.takeIf { entry.key.uppercase() in KEYS }
        is TextInformationFrame -> entry.values.firstOrNull().takeIf { entry.id == "USLT" }
        is BinaryFrame -> if (entry.id == "USLT" || entry.id == "ULT") decode(entry.data) else null
        else -> null
    }?.takeIf { it.isNotBlank() }

    /** Kodlama (1 bayt), dil (3), sıfırla biten açıklama, metin. */
    internal fun decode(data: ByteArray): String? {
        if (data.size < 5) return null
        val wide = data[0].toInt() == 1 || data[0].toInt() == 2
        val charset = when (data[0].toInt()) {
            0 -> Charsets.ISO_8859_1
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> return null
        }
        var at = 4
        val step = if (wide) 2 else 1
        while (at + step <= data.size && (data[at].toInt() != 0 || wide && data[at + 1].toInt() != 0)) at += step
        at += step
        if (at >= data.size) return null
        return String(data, at, data.size - at, charset).trimEnd('\u0000')
    }
}
