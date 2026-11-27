package com.akita.app.domain.model

enum class SearchTab(val label: String) {
    SONGS("Songs"),
    VIDEOS("Videos"),
    PLAYLISTS("Playlists"),
}

data class SearchPage(
    val songs: List<Song> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val hasMore: Boolean = false,
    val continuation: String? = null,
)

data class AudioStream(
    val url: String,
    val mimeType: String?,
    val averageBitrate: Int?,
    val contentLength: Long?,
)

data class Suggestion(val text: String, val fromHistory: Boolean = false)
