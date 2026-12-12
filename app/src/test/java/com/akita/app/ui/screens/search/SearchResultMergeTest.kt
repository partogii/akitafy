package com.akita.app.ui.screens.search

import com.akita.app.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchResultMergeTest {

    @Test
    fun localMatchesComeBeforeRemoteResults() {
        val local = song("local", "Local Song")
        val remote = song("remote", "Remote Song")

        val merged = mergeSearchSongs(listOf(local), listOf(remote))

        assertEquals(listOf("local", "remote"), merged.map { it.id })
    }

    @Test
    fun duplicateSongKeepsTheLocalEntry() {
        val local = song("shared", "Library copy")
        val remote = song("shared", "Remote copy")

        val merged = mergeSearchSongs(listOf(local), listOf(remote))

        assertEquals(1, merged.size)
        assertEquals("Library copy", merged.single().title)
    }

    @Test
    fun remoteOrderIsPreservedAfterLocalMatches() {
        val first = song("first", "First")
        val second = song("second", "Second")

        val merged = mergeSearchSongs(emptyList(), listOf(first, second))

        assertEquals(listOf("first", "second"), merged.map { it.id })
    }

    private fun song(id: String, title: String) = Song(
        id = id,
        title = title,
        artist = "Artist",
        durationMs = 180_000L,
        thumbnailUrl = null,
    )
}
