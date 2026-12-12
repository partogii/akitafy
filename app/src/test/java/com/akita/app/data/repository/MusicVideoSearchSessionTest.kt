package com.akita.app.data.repository

import com.akita.app.domain.model.SearchPage
import com.akita.app.domain.model.Song
import com.akita.app.domain.source.SearchSession
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicVideoSearchSessionTest {

    @Test
    fun consumesBufferedFirstPageEvenWhenThereAreNoMorePages() = runBlocking {
        val firstPageSong = Song(
            id = "video-id",
            title = "Artist - Song (Official Music Video)",
            artist = "Artist",
            durationMs = 180_000L,
            thumbnailUrl = null,
        )
        val session = object : SearchSession {
            override val hasMore: Boolean = false
            override suspend fun loadMore() = SearchPage(songs = listOf(firstPageSong))
        }

        assertEquals(
            listOf(firstPageSong),
            loadVideoCandidatePages(session, maxPages = 2),
        )
    }
}
