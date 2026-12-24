package com.eren.muzik.youtube

import com.eren.muzik.testRows
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class LinkParserTest(private val text: String, private val video: String, private val playlist: String) {
    @Test
    fun parse() {
        assertEquals(text, video, LinkParser.videoId(text).orEmpty())
        assertEquals(text, playlist, LinkParser.playlistId(text).orEmpty())
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters
        fun rows() = testRows("link.tsv")
    }
}
