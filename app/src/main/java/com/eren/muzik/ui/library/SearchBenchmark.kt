package com.eren.muzik.ui.library

import android.content.Context
import androidx.room.Room
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.SongDraft
import com.eren.muzik.data.db.MuzikDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.random.Random

data class BenchmarkResult(val medianMs: Double, val slowestMs: Double)

/** Aşama 1 ölçütü: 5.000 üretilmiş şarkıda arama. Ayrı, bellekteki bir veritabanında; kütüphaneye dokunmaz. */
object SearchBenchmark {
    private const val SONGS = 5_000
    private val WORDS = (
        "gece ışık deniz yağmur çiçek gökyüzü İstanbul şehir rüzgâr kış yaz aşk yol sokak pencere güneş ay yıldız " +
            "mavi siyah beyaz kırmızı sessiz uzak yakın eski yeni son ilk şarkı"
        ).split(' ')
    private val QUERIES = listOf("i", "ışık", "IŞIK", "isik", "gece", "ge", "deniz mavi", "istanbul", "s", "yokböyle")

    suspend fun run(context: Context): BenchmarkResult = withContext(Dispatchers.IO) {
        val database = Room.inMemoryDatabaseBuilder(context, MuzikDatabase::class.java).build()
        try {
            val dao = database.songDao()
            val random = Random(1)
            fun words(count: Int) = List(count) { WORDS.random(random) }.joinToString(" ")
            dao.save(
                List(SONGS) { i ->
                    val title = words(3)
                    SongDraft(
                        null, title, title, "Sanatçı ${words(1)} ${i % 300}", "Albüm ${words(1)} ${i % 500}", null, null,
                        null, 200_000, "test:$i", "Music", 1, 1, null, null, 0,
                    )
                },
            )
            // İlk tur ısınma; ölçülen sonraki beş tur.
            val times = List(6) { round ->
                QUERIES.map { query ->
                    val start = System.nanoTime()
                    dao.matches(checkNotNull(TextKey.ftsQuery(query)))
                    (System.nanoTime() - start) / 1e6
                }.takeIf { round > 0 }.orEmpty()
            }.flatten().sorted()
            BenchmarkResult(times[times.size / 2], times.last())
        } finally {
            database.close()
        }
    }
}
