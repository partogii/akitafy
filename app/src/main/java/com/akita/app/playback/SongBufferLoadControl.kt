package com.akita.app.playback

import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.upstream.DefaultAllocator

private const val MIN_BUFFER_MS = 15_000
private const val MAX_BUFFER_MS = 180_000
private const val BUFFER_FOR_PLAYBACK_MS = 2_500
private const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 5_000

/**
 * Buffers aggressively ahead and keeps everything already streamed for the current song.
 *
 * YouTube audio is delivered as a progressive stream (not HLS/DASH), so the load control is the
 * place that controls how far ahead ExoPlayer reads. The back-buffer is raised to the current
 * song's duration, which is what stops a backward seek from opening a second network request:
 * once the bytes are in the back buffer they are served from memory.
 */
class SongBufferLoadControl : DefaultLoadControl(
    DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE),
    MIN_BUFFER_MS,
    MAX_BUFFER_MS,
    BUFFER_FOR_PLAYBACK_MS,
    BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
    DefaultLoadControl.DEFAULT_TARGET_BUFFER_BYTES,
    true,
    MAX_BUFFER_MS,
    true,
) {

    @Volatile
    private var songDurationMs: Int = MAX_BUFFER_MS

    /** Called whenever the current media item (or its duration) becomes known. */
    fun setSongDuration(durationMs: Long) {
        if (durationMs <= 0L) return
        songDurationMs = durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    override fun getBackBufferDurationUs(playerId: PlayerId): Long =
        maxOf(MAX_BUFFER_MS, songDurationMs).toLong() * 1_000L

    override fun retainBackBufferFromKeyframe(playerId: PlayerId): Boolean = true
}
