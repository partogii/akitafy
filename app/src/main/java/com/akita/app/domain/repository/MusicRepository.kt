package com.akita.app.domain.repository

import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.AudioStream
import com.akita.app.domain.model.ImportedPlaylist
import com.akita.app.domain.model.SearchTab
import com.akita.app.domain.model.Song
import com.akita.app.domain.model.VideoPlaybackStream
import com.akita.app.domain.source.SearchSession

/**
 * What the UI talks to. NewPipeExtractor is the primary source; the Data API key in settings is
 * an optional fallback for search only.
 */
interface MusicRepository {
    suspend fun search(query: String, tab: SearchTab): SearchSession
    suspend fun suggestions(query: String): List<String>
    suspend fun getSong(videoId: String): Song
    /** Raw watch-page related videos. Not intended as music-only autoplay recommendations. */
    suspend fun relatedSongs(videoId: String, limit: Int = 20): List<Song>
    /** Searches YouTube Music's Songs filter directly, without falling back to general video search. */
    suspend fun searchMusicSongs(query: String, limit: Int = 30): List<Song>
    /** Music-only recommendations from similar tracks/artists and Music Songs searches. */
    suspend fun recommendationsFor(seed: Song, limit: Int = 20): List<Song>

    /** Resolves a normalized genre for the song, or null when no genre is known. */
    suspend fun genreFor(song: Song): String?

    /** Returns 10-15 audio songs for the given genre. */
    suspend fun songsForGenre(genre: String, limit: Int = 15): List<Song>

    /** Last.fm similar tracks resolved to playable songs. Empty when no key is configured. */
    suspend fun lastFmSimilarSongs(seed: Song, limit: Int = 20): List<Song>
    /** Tracks found through Last.fm similar artists, resolved only from the YouTube Music Songs filter. */
    suspend fun songsFromSimilarArtists(seed: Song, limit: Int = 10): List<Song>

    suspend fun resolveStream(videoId: String, quality: AudioQuality): AudioStream

    /** Highest-quality audio-only stream for an offline download, preferring m4a then webm. */
    suspend fun resolveDownloadStream(videoId: String): AudioStream
    suspend fun resolveVideoStream(videoId: String, quality: AudioQuality): VideoPlaybackStream
    /** Finds and caches an official music-video candidate, or returns null when none qualifies. */
    suspend fun resolveMusicVideo(song: Song, quality: AudioQuality): VideoPlaybackStream?
    suspend fun trending(limit: Int = 30): List<Song>
    suspend fun importPlaylist(url: String): ImportedPlaylist
}
