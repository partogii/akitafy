package com.akita.app.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleCleanerTest {

    @Test
    fun `removes official video and lyrics brackets`() {
        assertEquals(
            "Blinding Lights",
            TitleCleaner.cleanTitle("Blinding Lights (Official Video)"),
        )
        assertEquals(
            "Blinding Lights",
            TitleCleaner.cleanTitle("Blinding Lights [Lyrics]"),
        )
        assertEquals(
            "Blinding Lights",
            TitleCleaner.cleanTitle("Blinding Lights (Official Music Video) [4K]"),
        )
    }

    @Test
    fun `removes featuring credits from the title`() {
        val cleaned = TitleCleaner.cleanTitle("Sunflower (feat. Swae Lee)")
        assertEquals("Sunflower", cleaned)
    }

    @Test
    fun `removes non-noise brackets`() {
        assertEquals(
            "Song (Live at Wembley)",
            TitleCleaner.cleanTitle("Song (Live at Wembley)"),
        )
    }

    @Test
    fun `cleans channel suffixes`() {
        assertEquals("Drake", TitleCleaner.cleanArtist("Drake - Topic"))
        assertEquals("Taylor Swift", TitleCleaner.cleanArtist("Taylor Swift VEVO"))
        assertEquals("The Weeknd", TitleCleaner.cleanArtist("The Weeknd Official"))
    }

    @Test
    fun `splits artist and title when the channel matches`() {
        val (artist, title) = TitleCleaner.splitArtistTitle(
            "Pink Floyd - Comfortably Numb (Official Audio)",
            "Pink Floyd",
        )
        assertEquals("Pink Floyd", artist)
        assertEquals("Comfortably Numb", title)
    }

    @Test
    fun `keeps channel artist when title has no separator`() {
        val (artist, title) = TitleCleaner.splitArtistTitle(
            "Comfortably Numb [Remastered]",
            "Pink Floyd - Topic",
        )
        assertEquals("Pink Floyd", artist)
        assertEquals("Comfortably Numb", title)
    }

    @Test
    fun `does not split on hyphens inside song names`() {
        val (_, title) = TitleCleaner.splitArtistTitle(
            "Twenty-One Pilots - Stressed Out",
            "Twenty One Pilots",
        )
        assertEquals("Stressed Out", title)
    }

    @Test
    fun `normalisation strips punctuation and case`() {
        assertEquals("dont stop me now", TitleCleaner.normalized("Don't Stop Me Now!"))
        assertFalse(TitleCleaner.normalized("A.B").contains("."))
        assertTrue(TitleCleaner.normalized("  Hey   Jude ").startsWith("hey"))
    }
}
