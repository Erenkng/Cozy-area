package com.eren.muzik.library

import com.eren.muzik.mix.Pcm
import com.eren.muzik.mix.SongShape
import com.eren.muzik.player.Loudness
import java.io.FileNotFoundException

/** Baştan sona bir kez okunan dosyadan öğrenilenler. Kısa ya da sessizse [shape] null. */
data class SongMeasure(val loudness: Loudness, val shape: SongShape?)

/** Dosyanın sesi. Dosya bozuksa null, şimdi ulaşılamıyorsa [FileNotFoundException]. Testte sahtesi kullanılır. */
interface SongSound {
    /** Şimdi okunabilir mi? Telefondaki dosya hep okunur, çevrimiçi şarkı inince. */
    suspend fun ready(mediaUri: String): Boolean = true

    suspend fun measure(mediaUri: String): SongMeasure?

    /** [from]-[to] saniyeleri, 48 kHz iki kanal. Yüksek çözünürlüklü dosyada null: karıştırmak için düşürülmez. */
    suspend fun read(mediaUri: String, from: Double, to: Double): Pcm?
}
