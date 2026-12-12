package com.akita.app.playback

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.akita.app.core.YouTubeLink
import com.akita.app.domain.model.Song

enum class RepeatMode(val label: String) {
    OFF("Repeat off"),
    ALL("Repeat all"),
    ONE("Repeat one");

    companion object {
        fun fromPlayerMode(mode: Int): RepeatMode = when (mode) {
            Player.REPEAT_MODE_ALL -> ALL
            Player.REPEAT_MODE_ONE -> ONE
            else -> OFF
        }
    }

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }

    fun toPlayerMode(): Int = when (this) {
        OFF -> Player.REPEAT_MODE_OFF
        ALL -> Player.REPEAT_MODE_ALL
        ONE -> Player.REPEAT_MODE_ONE
    }
}

data class PlaybackUiState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isIdle: Boolean = true,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val sleepTimerEndsAt: Long? = null,
    val error: String? = null,
    val playbackSpeed: Float = 1.0f,
    val reverbPreset: String = "Off",
) {
    val hasNext: Boolean
        get() = currentIndex + 1 < queue.size || repeatMode != RepeatMode.OFF
    val hasPrevious: Boolean
        get() = currentIndex > 0 || positionMs > 3_000L
}

const val AKITA_STREAM_SCHEME = "akita"

const val AKITA_SKIP_TO_AUTOPLAY = "com.akita.app.action.SKIP_TO_AUTOPLAY"

fun streamUri(videoId: String): String = "$AKITA_STREAM_SCHEME://stream/$videoId"

fun videoIdFromStreamUri(uri: String): String? {
    val parsed = runCatching { uri.toUri() }.getOrNull() ?: return null
    if (parsed.scheme != AKITA_STREAM_SCHEME) return null
    return parsed.lastPathSegment?.takeIf { it.isNotBlank() }
}

private const val EXTRA_IS_LIVE = "com.akita.extra.IS_LIVE"

fun Song.toMediaItem(): MediaItem {
    val playbackId = YouTubeLink.parseSongVideoId(id, url) ?: id
    return MediaItem.Builder()
        .setMediaId(playbackId)
        .setUri(streamUri(playbackId))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setArtworkUri(thumbnailUrl?.toUri())
                .setDurationMs(durationMs)
                .setIsPlayable(true)
                .setExtras(Bundle().apply { putBoolean(EXTRA_IS_LIVE, isLive) })
                .build(),
        )
        .build()
}

fun MediaItem.toSongOrNull(): Song? {
    val videoId = mediaId.takeIf { it.isNotBlank() } ?: return null
    val metadata = mediaMetadata
    return Song(
        id = videoId,
        title = metadata.title?.toString().orEmpty().ifBlank { "Untitled" },
        artist = metadata.artist?.toString().orEmpty(),
        durationMs = metadata.durationMs?.takeIf { it > 0 } ?: 0L,
        thumbnailUrl = metadata.artworkUri?.toString(),
        url = "https://www.youtube.com/watch?v=$videoId",
        isLive = metadata.extras?.getBoolean(EXTRA_IS_LIVE) ?: false,
    )
}
