package com.nexura.music.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsParserTest {
    @Test
    fun parsesLrcTimestampsAndMultipleTimesOnOneLine() {
        val lines = LyricsParser.parse("[00:01.20]First line\n[00:02.30][00:03.40]Second line")
        assertEquals(3, lines.size)
        assertEquals(1200L, lines[0].timeMs)
        assertEquals(2300L, lines[1].timeMs)
        assertEquals(3400L, lines[2].timeMs)
        assertEquals("Second line", lines[2].text)
    }

    @Test
    fun keepsPlainTextWhenNoTimestampsAreProvided() {
        val lines = LyricsParser.parse("First line\n\nSecond line")
        assertEquals(listOf("First line", "Second line"), lines.map { it.text })
        assertEquals(null, lines.first().timeMs)
    }

    @Test
    fun selectsLineMatchingPlaybackPosition() {
        val lines = LyricsParser.parse("[00:01.00]One\n[00:03.00]Two")
        assertEquals(-1, LyricsParser.activeLine(lines, 500L))
        assertEquals(0, LyricsParser.activeLine(lines, 1500L))
        assertEquals(1, LyricsParser.activeLine(lines, 3500L))
    }
}
