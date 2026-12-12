package com.akita.app.domain.source

import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.AudioStream
import com.akita.app.domain.model.ImportedPlaylist
import com.akita.app.domain.model.SearchPage
import com.akita.app.domain.model.SearchTab
import com.akita.app.domain.model.Song
import com.akita.app.domain.model.VideoPlaybackStream

/**
 * Catalog abstraction. NewPipeExtractor is one implementation ([com.akita.app.data.remote.NewPipeMusicSource]);
 * the YouTube Data API is an optional second one. Nothing above this interface knows about either.
 */
interface MusicSource {
    val id: String
    val displayName: String

    /** Opens a paged search. Call [SearchSession.loadMore] with the result until [SearchSession.hasMore] is false. */
    suspend fun search(query: String, tab: SearchTab): SearchSession

    suspend fun suggestions(query: String): List<String>

    suspend fun getSong(videoId: String): Song

    /** Raw YouTube "related videos"; they may include non-music video results. */
    suspend fun relatedSongs(videoId: String, limit: Int = 20): List<Song>

    /** Resolves a fresh, playable audio-only stream URL. */
    suspend fun resolveStream(videoId: String, quality: AudioQuality): AudioStream

    /** Resolves the best audio-only stream for a download, preferring m4a then webm. */
    suspend fun resolveDownloadStream(videoId: String): AudioStream

    /** Reads the raw video tags, used as a genre fallback when Last.fm is unavailable. */
    suspend fun videoTags(videoId: String): List<String>

    /** Resolves fresh video and, when needed, separate audio stream URLs. */
    suspend fun resolveVideoStream(videoId: String, quality: AudioQuality): VideoPlaybackStream

    suspend fun importPlaylist(url: String): ImportedPlaylist

    suspend fun trending(limit: Int = 30): List<Song>
}

interface SearchSession {
    val hasMore: Boolean
    suspend fun loadMore(): SearchPage
}
