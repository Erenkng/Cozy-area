package com.eren.muzik.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CoverRecipeTest {
    private val names = List(20_000) { "Liste $it" }.map(CoverRecipe::of)

    @Test
    fun `ayni ad hep ayni kapagi, baska ad baskasini alir`() {
        assertEquals(CoverRecipe.of("Yağmurlu gün"), CoverRecipe.of("  yağmurlu GÜN "))
        assertNotEquals(CoverRecipe.of("Yağmurlu gün"), CoverRecipe.of("Yağmurlu gece"))
        assertEquals(names.size, names.distinct().size)
    }

    @Test
    fun `her katmanin her cesidi cikar, hicbiri kayrilmaz`() {
        listOf(CoverRecipe::ground, CoverRecipe::line, CoverRecipe::speck).forEach { part ->
            val times = names.groupingBy(part).eachCount()
            assertEquals((0 until CoverRecipe.MANY).toSet(), times.keys)
            assertTrue(times.values.toString(), times.values.all { it in 40..130 })
        }
    }

    @Test
    fun `iki yuz elli parcanin hicbiri otekinin aynisi degil`() {
        for (families in listOf(CoverRecipe.FAMILIES, CoverRecipe.ELEMENTS)) for (family in 0 until families) {
            val all = (family until CoverRecipe.MANY step families).map { CoverRecipe.measures(it, families) }
            assertTrue(all.all { m -> m.size == 8 && m.all { it in 0f..1f } })
            for (i in all.indices) for (k in 0 until i) assertTrue("$family $i $k", all[i].indices.sumOf { abs(all[i][it] - all[k][it]).toDouble() } > 0.6)
        }
    }

    @Test
    fun `renkler koyudan aciga siralanir ve hepsi gecerlidir`() {
        fun light(color: Int) = listOf(16 to 0.2126, 8 to 0.7152, 0 to 0.0722).sumOf { (shift, part) -> part * Math.pow((color shr shift and 0xFF) / 255.0, 2.2) }
        names.take(4_000).forEach { recipe ->
            assertEquals(4, recipe.colors.size)
            assertTrue(recipe.colors.all { it ushr 24 == 0xFF })
            val lights = recipe.colors.map(::light)
            assertEquals("$recipe", lights.sorted(), lights)
            // Öğe zeminden, ışık ana renkten ayrılır.
            assertTrue("$recipe $lights", (lights[3] + 0.05) / (lights[1] + 0.05) > 2.6 && (lights[2] + 0.05) / (lights[0] + 0.05) > 4)
        }
    }

    @Test
    fun `kayit geri gelir, bozugu alinmaz`() {
        names.take(200).forEach { assertEquals(it, CoverRecipe.restore(it.save())) }
        val off = names[0].copy(line = CoverRecipe.OFF, speckForce = 0.3f, elementSize = 0.8f)
        assertEquals(off, CoverRecipe.restore(off.save()))
        listOf("", "1_2_3", "250_1_1_1_0.5_1_0.5_1_1_1", "1_1_1_1_1.5_1_0.5_1_1_1", "1_1_1_1_0.5_9_0.5_1_1_1", "a_1_1_1_0.5_1_0.5_1_1_1", "1_1_1_1_NaN_1_0.5_1_1_1", "1_1_1_1_0.5_1_0.5_1_1_2").forEach { assertNull(it, CoverRecipe.restore(it)) }
    }

    @Test
    fun `addan cikan kapakta sekil yoktur, bos ad da kapak verir`() {
        assertTrue(names.all { it.element == CoverRecipe.OFF })
        assertNotEquals(CoverRecipe.of(""), CoverRecipe.of("Haftanın keşfi"))
        assertNotEquals(CoverRecipe.of("Haftanın keşfi"), CoverRecipe.of("Yeni çıkanlar karışımı"))
    }
}
