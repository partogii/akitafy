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

enum class SearchHistoryType {
    QUERY,
    SONG,
    ARTIST,
    ALBUM,
}

data class SearchHistoryItem(
    val id: String,
    val type: SearchHistoryType,
    val title: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val targetUrl: String? = null,
    val videoId: String? = null,
    val durationMs: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
) {
    fun asSongOrNull(): Song? {
        if (type != SearchHistoryType.SONG || videoId.isNullOrBlank()) return null
        return Song(
            id = videoId,
            title = title,
            artist = subtitle.orEmpty(),
            durationMs = durationMs ?: 0L,
            thumbnailUrl = thumbnailUrl,
            url = targetUrl ?: "https://www.youtube.com/watch?v=$videoId",
        )
    }

    fun asArtistOrNull(): ArtistSummary? {
        if (type != SearchHistoryType.ARTIST || targetUrl.isNullOrBlank()) return null
        return ArtistSummary(
            name = title,
            url = targetUrl,
            thumbnailUrl = thumbnailUrl,
        )
    }

    fun asAlbumOrNull(): PlaylistSummary? {
        if (type != SearchHistoryType.ALBUM || targetUrl.isNullOrBlank()) return null
        return PlaylistSummary(
            url = targetUrl,
            name = title,
            uploader = subtitle,
            thumbnailUrl = thumbnailUrl,
        )
    }
}
