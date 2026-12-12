package com.akita.app.playback

import com.akita.app.domain.model.Song
import com.akita.app.domain.util.rankRelatedSongs
import org.junit.Assert.assertEquals
import org.junit.Test

class RelatedSongSelectorTest {

    @Test
    fun `preserves relevance order while preferring distinct artists`() {
        val ranked = rankRelatedSongs(
            current = song("current", "Current", "Artist"),
            lastFm = listOf(song("different", "Different song", "Other")),
            similarArtists = emptyList(),
            musicSearch = listOf(song("same-artist", "Another song", "Artist")),
            genreSongs = emptyList(),
            excludedIds = emptySet(),
        )

        assertEquals(listOf("different", "same-artist"), ranked.map(Song::id))
    }

    @Test
    fun `does not treat missing artists as a match and excludes unusable results`() {
        val ranked = rankRelatedSongs(
            current = song("current", "Current", ""),
            lastFm = listOf(
                song("live", "Live performance", "Artist", isLive = true),
                song("current-title", "Current", "Artist"),
                song("recent", "Recent track", "Artist"),
                song("unknown-artist", "Unknown artist track", ""),
            ),
            similarArtists = emptyList(),
            musicSearch = listOf(song("other-artist", "Other track (Official Audio)", "Artist")),
            genreSongs = emptyList(),
            excludedIds = setOf("recent"),
        )

        assertEquals(listOf("unknown-artist", "other-artist"), ranked.map(Song::id))
    }

    @Test
    fun `filters ordinary videos from recommendation candidates`() {
        val ranked = rankRelatedSongs(
            current = song("current", "Current song", "Current artist"),
            lastFm = listOf(song("last-fm", "New track", "New artist")),
            similarArtists = emptyList(),
            musicSearch = listOf(
                song("vlog", "My weekend vlog", "Creator"),
                song("reaction", "Song reaction", "Reviewer"),
                song("official-audio", "New artist - New track (Official Audio)", "Label"),
                song("topic", "Another track", "Another artist - Topic"),
                song("same-artist", "Another song", "Current artist"),
            ),
            genreSongs = emptyList(),
            excludedIds = emptySet(),
        )

        assertEquals(
            listOf("last-fm", "official-audio", "topic", "same-artist"),
            ranked.map(Song::id),
        )
    }

    @Test
    fun `interleaves related artist candidates before repeats`() {
        val ranked = rankRelatedSongs(
            current = song("current", "Current song", "Current artist"),
            lastFm = listOf(
                song("same-1", "Same artist song 1", "Same artist"),
                song("same-2", "Same artist song 2", "Same artist"),
            ),
            similarArtists = listOf(
                song("related-1", "Related artist song 1", "Related artist 1"),
                song("related-2", "Related artist song 2", "Related artist 2"),
            ),
            musicSearch = emptyList(),
            genreSongs = listOf(song("genre-1", "Genre song 1", "Genre artist")),
            excludedIds = emptySet(),
        )

        assertEquals(
            listOf("same-1", "related-1", "related-2", "genre-1", "same-2"),
            ranked.map(Song::id),
        )
    }

    @Test
    fun `filters non-music titles from candidate sources`() {
        val ranked = rankRelatedSongs(
            current = song("current", "Current song", "Current artist"),
            lastFm = emptyList(),
            similarArtists = emptyList(),
            musicSearch = listOf(
                song("vlog", "Artist vlog", "Artist"),
                song("podcast", "Artist podcast episode", "Artist"),
                song("valid", "Valid track", "Artist"),
            ),
            genreSongs = emptyList(),
            excludedIds = emptySet(),
        )

        assertEquals(listOf("valid"), ranked.map(Song::id))
    }

    private fun song(
        id: String,
        title: String,
        artist: String,
        isLive: Boolean = false,
        durationMs: Long = 180_000L,
    ) = Song(
        id = id,
        title = title,
        artist = artist,
        durationMs = durationMs,
        thumbnailUrl = null,
        isLive = isLive,
    )
}
