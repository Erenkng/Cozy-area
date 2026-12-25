package com.eren.muzik.youtube

import kotlinx.coroutines.flow.Flow

/** Kullanıcının kendi API anahtarı. Anahtarın kendisi yalnız istek başlığına konur; ekrana, günlüğe, hataya yazılmaz. */
interface ApiKeyStore {
    val hasKey: Flow<Boolean>
    suspend fun get(): String?
    suspend fun save(key: String)
    suspend fun delete()

    companion object {
        /** Kopyalarken araya giren boşluk ve satır sonlarını atar. */
        fun clean(pasted: String): String = pasted.filterNot { it.isWhitespace() || it == '\u200B' || it == '\uFEFF' }

        /** Ekranda gösterilecek hali: yalnız son dört harf. */
        fun mask(key: String): String = "••••••••" + key.takeLast(4)
    }
}
