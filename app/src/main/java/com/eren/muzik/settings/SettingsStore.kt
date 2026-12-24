package com.eren.muzik.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.eren.muzik.data.SongSort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settings by preferencesDataStore("ayarlar")

/** Kalıcı ayarlar. Gizli bilgi (API anahtarı) buraya düz metin olarak yazılmaz. */
class SettingsStore(private val context: Context) {
    val songSort: Flow<SongSort> = read(SONG_SORT) { name -> SongSort.entries.find { it.name == name } ?: SongSort.TITLE }

    suspend fun setSongSort(sort: SongSort) {
        context.settings.edit { it[SONG_SORT] = sort.name }
    }

    /** Karşılama ekranı görüldü mü? */
    val welcomed: Flow<Boolean> = read(WELCOMED) { it == true }

    suspend fun setWelcomed(value: Boolean) {
        context.settings.edit { it[WELCOMED] = value }
    }

    private fun <T, R> read(key: Preferences.Key<T>, convert: (T?) -> R): Flow<R> = context.settings.data.map { convert(it[key]) }

    private companion object {
        val SONG_SORT = stringPreferencesKey("song_sort")
        val WELCOMED = booleanPreferencesKey("welcomed")
    }
}
