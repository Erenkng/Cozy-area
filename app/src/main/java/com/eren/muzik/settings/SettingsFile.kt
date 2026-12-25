package com.eren.muzik.settings

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore

/** Ayarların telefondaki dosyası. */
val Context.settingsFile by preferencesDataStore("ayarlar")
