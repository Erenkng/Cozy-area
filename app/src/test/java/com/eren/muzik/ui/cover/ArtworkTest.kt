package com.eren.muzik.ui.cover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkTest {
    private val sticker = Layer(0, LayerKind.STICKER, Sticker.STAR.name, color = WHITE_INK)
    private val art = Artwork.plain(0xFFF27400.toInt(), "Uyku").add(sticker)

    @Test
    fun `kaydedilen kapak aynen geri gelir`() {
        val full = art.add(Artwork.words("İlk satır\nikinci | satır, %50 & \"tırnak\"", DARK_INK).copy(turn = -37.5f, alpha = 0.4f, x = 0.1f, extra = true))
            .add(Layer(0, LayerKind.IMAGE, ImageShape.CIRCLE.name, "ab12", hidden = true))
        assertEquals(full, Artwork.restore(full.save(), "başka ad"))
    }

    @Test
    fun `bozuk kayit cokertmez`() {
        listOf(null, "", "2", "2\n", "3\nx", "1|YOK|1|2|true|", "1|RECORD|x|2|true|", "2\n" + sticker.save()).forEach { assertNull(it, Artwork.restore(it, "ad")) }
        // Bozulan tek katman düşer, ötekiler kalır.
        assertEquals(2, Artwork.restore(art.save() + "\n9|TEXT|BOLD|%zz|1|1|0|0|0|0|1|false|false\n8|TEXT|BOLD|a|1|1|NaN|0|0|0|1|false|false", "")!!.layers.size - 1)
        assertEquals(1f, Artwork.restore(art.save().replace("|0.4|", "|7.0|"), "")!!.layers.last().size)
    }

    @Test
    fun `eski tasarim katmanlara cevrilir`() {
        val record = Artwork.restore("1|RECORD|-14935777|-1|true|", "Yolculuk")!!
        assertEquals(listOf(LayerKind.GROUND, LayerKind.TEXT), record.layers.map { it.kind })
        assertEquals("Yolculuk", record.layers.last().text)
        assertEquals(CoverPattern.RECORD.name, record.ground.style)
        val photo = Artwork.restore("1|PHOTO|-14935777|-1|false|abc", "Yolculuk")!!
        assertEquals(listOf(LayerKind.GROUND, LayerKind.IMAGE), photo.layers.map { it.kind })
        assertEquals("abc", photo.layers.last().text)
    }

    @Test
    fun `zemin silinmez, kopyalanmaz ve hep altta kalir`() {
        assertEquals(art, art.remove(art.ground.id))
        assertEquals(art, art.copy(art.ground.id))
        assertFalse(art.canMove(art.ground.id, true))
        assertFalse(art.canMove(art.layers[1].id, false))
        assertTrue(art.canMove(art.layers[1].id, true))
        val moved = art.move(art.layers[1].id, true)
        assertEquals(listOf(art.layers[0], art.layers[2], art.layers[1]), moved.layers)
        assertEquals(moved, moved.move(moved.layers.last().id, true))
        assertEquals(1, art.layers.drop(1).fold(art) { left, one -> left.remove(one.id) }.layers.size)
    }

    @Test
    fun `katman sayisi sinirli ve numaralar tekrarlanmaz`() {
        var full = art
        repeat(40) { full = full.add(sticker).copy(full.layers.last().id) }
        assertEquals(Artwork.MOST, full.layers.size)
        assertEquals(Artwork.MOST, full.layers.map { it.id }.toSet().size)
    }

    @Test
    fun `surukleme tek adimda geri alinir`() {
        val history = ArtHistory(art)
        val one = art.layers.last()
        repeat(30) { history.change(art.change(one.copy(x = it / 100f)), "parmak") }
        history.settle()
        history.change(history.now.change(one.copy(x = 0.9f)), "parmak")
        history.undo()
        assertEquals(0.29f, history.now.layers.last().x)
        history.undo()
        assertEquals(art, history.now)
        assertFalse(history.canUndo)
        history.redo()
        history.redo()
        assertEquals(0.9f, history.now.layers.last().x)
        assertFalse(history.canRedo)
        history.undo()
        history.change(art)
        // Yeni değişiklikten sonra eskisi yinelenmez.
        assertFalse(history.canRedo)
    }

    @Test
    fun `iki parmak gercek boyu buyutur, aci tur atinca dolanir`() {
        val small = sticker.copy(size = 0.2f)
        assertEquals(2f * (26f + 270f * 0.2f), 26f + 270f * grown(small, 2f), 0.01f)
        assertEquals(1f, grown(small, 50f))
        assertEquals(0f, grown(small, 0.01f))
        assertEquals(-170f, turned(190f), 0.001f)
        assertEquals(170f, turned(-190f), 0.001f)
        assertEquals(0f, straight(1.9f))
        assertEquals(40f, straight(40f))
    }

    @Test
    fun `yazi her zeminde okunur`() {
        fun light(color: Int) = listOf(16 to 0.2126, 8 to 0.7152, 0 to 0.0722).sumOf { (shift, part) -> part * Math.pow((color shr shift and 0xFF) / 255.0, 2.2) }
        for (r in 0..255 step 15) for (g in 0..255 step 15) for (b in 0..255 step 15) {
            val ground = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            val (low, high) = listOf(light(ground), light(inkOn(ground))).sorted()
            assertTrue("$r $g $b", (high + 0.05) / (low + 0.05) >= 2.5)
        }
    }
}
