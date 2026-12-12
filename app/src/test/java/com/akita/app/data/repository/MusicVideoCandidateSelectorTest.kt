package com.akita.app.data.repository

import com.akita.app.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MusicVideoCandidateSelectorTest {

    @Test
    fun prefersOfficialVideoAndRejectsAudioUploads() {
        val selected = selectMusicVideoCandidate(
            song = song,
            candidates = listOf(
                candidate("audio", "Artist Song Official Audio"),
                candidate("mv", "Artist - Song (MV)"),
                candidate("official", "Artist - Song (Official Music Video)"),
            ),
        )

        assertEquals("official", selected?.id)
    }

    @Test
    fun rejectsTopicChannelsAndCandidatesOutsideDurationWindow() {
        val selected = selectMusicVideoCandidate(
            song = song,
            candidates = listOf(
                candidate("topic", "Artist - Song (Official Music Video)", artist = "Artist - Topic"),
                candidate("too-long", "Artist - Song (Official Music Video)", durationMs = song.durationMs + 91_000),
                candidate("valid-intro", "Artist - Song (Official Music Video)", durationMs = song.durationMs + 90_000),
            ),
        )

        assertEquals("valid-intro", selected?.id)
    }

    @Test
    fun returnsNullForStaticImageStyleResultsWithoutVideoMarkers() {
        val selected = selectMusicVideoCandidate(
            song = song,
            candidates = listOf(candidate("static", "Artist - Song")),
        )

        assertNull(selected)
    }

    @Test
    fun rejectsUnrelatedOfficialVideoEvenWhenDurationMatches() {
        val selected = selectMusicVideoCandidate(
            song = song,
            candidates = listOf(
                candidate(
                    id = "wrong",
                    title = "Someone Else - Different Track (Official Music Video)",
                    artist = "Someone Else",
                ),
            ),
        )

        assertNull(selected)
    }

    @Test
    fun rejectsAnotherSongByTheSameArtistAndAlbum() {
        val selected = selectMusicVideoCandidate(
            song = song,
            candidates = listOf(
                candidate(
                    id = "other-track",
                    title = "Artist - Song B (Official Music Video)",
                ),
                candidate(
                    id = "substring",
                    title = "Artist - Songbird (Official Music Video)",
                ),
            ),
        )

        assertNull(selected)
    }

    @Test
    fun rejectsSameTitleByADifferentArtist() {
        val selected = selectMusicVideoCandidate(
            song = song,
            candidates = listOf(
                candidate(
                    id = "other-artist",
                    title = "Other Artist - Song (Official Music Video)",
                    artist = "Other Artist",
                ),
            ),
        )

        assertNull(selected)
    }

    @Test
    fun acceptsTitleWithFeaturedCreditRemoved() {
        val featuredSong = song.copy(title = "Song (feat. Guest)")
        val selected = selectMusicVideoCandidate(
            song = featuredSong,
            candidates = listOf(candidate("official", "Artist - Song (Official Music Video)")),
        )

        assertEquals("official", selected?.id)
    }

    @Test
    fun acceptsCommonOfficialVideoSuffixFormats() {
        val selected = selectMusicVideoCandidate(
            song = song,
            candidates = listOf(
                candidate(
                    id = "suffix",
                    title = "Artist - Song - Official Video HD",
                ),
            ),
        )

        assertEquals("suffix", selected?.id)
    }

    @Test
    fun acceptsParenthesizedMusicVideoMarkerWithoutArtistInTitle() {
        val selected = selectMusicVideoCandidate(
            song = song,
            candidates = listOf(
                candidate(
                    id = "mv",
                    title = "Song (M/V)",
                ),
            ),
        )

        assertEquals("mv", selected?.id)
    }

    @Test
    fun acceptsMultiWordTitleWhenArtistAlsoMatches() {
        val longSong = song.copy(title = "Midnight City Lights", artist = "Neon Artist")
        val selected = selectMusicVideoCandidate(
            song = longSong,
            candidates = listOf(
                candidate(
                    id = "official",
                    title = "Neon Artist - Midnight City Lights (Official Video)",
                    artist = "Neon Artist",
                ),
            ),
        )

        assertEquals("official", selected?.id)
    }

    @Test
    fun matchesAFeaturedArtistUsingThePrimaryArtistCredit() {
        val collaborativeSong = song.copy(
            title = "Am I Dreaming",
            artist = "Metro Boomin, A\$AP Rocky, Roisee",
        )
        val selected = selectMusicVideoCandidate(
            song = collaborativeSong,
            candidates = listOf(
                candidate(
                    id = "official",
                    title = "Am I Dreaming (Official Music Video)",
                    artist = "Metro Boomin",
                ),
            ),
        )

        assertEquals("official", selected?.id)
    }

    @Test
    fun canSelectAnExactOfficialVideoWhenDurationIsUnavailable() {
        val songWithoutDuration = song.copy(durationMs = 0L)
        val selected = selectMusicVideoCandidate(
            song = songWithoutDuration,
            candidates = listOf(
                candidate(
                    id = "official",
                    title = "Artist - Song (Official Music Video)",
                    durationMs = 0L,
                ),
            ),
        )

        assertEquals("official", selected?.id)
    }

    private fun candidate(
        id: String,
        title: String,
        artist: String = "Artist",
        durationMs: Long = song.durationMs,
    ) = Song(
        id = id,
        title = title,
        artist = artist,
        durationMs = durationMs,
        thumbnailUrl = null,
    )

    private companion object {
        val song = Song(
            id = "original",
            title = "Song",
            artist = "Artist",
            durationMs = 180_000L,
            thumbnailUrl = null,
        )
    }
}
