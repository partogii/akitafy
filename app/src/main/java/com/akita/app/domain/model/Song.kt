package com.akita.app.domain.model

import kotlinx.serialization.Serializable

/**
 * A playable track in the Akitafy catalog. [id] is the YouTube video id, which is the
 * stable identity used everywhere (Room, queues, downloads, lyrics cache).
 */
@Serializable
data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val thumbnailUrl: String?,
    val url: String = "https://www.youtube.com/watch?v=$id",
    val isLive: Boolean = false,
) {
    val durationLabel: String
        get() = formatDuration(durationMs)

    val displayArtist: String
        get() = artist.ifBlank { "Unknown artist" }
}

data class RecommendationSection(
    val seed: Song,
    val songs: List<Song>,
)

data class GenreSection(
    val genre: String,
    val songs: List<Song>,
    val playCount: Int = 0,
)

data class Playlist(
    val id: Long,
    val name: String,
    val coverUri: String? = null,
    val songCount: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

data class PlaylistWithSongs(
    val playlist: Playlist,
    val songs: List<Song>,
)

data class PlaylistSummary(
    val url: String,
    val name: String,
    val uploader: String?,
    val thumbnailUrl: String?,
    val itemCount: Long? = null,
)

data class ImportedPlaylist(
    val name: String,
    val description: String?,
    val thumbnailUrl: String?,
    val songs: List<Song>,
)

fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "--:--"
    val totalSeconds = durationMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
