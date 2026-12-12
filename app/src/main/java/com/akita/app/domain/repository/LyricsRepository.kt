package com.akita.app.domain.repository

import com.akita.app.domain.model.Lyrics
import com.akita.app.domain.model.Song
import kotlinx.coroutines.flow.Flow

interface LyricsRepository {
    /** Cached lyrics only — cheap enough to observe from the player. */
    fun observeLyrics(songId: String): Flow<Lyrics?>

    /**
     * Returns cached lyrics, or fetches from LRCLIB when [forceRefresh] is true or nothing is
     * cached. Songs with no match come back as [Lyrics.unavailable].
     */
    suspend fun getLyrics(
        song: Song,
        forceRefresh: Boolean = false,
        includeTranslation: Boolean = true,
    ): Lyrics

    suspend fun setOffset(songId: String, offsetMs: Long)
    suspend fun clear(songId: String)
}
