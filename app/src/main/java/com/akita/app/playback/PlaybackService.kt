package com.akita.app.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.core.net.toUri
import com.akita.app.MainActivity
import com.akita.app.data.local.QueueDao
import com.akita.app.data.local.SongDao
import com.akita.app.data.local.entity.QueueItemEntity
import com.akita.app.data.local.entity.QueueStateEntity
import com.akita.app.data.local.toDomain
import com.akita.app.data.local.toEntity
import com.akita.app.domain.model.AppSettings
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.LibraryRepository
import com.akita.app.domain.repository.MusicRepository
import com.akita.app.domain.util.rankRelatedSongs
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.util.Log
import java.io.File
import java.io.IOException
import javax.inject.Inject

@android.annotation.SuppressLint("UnsafeOptInUsageError")
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject lateinit var streamUrlProvider: StreamUrlProvider
    @Inject lateinit var queueDao: QueueDao
    @Inject lateinit var songDao: SongDao
    @Inject lateinit var libraryRepository: LibraryRepository
    @Inject lateinit var downloadRepository: com.akita.app.domain.repository.DownloadRepository
    @Inject lateinit var settingsRepository: com.akita.app.domain.repository.SettingsRepository
    @Inject lateinit var musicRepository: MusicRepository
    @Inject lateinit var playbackMessages: PlaybackMessages
    @Inject lateinit var streamAudioCache: StreamAudioCache

    private lateinit var player: ExoPlayer
    private lateinit var mediaSession: MediaSession
    private lateinit var loadControl: SongBufferLoadControl
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var saveJob: Job? = null
    private var positionJob: Job? = null
    private var autoplayJob: Job? = null
    private var retryCount = 0
    private var restored = false
    private var equalizer: android.media.audiofx.Equalizer? = null
    private var reverb: android.media.audiofx.PresetReverb? = null

    /** Songs heard during this service session, used to keep autoplay from repeating. */
    private val playedSongIds = LinkedHashSet<String>()

    /** The song id for which we have already queued related tracks, to avoid duplicate fetches. */
    private var queuedRelatedFor: String? = null
    private var queueRelatedJob: Job? = null
    private var streamPrefetchJob: Job? = null
    private var streamPrefetchId: String? = null

    override fun onCreate() {
        super.onCreate()
        player = buildPlayer()
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(openAppIntent())
            .setCallback(sessionCallback)
            .build()
        player.addListener(playerListener)
        AudioEffects.apply = { applyReverb(it) }
        applyReverb(AudioEffects.reverbPreset)
        restoreQueue()
        startPositionSaver()
        observeSettings()
    }

    private fun buildPlayer(): ExoPlayer {
        val upstream = DefaultDataSource.Factory(this)
        val cachedUpstream = streamAudioCache.dataSourceFactory(upstream)
        val resolving = ResolvingDataSource.Factory(cachedUpstream) { dataSpec ->
            val videoId = dataSpec.uri.lastPathSegment
                ?: throw IOException("Invalid stream URI: ${dataSpec.uri}")
            val local = kotlinx.coroutines.runBlocking { downloadRepository.localAudioPath(videoId) }
            if (local != null) {
                // Downloaded songs always play from the file stored in Room, never from YouTube.
                dataSpec.buildUpon()
                    .setUri(Uri.fromFile(File(local)))
                    .setKey("akita-local-$videoId")
                    .build()
            } else {
                dataSpec.buildUpon()
                    .setUri(streamUrlProvider.resolveBlocking(videoId).toUri())
                    .setKey(streamUrlProvider.cacheKey(videoId))
                    .build()
            }
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(resolving)
        loadControl = SongBufferLoadControl()
        return ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Stop playback when app is closed from recent tasks
        stopSelf()
    }

    override fun onDestroy() {
        saveJob?.cancel()
        positionJob?.cancel()
        val snapshot = snapshotQueue()
        runCatching {
            kotlinx.coroutines.runBlocking(Dispatchers.IO) { writeSnapshot(snapshot) }
        }
        mediaSession.release()
        player.removeListener(playerListener)
        equalizer?.release()
        equalizer = null
        player.release()
        scope.cancel()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- session resumption

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(SessionCommand(AKITA_SKIP_TO_AUTOPLAY, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == AKITA_SKIP_TO_AUTOPLAY) {
                skipOrAutoplay(notifyWhenUnavailable = true)
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
        ): com.google.common.util.concurrent.ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            scope.launch {
                future.set(withContext(Dispatchers.IO) { loadSavedQueue() })
            }
            return future
        }
    }

    private fun restoreQueue() {
        scope.launch {
            val restoredQueue = withContext(Dispatchers.IO) { loadSavedQueue() }
            if (restoredQueue.mediaItems.isNotEmpty() && player.mediaItemCount == 0) {
                player.setMediaItems(
                    restoredQueue.mediaItems,
                    restoredQueue.startIndex,
                    restoredQueue.startPositionMs,
                )
                val state = withContext(Dispatchers.IO) { queueDao.state() }
                player.shuffleModeEnabled = state?.shuffleEnabled ?: false
                player.repeatMode = state?.repeatMode ?: Player.REPEAT_MODE_OFF
            }
            restored = true
        }
    }

    private suspend fun loadSavedQueue(): MediaSession.MediaItemsWithStartPosition {
        val items = queueDao.items()
        if (items.isEmpty()) {
            return MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
        }
        val songs = songDao.getByIds(items.map { it.songId }).associateBy { it.id }
        val mediaItems = items.mapNotNull { item -> songs[item.songId]?.toDomain()?.toMediaItem() }
        val state = queueDao.state()
        val startIndex = (state?.currentIndex ?: 0).coerceIn(0, (mediaItems.size - 1).coerceAtLeast(0))
        return MediaSession.MediaItemsWithStartPosition(
            mediaItems,
            startIndex,
            state?.positionMs ?: 0L,
        )
    }

    // ---------------------------------------------------------------- persistence

    private fun startPositionSaver() {
        positionJob = scope.launch {
            while (true) {
                delay(5_000)
                if (player.isPlaying) {
                    val index = player.currentMediaItemIndex
                    val position = player.currentPosition
                    val shuffle = player.shuffleModeEnabled
                    val repeat = player.repeatMode
                    withContext(Dispatchers.IO) {
                        queueDao.saveState(
                            QueueStateEntity(
                                currentIndex = index,
                                positionMs = position,
                                shuffleEnabled = shuffle,
                                repeatMode = repeat,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun scheduleSave(delayMs: Long = 700L) {
        if (!restored) return
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(delayMs)
            persistQueueNow()
        }
    }

    private suspend fun persistQueueNow() {
        writeSnapshot(snapshotQueue())
    }

    private fun snapshotQueue(): QueueSnapshot {
        val count = player.mediaItemCount
        val items = ArrayList<QueueItemEntity>(count)
        val songs = ArrayList<com.akita.app.data.local.entity.SongEntity>(count)
        for (index in 0 until count) {
            val song = player.getMediaItemAt(index).toSongOrNull() ?: continue
            songs += song.toEntity()
            items += QueueItemEntity(position = index, songId = song.id)
        }
        val state = QueueStateEntity(
            currentIndex = player.currentMediaItemIndex.coerceAtLeast(0),
            positionMs = player.currentPosition.coerceAtLeast(0),
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
        )
        return QueueSnapshot(items, songs, state)
    }

    private suspend fun writeSnapshot(snapshot: QueueSnapshot) {
        withContext(Dispatchers.IO) {
            if (snapshot.songs.isNotEmpty()) songDao.upsertAll(snapshot.songs)
            queueDao.replaceQueue(snapshot.items)
            queueDao.saveState(snapshot.state)
        }
    }

    private data class QueueSnapshot(
        val items: List<QueueItemEntity>,
        val songs: List<com.akita.app.data.local.entity.SongEntity>,
        val state: QueueStateEntity,
    )

    // ---------------------------------------------------------------- audio effects

    private fun observeSettings() {
        scope.launch {
            settingsRepository.settings.collect { settings ->
                runCatching { player.playbackParameters = PlaybackParameters(settings.playbackSpeed, settings.playbackSpeed) }
                eqEnabled = settings.equalizerEnabled
                eqPreset = settings.equalizerPreset
                applyEqualizer(settings.equalizerEnabled, settings.equalizerPreset)
            }
        }
    }

    private var eqEnabled = false
    private var eqPreset = "Normal"

    private fun applyEqualizer(enabled: Boolean, presetName: String) {
        equalizer?.release()
        equalizer = null
        if (!enabled) return
        val sessionId = player.audioSessionId
        if (sessionId == 0) return
        runCatching {
            val effect = android.media.audiofx.Equalizer(0, sessionId)
            val presets = (0 until effect.numberOfPresets).map { index ->
                effect.getPresetName(index.toShort())
            }
            val index = presets.indexOfFirst { it.equals(presetName, ignoreCase = true) }
                .takeIf { it >= 0 } ?: 0
            effect.usePreset(index.toShort())
            effect.enabled = true
            equalizer = effect
        }
    }

    private fun applyReverb(preset: String) {
        reverb?.release()
        reverb = null
        if (preset == "Off") return
        val sessionId = player.audioSessionId
        if (sessionId == 0) return
        runCatching {
            val effect = android.media.audiofx.PresetReverb(0, sessionId)
            effect.preset = when (preset) {
                "Room" -> android.media.audiofx.PresetReverb.PRESET_SMALLROOM
                "Hall" -> android.media.audiofx.PresetReverb.PRESET_MEDIUMHALL
                else -> android.media.audiofx.PresetReverb.PRESET_NONE
            }
            effect.enabled = true
            reverb = effect
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            retryCount = 0
            scheduleSave()
            prefetchNext()
            loadControl.setSongDuration(mediaItem?.mediaMetadata?.durationMs ?: 0L)
            val song = mediaItem?.toSongOrNull()
            if (song != null) {
                playedSongIds += song.id
                if (player.playWhenReady) {
                    scope.launch { runCatching { libraryRepository.recordPlayed(song) } }
                }
                scheduleQueueRelatedForCurrent(song)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            scheduleSave(delayMs = 1_200L)
            // The audio session id only exists once something has played; retry the effect here.
            if (isPlaying && equalizer == null && eqEnabled) {
                applyEqualizer(eqEnabled, eqPreset)
            }
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            scheduleSave()
            if (timeline.isEmpty) {
                playedSongIds.clear()
                queuedRelatedFor = null
                queueRelatedJob?.cancel()
                queueRelatedJob = null
            } else {
                player.currentMediaItem?.toSongOrNull()?.let(::scheduleQueueRelatedForCurrent)
                prefetchNext()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> {
                    val duration = player.duration
                    if (duration > 0L) loadControl.setSongDuration(duration)
                }
                Player.STATE_ENDED -> {
                    scheduleSave(delayMs = 0L)
                    maybeAutoplayNext()
                }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            scheduleSave(delayMs = 1_500L)
        }

        override fun onPlayerError(error: PlaybackException) {
            val item = player.currentMediaItem ?: return
            if (retryCount < 1 && isStreamError(error)) {
                retryCount++
                val position = player.currentPosition
                streamUrlProvider.invalidate(item.mediaId)
                player.seekTo(player.currentMediaItemIndex, position)
                player.prepare()
                player.play()
            }
        }
    }

    private fun isStreamError(error: PlaybackException): Boolean = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        -> true
        else -> false
    }

    private fun prefetchNext() {
        val nextIndex = player.currentMediaItemIndex + 1
        if (nextIndex !in 0 until player.mediaItemCount) return
        val nextId = player.getMediaItemAt(nextIndex).mediaId
        if (streamPrefetchId == nextId && streamPrefetchJob?.isActive == true) return
        streamPrefetchJob?.cancel()
        streamPrefetchId = nextId
        streamPrefetchJob = scope.launch {
            try {
                if (downloadRepository.localAudioPath(nextId) == null) {
                    streamUrlProvider.prefetch(nextId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "Could not prebuffer the next track.", error)
            } finally {
                if (streamPrefetchId == nextId) {
                    streamPrefetchId = null
                    streamPrefetchJob = null
                }
            }
        }
    }

    // ---------------------------------------------------------------- autoplay

    /** Called when playback ends: advance if queued, otherwise append a diversified related track. */
    private fun maybeAutoplayNext() = skipOrAutoplay(notifyWhenUnavailable = false)

    /**
     * Advances to the next queued item, or appends one related track when the queue is exhausted.
     * Manual skip passes [notifyWhenUnavailable] so the user gets feedback instead of playback
     * silently pausing. End-of-track autoplay keeps its quieter behaviour.
     */
    private fun skipOrAutoplay(notifyWhenUnavailable: Boolean) {
        if (player.mediaItemCount == 0) return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            if (!player.isPlaying) player.play()
            return
        }
        if (autoplayJob?.isActive == true) return
        val current = player.currentMediaItem?.toSongOrNull() ?: return
        playedSongIds += current.id
        autoplayJob = scope.launch {
            val settings = settingsRepository.settings.first()
            if (!settings.autoPlayNext) {
                if (notifyWhenUnavailable) playbackMessages.post("No more songs in the queue")
                return@launch
            }
            queueRelatedJob?.join()
            if (player.currentMediaItem?.mediaId != current.id) return@launch
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
                player.play()
                return@launch
            }
            val next = findAutoplayNext(current, settings)
            // The user may have started something else while related tracks were loading.
            if (player.currentMediaItem?.mediaId != current.id) return@launch
            if (next == null) {
                playbackMessages.post("No more songs found")
                return@launch
            }
            player.addMediaItem(next.toMediaItem())
            player.seekToNextMediaItem()
            player.prepare()
            player.play()
        }
    }

    private suspend fun findAutoplayNext(current: Song, settings: AppSettings): Song? {
        return rankedRelatedSongs(current, settings).firstOrNull()
    }

    private suspend fun queueRelatedForCurrent(current: Song) {
        val settings = settingsRepository.settings.first()
        if (!settings.autoPlayNext) return
        if (player.currentMediaItem?.mediaId != current.id || player.hasNextMediaItem()) return
        val toQueue = rankedRelatedSongs(current, settings).take(10)
        if (toQueue.isEmpty()) return
        if (player.currentMediaItem?.mediaId != current.id) return
        withContext(Dispatchers.Main.immediate) {
            if (player.currentMediaItem?.mediaId != current.id || player.hasNextMediaItem()) {
                return@withContext
            }
            player.addMediaItems(toQueue.map { it.toMediaItem() })
            scheduleSave()
            prefetchNext()
        }
    }

    private fun scheduleQueueRelatedForCurrent(current: Song) {
        if (player.hasNextMediaItem() || queuedRelatedFor == current.id) return
        queueRelatedJob?.cancel()
        queuedRelatedFor = current.id
        queueRelatedJob = scope.launch { queueRelatedForCurrent(current) }
    }

    private suspend fun rankedRelatedSongs(current: Song, settings: AppSettings): List<Song> {
        val recentIds = bestEffort { libraryRepository.recentlyPlayedIds(7) }.orEmpty().toSet()
        val lastFm = if (settings.lastFmApiKey.isNotBlank()) {
            bestEffort { musicRepository.lastFmSimilarSongs(current, limit = 20) }.orEmpty()
        } else {
            emptyList()
        }
        val similarArtists = if (settings.lastFmApiKey.isNotBlank()) {
            bestEffort { musicRepository.songsFromSimilarArtists(current, limit = 10) }.orEmpty()
        } else {
            emptyList()
        }
        val artistQuery = cleanMusicSearchArtist(current.artist)
        val artistSongs = if (artistQuery.isNotBlank()) {
            bestEffort { musicRepository.searchMusicSongs(artistQuery, limit = 10) }.orEmpty()
        } else {
            emptyList()
        }
        val genreSongs = bestEffort {
            musicRepository.genreFor(current)?.let { genre ->
                musicRepository.songsForGenre(genre, limit = 12)
            }.orEmpty()
        }.orEmpty()
        return rankRelatedSongs(
            current,
            lastFm,
            similarArtists,
            artistSongs,
            genreSongs,
            playedSongIds + recentIds,
        )
    }

    private fun cleanMusicSearchArtist(artist: String): String =
        artist.trim()
            .replace(Regex("\\s*[-–—]\\s*Topic$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+VEVO$", RegexOption.IGNORE_CASE), "")
            .trim()

    private suspend fun <T> bestEffort(block: suspend () -> T): T? =
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }

    private companion object {
        const val TAG = "AkitafyPlayback"
    }
}
