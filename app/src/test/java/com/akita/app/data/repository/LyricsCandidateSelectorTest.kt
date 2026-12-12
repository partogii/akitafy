package com.akita.app.data.repository

import com.akita.app.domain.model.Song
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsCandidateSelectorTest {
    private val song = Song(
        id = "song-1",
        title = "Kanye West - Heartless (Official Video)",
        artist = "Kanye West",
        durationMs = 211_000L,
        thumbnailUrl = null,
        url = "https://youtube.com/watch?v=song-1",
    )

    @Test
    fun rejectsSameTitleByDifferentArtist() {
        assertNull(
            LyricsCandidateSelector.score(
                song = song,
                candidateTitle = "Heartless",
                candidateArtist = "The Weeknd",
                candidateDurationMs = 211_000L,
                hasSyncedLyrics = true,
            ),
        )
    }

    @Test
    fun acceptsCleanedTitleAndMatchingArtist() {
        assertNotNull(
            LyricsCandidateSelector.score(
                song = song,
                candidateTitle = "Heartless",
                candidateArtist = "Kanye West",
                candidateDurationMs = 211_000L,
                hasSyncedLyrics = true,
            ),
        )
    }

    @Test
    fun rejectsCreditOnlyLyrics() {
        assertFalse(LyricsCandidateSelector.hasUsableLyrics("[00:00.00]Produced by: Mike Dean"))
        assertFalse(LyricsCandidateSelector.hasUsableLyrics("[ar:Kanye West]\n[ti:Heartless]"))
        assertTrue(LyricsCandidateSelector.hasUsableLyrics("[00:01.00]I can't stop this feeling"))
    }

    @Test
    fun removesCreditHeadersButKeepsLyrics() {
        assertTrue(
            LyricsCandidateSelector.cleanLyrics(
                "Produced by: Mike Dean\n[00:01.00]I can't stop this feeling",
            )!!.contains("I can't stop this feeling"),
        )
    }

    @Test
    fun cacheMatchRequiresBothTitleAndArtist() {
        assertTrue(LyricsCandidateSelector.matches(song, "Heartless", "Kanye West"))
        assertFalse(LyricsCandidateSelector.matches(song, "Heartless", "The Weeknd"))
        assertFalse(LyricsCandidateSelector.matches(song, "Heartless", "Kanye"))
    }
}
