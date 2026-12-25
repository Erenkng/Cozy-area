package com.eren.muzik.pc

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Yalnız bilgisayara özgü ayarlar; ortak olanlar telefondaki SettingsStore'dadır. */
class PcSettings(private val store: DataStore<Preferences>) {
    /** Taranan klasörler. Hiç seçilmediyse kullanıcının Müzik klasörü. */
    val folders: Flow<List<File>> = store.data.map { all -> all[FOLDERS]?.split('\n')?.filter { it.isNotEmpty() }?.map(::File) ?: listOf(DEFAULT) }
    suspend fun setFolders(folders: List<File>) {
        store.edit { it[FOLDERS] = folders.joinToString("\n") { file -> file.path } }
    }

    val volume: Flow<Float> = store.data.map { it[VOLUME] ?: 0.8f }
    suspend fun setVolume(value: Float) {
        store.edit { it[VOLUME] = value.coerceIn(0f, 1f) }
    }

    /** Çarpıya basınca saatin yanına iner, müzik sürer. */
    val closeToTray: Flow<Boolean> = store.data.map { it[TRAY] == true }
    suspend fun setCloseToTray(value: Boolean) {
        store.edit { it[TRAY] = value }
    }

    /** Pencerenin son boyu, dp. */
    val window: Flow<Pair<Int, Int>?> = store.data.map { all -> all[WIDTH]?.let { it to (all[HEIGHT] ?: return@let null) } }
    suspend fun setWindow(width: Int, height: Int) {
        store.edit {
            it[WIDTH] = width
            it[HEIGHT] = height
        }
    }

    /** Ev ağındaki telefon bu bilgisayarı bulabilsin mi? */
    val phoneAccess: Flow<Boolean> = store.data.map { it[PHONE] == true }
    suspend fun setPhoneAccess(value: Boolean) {
        store.edit { it[PHONE] = value }
    }

    val phoneName: Flow<String?> = store.data.map { it[PHONE_NAME] }
    suspend fun setPhoneName(name: String?) {
        store.edit { if (name == null) it.remove(PHONE_NAME) else it[PHONE_NAME] = name }
    }

    /** Bu bilgisayarın kendi kimliği; ilk soruluşta üretilir. */
    suspend fun id(): String {
        store.edit { if (it[ID] == null) it[ID] = java.util.UUID.randomUUID().toString() }
        return store.data.first()[ID]!!
    }

    companion object {
        private val PHONE_NAME = stringPreferencesKey("phone_name")
        private val ID = stringPreferencesKey("id")
        private val FOLDERS = stringPreferencesKey("folders")
        private val VOLUME = floatPreferencesKey("volume")
        private val TRAY = booleanPreferencesKey("close_to_tray")
        private val WIDTH = intPreferencesKey("width")
        private val HEIGHT = intPreferencesKey("height")
        private val PHONE = booleanPreferencesKey("phone_access")
        val DEFAULT = File(System.getProperty("user.home"), "Music")
    }
}
