package com.eren.muzik.library

import android.media.MediaDataSource

/** Çevrimiçi şarkının dinlerken telefona inmiş hali. Buradan hiçbir şey indirilmez. */
interface SavedAudio {
    /** Şarkının tamamı telefonda mı? */
    suspend fun ready(mediaUri: String): Boolean

    /** Tamamı telefondaysa okunacağı yer; değilse null. Kapatmak çağıranın işi. */
    suspend fun open(mediaUri: String): MediaDataSource?
}
