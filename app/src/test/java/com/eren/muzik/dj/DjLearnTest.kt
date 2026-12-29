package com.eren.muzik.dj

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.random.Random

/**
 * Uydurma bir dinleyiciyle bütün düzen: her akşam DJ açar, kendi zevkine göre bitirir ya da geçer. DJ gizli zevki
 * bilmez; günler geçtikçe daha çok şarkıyı bitirtmeli.
 */
class DjLearnTest {
    private val day = 24 * 60 * 60 * 1000L
    private val start = LocalDateTime.of(2026, 9, 1, 20, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    /** [loves] sevdiği sanatçılar; akşamları ayrıca sakin olanı ister. */
    private class Listener(val loves: Set<Int>, val random: Random) {
        fun finishes(song: DjSong, feel: DjFeel): Boolean {
            val taste = if (song.artistId!!.toInt() in loves) 0.92 else 0.34
            return random.nextDouble() < taste * if (feel.energy < 0) 1.0 else 0.55
        }
    }

    private fun run(seed: Int, learns: Boolean): Pair<Double, Double> {
        val random = Random(seed)
        val songs = (1L..240L).map { DjSong(it, "Ş$it", "S${it % 24}", artistId = it % 24, durationMs = 200_000) }
        val feels = songs.associate { it.id to DjFeel(random.nextDouble(-1.5, 1.5)) }
        val listener = Listener((0 until 24).shuffled(random).take(6).toSet(), random)
        val plays = ArrayList<DjPlay>()
        var guess = DjGuess()
        var memory = DjMemory()
        val results = ArrayList<Boolean>()
        for (evening in 0 until 40) {
            var at = start + evening * day
            val tonight = ArrayList<Pair<Long, Double>>()
            val used = HashSet<Long>()
            val kinds = ArrayList<DjKind>()
            repeat(4) {
                val counts = plays.groupingBy { it.songId }.eachCount()
                val known = songs.map { it.copy(playCount = counts[it.id] ?: 0) }
                val brain = DjBrain(known, if (learns) plays else emptyList(), at, ZoneOffset.UTC, 3, random, feels = feels, guess = guess, tonight = if (learns) tonight.toList() else emptyList())
                val block = brain.order(memory, kinds, DjTaste.BALANCED, online = false).firstNotNullOfOrNull { brain.block(it, used) } ?: return@repeat
                used += block.songs
                kinds += block.kind
                var before: Long? = null
                for (id in block.songs) {
                    val song = brain.song(id)!!
                    val signs = brain.signs(song, before)
                    val done = listener.finishes(song, feels.getValue(id))
                    val play = DjPlay(id, at, if (done) 200_000 else random.nextLong(4_000, 60_000), done, DjSignal.KNOWN or if (done) 0 else DjSignal.NEXT)
                    plays += play
                    at += play.listenedMs
                    val value = play.value(200_000)!!
                    tonight += id to value
                    if (learns) { guess = guess.learn(signs, value); memory = memory.heard(block.kind, done) }
                    results += done
                    before = id
                }
            }
        }
        return results.take(results.size / 5).count { it }.toDouble() / (results.size / 5) to results.takeLast(results.size / 3).count { it }.toDouble() / (results.size / 3)
    }

    @Test
    fun `gunler gectikce daha cok sarki bitirilir`() {
        val learned = (1..6).map { run(it, learns = true) }
        val blind = (1..6).map { run(it, learns = false) }
        val first = learned.map { it.first }.average()
        val last = learned.map { it.second }.average()
        val without = blind.map { it.second }.average()
        println("DJ ilk günler %.2f, son günler %.2f, öğrenmeyen %.2f".format(first, last, without))
        assertTrue("ilk $first son $last", last > first + 0.10)
        assertTrue("öğrenen $last öğrenmeyen $without", last > without + 0.15)
    }

    @Test
    fun `buyuk kitaplikta da cabuk karar verir`() {
        val random = Random(1)
        val songs = (1L..4_000L).map { DjSong(it, "Ş$it", "S${it % 300}", artistId = it % 300, durationMs = 200_000, liked = it % 11 == 0L, playCount = if (it % 3 == 0L) 2 else 0, year = 1980 + (it % 45).toInt()) }
        val feels = songs.associate { it.id to DjFeel(random.nextDouble(-1.5, 1.5)) }
        val sounds = songs.associate { it.id to FloatArray(16) { random.nextFloat() } }
        val plays = List(9_000) { DjPlay(random.nextLong(1, 1_300), start + it * 25 * 60_000L, 200_000, it % 4 != 0, DjSignal.KNOWN or DjSignal.NEXT) }
        val at = plays.last().startedAt + 1
        val took = List(4) {
            val from = System.nanoTime()
            val know = DjKnow(songs, plays, at, ZoneOffset.UTC, feels, DjSounds(sounds))
            val brain = DjBrain(songs, plays, at, ZoneOffset.UTC, 3, random, feels = feels, know = know, tonight = listOf(3L to 0.7, 6L to -1.0))
            DjKind.entries.forEach { brain.block(it, emptySet()) }
            (System.nanoTime() - from) / 1_000_000
        }.min()
        println("DJ büyük kitaplık $took ms")
        // Telefon bu bilgisayardan birkaç kat yavaştır; karar en çok iki saniye sürmeli.
        assertTrue("$took ms", took < 700)
    }
}
