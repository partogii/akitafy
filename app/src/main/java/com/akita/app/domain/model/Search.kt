package com.akita.app.domain.model

enum class SearchTab(val label: String) {
    SONGS("Songs"),
    VIDEOS("Videos"),
    PLAYLISTS("Playlists"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
}

data class SearchPage(
    val songs: List<Song> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val hasMore: Boolean = false,
    val continuation: String? = null,
)

data class ArtistSummary(
    val name: String,
    val url: String,
    val thumbnailUrl: String?,
    val subscriberCount: Long? = null,
    val verified: Boolean = false,
)

data class AudioStream(
    val url: String,
    val mimeType: String?,
    val averageBitrate: Int?,
    val contentLength: Long?,
)

data class VideoPlaybackStream(
    val videoUrl: String,
    val audioUrl: String? = null,
)

data class Suggestion(val text: String, val fromHistory: Boolean = false)
