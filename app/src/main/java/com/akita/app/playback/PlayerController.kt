package com.akita.app.playback

import android.content.ComponentName
import android.content.Context
import android.media.audiofx.PresetReverb
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.akita.app.core.userMessage
import com.akita.app.domain.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App-side handle for the playback service. All UI goes through this class; it owns the
 * MediaController connection and mirrors player state into a Flow.
 */
@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playbackMessages: PlaybackMessages,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    init {
        scope.launch {
            playbackMessages.message.collect { text ->
                if (text != null) {
                    _state.update { it.copy(error = text) }
                    playbackMessages.clear()
                }
            }
        }
    }

    private var controller: MediaController? = null
    private var connecting = false
    private val pendingActions = ArrayDeque<(MediaController) -> Unit>()
    private var ticker: Job? = null
    private var sleepTimer: Job? = null
    private var reverb: PresetReverb? = null
    private var reverbPreset: String = "Off"
    private var volumeBeforeVideoMute: Float? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refresh()
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(error = error.userMessage()) }
        }

        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            _state.update { it.copy(error = null) }
            refresh()
        }
    }

    fun connect() {
        if (controller != null || connecting) return
        connecting = true
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                connecting = false
                val connected = runCatching { future.get() }.getOrNull()
                if (connected == null) {
                    _state.update { it.copy(error = "Playback service is unavailable.") }
                    return@addListener
                }
                controller = connected
                connected.addListener(listener)
                while (pendingActions.isNotEmpty()) {
                    pendingActions.removeFirst().invoke(connected)
                }
                refresh()
                startTicker()
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun release() {
        ticker?.cancel()
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }

    // ---------------------------------------------------------------- queue & transport

    fun playQueue(songs: List<Song>, startIndex: Int, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        withController { controller ->
            // Save current playback speed before resetting media items
            val currentSpeed = controller.playbackParameters.speed
            val index = startIndex.coerceIn(0, songs.lastIndex)
            controller.setMediaItems(songs.map { it.toMediaItem() }, index, 0L)
            controller.shuffleModeEnabled = shuffle
            // Restore playback speed after media items are set
            controller.playbackParameters = androidx.media3.common.PlaybackParameters(currentSpeed, currentSpeed)
            controller.prepare()
            controller.play()
        }
    }

    fun playSong(song: Song) = playQueue(listOf(song), 0)

    fun playNext(song: Song) {
        withController { controller ->
            val index = (controller.currentMediaItemIndex + 1).coerceIn(0, controller.mediaItemCount)
            controller.addMediaItem(index, song.toMediaItem())
            if (controller.mediaItemCount == 1) {
                controller.prepare()
            }
        }
    }

    fun addToQueue(song: Song) {
        withController { controller ->
            controller.addMediaItem(song.toMediaItem())
            if (controller.mediaItemCount == 1) controller.prepare()
        }
    }

    fun togglePlayPause() {
        withController { controller ->
            if (controller.isPlaying) {
                controller.pause()
            } else {
                if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                    controller.prepare()
                }
                controller.play()
            }
        }
    }

    fun play() = withController { controller ->
        if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
            controller.prepare()
        }
        controller.play()
    }

    fun setAudioMuted(muted: Boolean) = withController { controller ->
        if (muted) {
            if (volumeBeforeVideoMute == null) volumeBeforeVideoMute = controller.volume
            controller.volume = 0f
        } else {
            volumeBeforeVideoMute?.let { controller.volume = it }
            volumeBeforeVideoMute = null
        }
    }

    fun next() {
        withController { controller ->
            when {
                controller.mediaItemCount == 0 -> Unit
                controller.hasNextMediaItem() -> {
                    controller.seekToNextMediaItem()
                    if (!controller.isPlaying) controller.play()
                }
                else -> controller.sendCustomCommand(
                    SessionCommand(AKITA_SKIP_TO_AUTOPLAY, Bundle.EMPTY),
                    Bundle.EMPTY,
                )
            }
        }
    }

    fun previous() {
        withController { controller ->
            if (controller.currentPosition > 3_000L) {
                controller.seekTo(0L)
            } else if (controller.currentMediaItemIndex > 0) {
                controller.seekToPreviousMediaItem()
            } else {
                controller.seekTo(0L)
            }
            if (!controller.isPlaying && controller.playbackState != Player.STATE_IDLE) {
                controller.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        withController { it.seekTo(positionMs.coerceAtLeast(0L)) }
    }

    fun setShuffle(enabled: Boolean) {
        withController { it.shuffleModeEnabled = enabled }
    }

    fun toggleShuffle() {
        withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun cycleRepeat() {
        withController { it.repeatMode = RepeatMode.fromPlayerMode(it.repeatMode).next().toPlayerMode() }
    }

    fun moveQueueItem(from: Int, to: Int) {
        withController { controller ->
            if (from in 0 until controller.mediaItemCount && to in 0 until controller.mediaItemCount) {
                controller.moveMediaItem(from, to)
            }
        }
    }

    fun removeQueueItem(index: Int) {
        withController { controller ->
            if (index in 0 until controller.mediaItemCount) {
                controller.removeMediaItem(index)
            }
        }
    }

    fun clearQueue() {
        withController { controller ->
            controller.stop()
            controller.clearMediaItems()
        }
        _state.update { it.copy(currentSong = null, queue = emptyList(), positionMs = 0, isPlaying = false) }
    }

    fun skipToQueueItem(index: Int) {
        withController { controller ->
            if (index in 0 until controller.mediaItemCount) {
                controller.seekTo(index, 0L)
                controller.play()
            }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 2.5f)
        withController { it.playbackParameters = PlaybackParameters(clamped, clamped) }
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun setReverbPreset(preset: String) {
        reverbPreset = preset
        AudioEffects.reverbPreset = preset
        AudioEffects.apply?.invoke(preset)
        _state.update { it.copy(reverbPreset = preset) }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    // ---------------------------------------------------------------- sleep timer

    fun setSleepTimer(minutes: Int) {
        sleepTimer?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(sleepTimerEndsAt = null) }
            return
        }
        val endsAt = System.currentTimeMillis() + minutes * 60_000L
        _state.update { it.copy(sleepTimerEndsAt = endsAt) }
        sleepTimer = scope.launch {
            delay(minutes * 60_000L)
            withController { it.pause() }
            _state.update { it.copy(sleepTimerEndsAt = null) }
        }
    }

    // ---------------------------------------------------------------- internals

    private fun withController(block: (MediaController) -> Unit) {
        val current = controller
        if (current != null) {
            runCatching { block(current) }
        } else {
            pendingActions.addLast(block)
            connect()
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                delay(500)
                val current = controller ?: continue
                if (current.isPlaying) {
                    _state.update {
                        it.copy(
                            positionMs = current.currentPosition.coerceAtLeast(0L),
                            bufferedMs = current.bufferedPosition.coerceAtLeast(0L),
                            durationMs = current.duration.takeIf { duration -> duration > 0 }
                                ?: it.durationMs,
                        )
                    }
                }
            }
        }
    }

    private fun refresh() {
        val current = controller ?: return
        val queue = buildList {
            for (index in 0 until current.mediaItemCount) {
                current.getMediaItemAt(index).toSongOrNull()?.let { add(it) }
            }
        }
        val song = current.currentMediaItem?.toSongOrNull()
        val duration = current.duration.takeIf { it > 0 } ?: song?.durationMs ?: 0L
        _state.update {
            it.copy(
                currentSong = song,
                queue = queue,
                currentIndex = current.currentMediaItemIndex.coerceAtLeast(0),
                isPlaying = current.isPlaying,
                isBuffering = current.playbackState == Player.STATE_BUFFERING,
                isIdle = current.playbackState == Player.STATE_IDLE,
                positionMs = current.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                bufferedMs = current.bufferedPosition.coerceAtLeast(0L),
                shuffle = current.shuffleModeEnabled,
                repeatMode = RepeatMode.fromPlayerMode(current.repeatMode),
                playbackSpeed = current.playbackParameters.speed,
            )
        }
    }
}
