package com.akita.app.domain.repository

import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.AudioStream
import com.akita.app.domain.model.ImportedPlaylist
import com.akita.app.domain.model.SearchTab
import com.akita.app.domain.model.Song
import com.akita.app.domain.source.SearchSession

/**
 * What the UI talks to. NewPipeExtractor is the primary source; the Data API key in settings is
 * an optional fallback for search only.
 */
interface MusicRepository {
    suspend fun search(query: String, tab: SearchTab): SearchSession
    suspend fun suggestions(query: String): List<String>
    suspend fun getSong(videoId: String): Song
    suspend fun relatedSongs(videoId: String, limit: Int = 20): List<Song>
    suspend fun recommendationsFor(seed: Song, limit: Int = 20): List<Song>

    /** Resolves a normalized genre for the song, or null when no genre is known. */
    suspend fun genreFor(song: Song): String?

    /** Returns 10-15 audio songs for the given genre. */
    suspend fun songsForGenre(genre: String, limit: Int = 15): List<Song>

    /** Last.fm similar tracks resolved to playable songs. Empty when no key is configured. */
    suspend fun lastFmSimilarSongs(seed: Song, limit: Int = 20): List<Song>

    suspend fun resolveStream(videoId: String, quality: AudioQuality): AudioStream

    /** Highest-quality audio-only stream for an offline download, preferring m4a then webm. */
    suspend fun resolveDownloadStream(videoId: String): AudioStream
    suspend fun resolveVideoStream(videoId: String, quality: AudioQuality): AudioStream
    suspend fun trending(limit: Int = 30): List<Song>
    suspend fun importPlaylist(url: String): ImportedPlaylist
}
