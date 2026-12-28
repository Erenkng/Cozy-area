package com.eren.muzik.player

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/** Oda değişirken ses sıçramaz, tavana dayanmaz. */
class RoomChangeTest {
    private val rate = 48_000
    private val window = 960

    /** Davul, bas, akor ve zil. [drive] büyüdükçe yüksek kaydedilmiş şarkıya benzer. */
    private fun song(seconds: Double, drive: Double): DoubleArray {
        val random = Random(3)
        var last = 0.0
        return DoubleArray((seconds * rate).toInt()) { i ->
            val t = i / rate.toDouble()
            val beat = t % 0.5
            val kick = sin(2 * PI * (50 * beat + 12 * (1 - exp(-beat * 30)))) * exp(-beat * 9)
            val note = listOf(55.0, 61.7, 73.4, 49.0)[(t / 2).toInt() % 4]
            val bass = sin(2 * PI * note * t) + 0.4 * sin(4 * PI * note * t)
            val chord = listOf(4, 5, 6, 8).sumOf { sin(2 * PI * note * it * t) } * 0.35
            val noise = random.nextDouble(-1.0, 1.0)
            val hat = (noise - last) * exp(-(t % 0.25) * 25) * 0.5
            last = noise
            tanh((kick * 1.1 + bass * 0.5 + chord * 0.5 + hat) * drive) * 0.97
        }
    }

    /** İlk iki saniye ilk yerde, sonra [every] saniyede bir sonrakinde. */
    private fun play(song: DoubleArray, route: List<RoomPlace>, every: Double = 9.0): DoubleArray {
        val flow = RoomFlow(rate, 2) { it.run() }
        val frame = DoubleArray(2)
        return DoubleArray(song.size) { i ->
            val step = if (i < rate * 2) 0 else 1 + ((i - rate * 2) / (every * rate)).toInt()
            if (i % 480 == 0) flow.idle(RoomTuning(route[step.coerceAtMost(route.lastIndex)]))
            frame.fill(song[i] * 32_768)
            flow.pass(frame)
            frame[0] / 32_768
        }
    }

    private fun levels(x: DoubleArray) = DoubleArray(x.size / window - 50) { w ->
        var sum = 0.0
        for (i in 0 until window) x[rate + w * window + i].let { sum += it * it }
        10 * log10(sum / window + 1e-12)
    }

    @Test fun `changing rooms never jumps above either room or hits the ceiling`() {
        // Yüksek kayıtta en uçtaki yerler yeter: tavana onlar dayanıyordu.
        val edge = listOf(RoomPlace.CAR, RoomPlace.BATHROOM, RoomPlace.HALL, RoomPlace.DOME)
        for ((drive, places) in listOf(0.45 to RoomPlace.entries, 1.6 to edge)) {
            val routes = places.flatMap { a -> places.filter { it != a }.map { listOf(a, it) } }
            val song = song(3.4, drive)
            val stay = RoomPlace.entries.parallelStream().map { it to levels(play(song, listOf(it))) }.toList().toMap()
            fun check(route: List<RoomPlace>, every: Double) {
                val out = play(song, route, every)
                val heard = levels(out)
                for (w in 50 until heard.size) {
                    // Bir vuruşluk aralıkta, uğranan yerlerin en yükseğine göre.
                    val near = w - 25..minOf(heard.lastIndex, w + 25)
                    val most = route.maxOf { place -> near.maxOf { stay.getValue(place)[it] } }
                    assertTrue("$route $drive ${(w - 50) * 20} ms: ${heard[w] - most} dB", heard[w] - most < 2.5)
                }
                if (RoomPlace.OFF !in route) assertTrue("$route tavan", out.drop(rate / 2).all { abs(it) <= PeakLimiter.CEILING + 1e-6 })
            }
            routes.parallelStream().forEach { check(it, 9.0) }
            // Hızlı hızlı gezmek.
            val random = Random(5)
            List(8) { RoomPlace.entries.shuffled(random).take(7) }.parallelStream().forEach { check(it, 0.15) }
        }
    }

    @Test fun `limiter keeps the ceiling and leaves quiet sound alone`() {
        val limiter = PeakLimiter(rate)
        val random = Random(1)
        val given = DoubleArray(rate) { i -> if (i < rate / 2) sin(i * 0.05) * 0.5 else random.nextDouble(-3.0, 3.0) }
        for (i in given.indices) {
            limiter.pass(given[i], -given[i])
            assertTrue("$i ${limiter.outLeft}", abs(limiter.outLeft) <= PeakLimiter.CEILING + 1e-6)
            if (i in limiter.delay until rate / 2 - limiter.delay) assertTrue(abs(limiter.outLeft - given[i - limiter.delay]) < 1e-9)
        }
    }
}
