package com.akita.app.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun `parses simple timestamps`() {
        val lrc = """
            [00:12.50]First line
            [00:15.00]Second line
            [01:02.25]Third line
        """.trimIndent()

        val lines = LrcParser.parse(lrc)

        assertEquals(3, lines.size)
        assertEquals(12_500L, lines[0].timeMs)
        assertEquals("First line", lines[0].text)
        assertEquals(15_000L, lines[1].timeMs)
        assertEquals(62_250L, lines[2].timeMs)
    }

    @Test
    fun `supports several timestamps on one line`() {
        val lines = LrcParser.parse("[00:10.00][01:10.00]Chorus")
        assertEquals(2, lines.size)
        assertEquals(10_000L, lines[0].timeMs)
        assertEquals(70_000L, lines[1].timeMs)
        assertEquals("Chorus", lines[1].text)
    }

    @Test
    fun `ignores metadata and untimed text`() {
        val lrc = """
            [ar:Some Artist]
            [ti:Some Song]
            just some plain text
            [00:02.00]Hello
        """.trimIndent()

        val lines = LrcParser.parse(lrc)
        assertEquals(1, lines.size)
        assertEquals("Hello", lines[0].text)
    }

    @Test
    fun `sorts lines by time`() {
        val lines = LrcParser.parse("[00:20.00]B\n[00:10.00]A")
        assertEquals(listOf("A", "B"), lines.map { it.text })
    }

    @Test
    fun `active line index finds the current line`() {
        val lines = LrcParser.parse("[00:10.00]A\n[00:20.00]B\n[00:30.00]C")
        assertEquals(-1, LrcParser.activeLineIndex(lines, 5_000))
        assertEquals(0, LrcParser.activeLineIndex(lines, 10_000))
        assertEquals(1, LrcParser.activeLineIndex(lines, 25_000))
        assertEquals(2, LrcParser.activeLineIndex(lines, 99_000))
    }

    @Test
    fun `applies user offset without negative times`() {
        val lines = LrcParser.parse("[00:10.00]A\n[00:20.00]B")
        val shifted = LrcParser.applyOffset(lines, 2_000)
        assertEquals(12_000L, shifted[0].timeMs)

        val negative = LrcParser.applyOffset(lines, -20_000)
        assertTrue(negative.all { it.timeMs >= 0L })
    }

    @Test
    fun `format round trips through parser`() {
        val lines = LrcParser.parse("[00:01.50]A\n[01:02.25]B")
        val formatted = LrcParser.format(lines)
        val reparsed = LrcParser.parse(formatted)
        assertEquals(lines, reparsed)
    }

    @Test
    fun `reads offset metadata`() {
        assertEquals(500L, LrcParser.parseOffset("[offset:+500]\n[00:01.00]Hi"))
        assertEquals(-250L, LrcParser.parseOffset("[offset:-250]"))
        assertEquals(0L, LrcParser.parseOffset(null))
    }
}
