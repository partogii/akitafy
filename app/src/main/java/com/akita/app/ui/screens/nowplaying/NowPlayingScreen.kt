package com.akita.app.ui.screens.nowplaying

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.LifecycleEventObserver
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.PlaybackParameters
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.akita.app.cast.CastSessionHelper
import com.akita.app.core.openInBrave
import com.akita.app.core.shareSong
import com.akita.app.domain.model.LyricLine
import com.akita.app.domain.repository.SettingsRepository
import com.akita.app.domain.model.AppSettings
import com.akita.app.domain.model.Song
import com.akita.app.domain.model.formatDuration
import com.akita.app.domain.util.LrcParser
import com.akita.app.playback.RepeatMode
import com.akita.app.ui.components.SongActionsSheet
import com.akita.app.ui.components.Vinyl
import com.akita.app.ui.components.rememberAlbumColors
import com.akita.app.ui.player.PlayerViewModel
import com.akita.app.ui.screens.lyrics.LyricsViewModel
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CancellationException

@Composable
fun NowPlayingScreen(
    onBack: () -> Unit,
    onOpenQueue: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
    settingsViewModel: com.akita.app.ui.screens.settings.SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val liked by viewModel.isLiked.collectAsStateWithLifecycle()
    val download by viewModel.currentDownload.collectAsStateWithLifecycle()
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val lyricsViewModel: LyricsViewModel = hiltViewModel()
    val lyricsState by lyricsViewModel.state.collectAsStateWithLifecycle()
    val song = state.currentSong
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val originalOrientation = remember(activity) {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    val castHelper = remember { CastSessionHelper(context) }
    DisposableEffect(castHelper) {
        castHelper.onSessionStartedCallback = {
            val s = state.currentSong
            if (s != null) {
                viewModel.viewModelScope.launch {
                    val stream = viewModel.resolveAudioStream(s.id)
                    castHelper.loadMedia(stream?.url ?: s.url, s.title, s.displayArtist)
                }
            }
        }
        castHelper.addListener()
        onDispose {
            castHelper.onSessionStartedCallback = null
            castHelper.removeListener()
        }
    }
    var actionsOpen by remember { mutableStateOf(false) }
    var fullscreenLyrics by remember { mutableStateOf(false) }
    var speedSheetOpen by remember { mutableStateOf(false) }
    var videoMode by remember { mutableStateOf(false) }
    var videoLoading by remember { mutableStateOf(false) }
    var noMusicVideoAvailable by remember(song?.id) { mutableStateOf(false) }
    var videoFullscreen by remember { mutableStateOf(false) }
    var videoPositionMs by remember { mutableStateOf(0L) }
    var videoDurationMs by remember { mutableStateOf(0L) }
    var videoIsPlaying by remember { mutableStateOf(false) }
    var resumeAudioAfterVideo by remember { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var toastVisible by remember { mutableStateOf(false) }
    var toastRequestId by remember { mutableStateOf(0) }
    val videoPlayer = remember { mutableStateOf<androidx.media3.exoplayer.ExoPlayer?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(videoPlayer.value, state.playbackSpeed) {
        videoPlayer.value?.playbackParameters = PlaybackParameters(
            state.playbackSpeed,
            state.playbackSpeed,
        )
    }

    fun showVideoToast(message: String) {
        toastMessage = message
        toastVisible = true
        toastRequestId += 1
    }

    LaunchedEffect(toastRequestId) {
        if (toastRequestId > 0) {
            delay(2_500)
            toastVisible = false
        }
    }

    LaunchedEffect(activity, videoMode, videoFullscreen) {
        val currentActivity = activity ?: return@LaunchedEffect
        val insetsController = WindowCompat.getInsetsController(
            currentActivity.window,
            currentActivity.window.decorView,
        )
        if (videoFullscreen) {
            currentActivity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            insetsController.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            currentActivity.requestedOrientation = if (videoMode) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                originalOrientation
            }
            insetsController.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(activity) {
        onDispose {
            activity?.let { currentActivity ->
                currentActivity.requestedOrientation = originalOrientation
                WindowCompat.getInsetsController(
                    currentActivity.window,
                    currentActivity.window.decorView,
                ).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    /** Leaves video mode, seeks the audio player to [position] and resumes playback if it was playing. */
    fun stopVideo(position: Long? = null, resumeAudio: Boolean = true) {
        val player = videoPlayer.value
        val target = position ?: player?.currentPosition ?: state.positionMs
        val shouldResumeAudio = resumeAudio && resumeAudioAfterVideo
        resumeAudioAfterVideo = false
        player?.release()
        videoPlayer.value = null
        videoFullscreen = false
        videoMode = false
        videoIsPlaying = false
        viewModel.seekTo(target)
        viewModel.setAudioMuted(false)
        if (shouldResumeAudio) viewModel.play()
    }

    fun startVideo() {
        val currentSong = song ?: return
        if (videoMode) return
        if (videoLoading) return
        noMusicVideoAvailable = false
        videoLoading = true
        resumeAudioAfterVideo = state.isPlaying
        viewModel.setAudioMuted(true)
        scope.launch {
            try {
                val stream = try {
                    viewModel.resolveVideoStream(currentSong)
                } catch (cancelled: CancellationException) {
                    stopVideo()
                    throw cancelled
                } catch (error: Exception) {
                    stopVideo()
                    showVideoToast(error.message ?: "Could not load music video.")
                    return@launch
                }
                if (stream == null) {
                    noMusicVideoAvailable = true
                    stopVideo()
                    return@launch
                }
                var createdPlayer: androidx.media3.exoplayer.ExoPlayer? = null
                try {
                    val player = androidx.media3.exoplayer.ExoPlayer.Builder(context)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(C.USAGE_MEDIA)
                                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                                .build(),
                            true,
                        )
                        .build()
                    createdPlayer = player
                    player.playbackParameters = PlaybackParameters(
                        state.playbackSpeed,
                        state.playbackSpeed,
                    )
                    player.addListener(
                        object : androidx.media3.common.Player.Listener {
                            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                                showVideoToast(error.message ?: "Music video playback failed.")
                            }
                        },
                    )
                    val videoMediaItem = MediaItem.fromUri(stream.videoUrl)
                    val audioUrl = stream.audioUrl
                    if (audioUrl == null) {
                        player.setMediaItem(videoMediaItem)
                    } else {
                        val mediaSourceFactory = DefaultMediaSourceFactory(context)
                        player.setMediaSource(
                            MergingMediaSource(
                                true,
                                mediaSourceFactory.createMediaSource(videoMediaItem),
                                mediaSourceFactory.createMediaSource(MediaItem.fromUri(audioUrl)),
                            ),
                        )
                    }

                    player.prepare()
                    val startPositionMs = viewModel.state.value.positionMs
                    player.seekTo(startPositionMs)
                    player.playWhenReady = true
                    videoPlayer.value = player
                    videoPositionMs = startPositionMs
                    videoDurationMs = 0L
                    videoIsPlaying = true
                    videoMode = true
                } catch (cancelled: CancellationException) {
                    if (createdPlayer != null && videoPlayer.value !== createdPlayer) {
                        createdPlayer?.release()
                    }
                    stopVideo()
                    throw cancelled
                } catch (error: Exception) {
                    if (createdPlayer != null && videoPlayer.value !== createdPlayer) {
                        createdPlayer?.release()
                    }
                    stopVideo()
                    showVideoToast(error.message ?: "Could not start music video.")
                }
            } finally {
                videoLoading = false
            }
        }
    }

    // Poll the video player so the inline controls stay in sync.
    LaunchedEffect(videoMode) {
        while (videoMode) {
            val player = videoPlayer.value
            if (player != null) {
                videoPositionMs = player.currentPosition.coerceAtLeast(0L)
                videoDurationMs = player.duration.takeIf { it > 0L } ?: 0L
                videoIsPlaying = player.isPlaying
            }
            kotlinx.coroutines.delay(500)
        }
    }

    // Background behaviour: leaving the app (or the screen turning off) drops back to audio only.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE && videoMode) {
                stopVideo(videoPlayer.value?.currentPosition)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val player = videoPlayer.value
            if (player != null) {
                val target = player.currentPosition
                player.release()
                videoPlayer.value = null
                videoMode = false
                viewModel.seekTo(target)
                viewModel.setAudioMuted(false)
                if (resumeAudioAfterVideo) {
                    resumeAudioAfterVideo = false
                    viewModel.play()
                }
            }
        }
    }

    // A new song while in video mode drops back to the audio player for that song.
    LaunchedEffect(song?.id) {
        if (videoMode) {
            videoPlayer.value?.release()
            videoPlayer.value = null
            videoFullscreen = false
            videoMode = false
            videoIsPlaying = false
            viewModel.setAudioMuted(false)
            if (resumeAudioAfterVideo) {
                resumeAudioAfterVideo = false
                viewModel.play()
            }
        }
    }

    // Turning the setting off returns to audio-only playback immediately.
    LaunchedEffect(settings.musicVideoEnabled) {
        if (!settings.musicVideoEnabled && videoMode) stopVideo()
    }

    if (song == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val playbackPositionMs = if (videoMode) videoPositionMs else state.positionMs
    val controlsState = if (videoMode) {
        state.copy(
            isPlaying = videoIsPlaying,
            positionMs = videoPositionMs,
            durationMs = videoDurationMs.takeIf { it > 0L } ?: state.durationMs,
        )
    } else {
        state
    }

    LaunchedEffect(song.id) {
        lyricsViewModel.load(song, forceRefresh = false)
    }

    val colors = rememberAlbumColors(song?.thumbnailUrl)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        AsyncImage(
            model = song.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(90.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to colors.accent.copy(alpha = 0.22f),
                        0.35f to colors.background.copy(alpha = 0.82f),
                        0.65f to colors.background,
                        1f to colors.background,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (videoMode) 0.dp else 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NowPlayingTopBar(
                onBack = onBack,
                onOpenQueue = onOpenQueue,
                showMusicVideo = settings.musicVideoEnabled && !videoMode,
                musicVideoLoading = videoLoading,
                musicVideoUnavailable = settings.musicVideoEnabled && noMusicVideoAvailable,
                onMusicVideo = { startVideo() },
            )
            Spacer(Modifier.height(10.dp))

            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (videoMode && videoPlayer.value != null && !videoFullscreen) {
                    VideoPane(
                        player = videoPlayer.value!!,
                        positionMs = videoPositionMs,
                        durationMs = videoDurationMs,
                        isPlaying = videoIsPlaying,
                        isFullscreen = false,
                        onToggleFullscreen = { videoFullscreen = true },
                        modifier = Modifier.fillMaxWidth(),
                        onAudioOnly = { stopVideo() },
                    )
                } else {
                    AsyncImage(
                        model = com.akita.app.core.HighResThumbnail.url(song),
                        contentDescription = "Album art",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .aspectRatio(1f)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    )
                }
            }

            Spacer(Modifier.height(28.dp))
            SongTitleRow(
                song = song,
                liked = liked,
                onToggleLike = viewModel::toggleLike,
            )
            Spacer(Modifier.height(10.dp))
            SeekBar(
                state = controlsState,
                onSeek = { position ->
                    when {
                        videoMode -> videoPlayer.value?.seekTo(position)
                        !videoLoading -> viewModel.seekTo(position)
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            TransportControls(
                state = controlsState,
                onTogglePlay = {
                    if (videoMode) {
                        videoPlayer.value?.let { player ->
                            if (player.isPlaying) player.pause() else player.play()
                        }
                    } else if (!videoLoading) {
                        viewModel.togglePlayPause()
                    }
                },
                onNext = {
                    if (!videoLoading) {
                        if (videoMode) stopVideo(resumeAudio = false)
                        viewModel.next()
                    }
                },
                onPrevious = {
                    if (!videoLoading) {
                        if (videoMode) stopVideo(resumeAudio = false)
                        viewModel.previous()
                    }
                },
                onToggleShuffle = viewModel::toggleShuffle,
                onCycleRepeat = viewModel::cycleRepeat,
            )
            Spacer(Modifier.height(2.dp))
            SpeedButton(
                speed = state.playbackSpeed,
                onClick = { speedSheetOpen = true },
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = viewModel::downloadCurrent) {
                    val icon = when (download?.status) {
                        com.akita.app.domain.model.DownloadStatus.COMPLETED ->
                            Icons.Rounded.DownloadDone
                        else -> Icons.Rounded.Download
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = when (download?.status) {
                            com.akita.app.domain.model.DownloadStatus.DOWNLOADING -> "Pause download"
                            com.akita.app.domain.model.DownloadStatus.COMPLETED -> "Remove download"
                            com.akita.app.domain.model.DownloadStatus.PAUSED -> "Resume download"
                            else -> "Download"
                        },
                        tint = if (download != null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onOpenQueue) {
                    Icon(
                        Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Queue",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { actionsOpen = true }) {
                    Icon(
                        Icons.Rounded.MoreHoriz,
                        contentDescription = "More actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (state.sleepTimerEndsAt != null) {
                val remaining = ((state.sleepTimerEndsAt!! - System.currentTimeMillis()) / 60_000L)
                    .coerceAtLeast(0L)
                Text(
                    text = "Sleep timer · ${remaining}m left",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (state.error != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = state.error.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }

            // ── Lyrics section (scrollable, like Spotify) ──
            Spacer(Modifier.height(12.dp))
            NowPlayingLyricsSection(
                song = song,
                positionMs = playbackPositionMs,
                lyricsState = lyricsState,
                lyricsViewModel = lyricsViewModel,
                onSeek = { position ->
                    when {
                        videoMode -> videoPlayer.value?.seekTo(position)
                        !videoLoading -> viewModel.seekTo(position)
                    }
                },
                onExpand = { fullscreenLyrics = true },
            )

            Spacer(Modifier.height(90.dp))
        }

        if (videoMode && videoFullscreen && videoPlayer.value != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                VideoPane(
                    player = videoPlayer.value!!,
                    positionMs = videoPositionMs,
                    durationMs = videoDurationMs,
                    isPlaying = videoIsPlaying,
                    isFullscreen = true,
                    onToggleFullscreen = { videoFullscreen = false },
                    modifier = Modifier.fillMaxWidth(),
                    onAudioOnly = { stopVideo() },
                )
            }
        }

        AnimatedVisibility(
            visible = fullscreenLyrics,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
        ) {
            FullscreenLyrics(
                song = song,
                lyricsState = lyricsState,
                lyricsViewModel = lyricsViewModel,
                positionMs = playbackPositionMs,
                onSeek = { position ->
                    when {
                        videoMode -> videoPlayer.value?.seekTo(position)
                        !videoLoading -> viewModel.seekTo(position)
                    }
                },
                onClose = { fullscreenLyrics = false },
            )
        }

        AnimatedVisibility(
            visible = toastVisible,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 30.dp),
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
        ) {
            Box(
                modifier = Modifier
                    .background(
                        MaterialTheme.colorScheme.inverseSurface,
                        RoundedCornerShape(24.dp),
                    )
                    .widthIn(max = 360.dp)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Text(
                    text = toastMessage.orEmpty(),
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (speedSheetOpen) {
        PlaybackSpeedSheet(
            currentSpeed = state.playbackSpeed,
            onSelect = { speed ->
                // Apply to the live player and persist so the next launch restores it.
                viewModel.setPlaybackSpeed(speed)
                settingsViewModel.setPlaybackSpeed(speed)
            },
            onDismiss = { speedSheetOpen = false },
        )
    }

    if (actionsOpen) {
        SongActionsSheet(
            song = song,
            onDismiss = { actionsOpen = false },
            onPlayNext = { viewModel.playNext(song) },
            onAddToQueue = { viewModel.addToQueue(song) },
            onPlayRadio = { viewModel.playRadio(song) },
            onOpenInBrave = { context.openInBrave(song.url) },
            onShare = { context.shareSong(song.title, song.displayArtist, song.url) },
        )
    }

    BackHandler(enabled = videoFullscreen) { videoFullscreen = false }
    BackHandler(enabled = fullscreenLyrics) { fullscreenLyrics = false }
}

@Composable
private fun NowPlayingTopBar(
    onBack: () -> Unit,
    onOpenQueue: () -> Unit,
    showMusicVideo: Boolean,
    musicVideoLoading: Boolean,
    musicVideoUnavailable: Boolean,
    onMusicVideo: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Collapse", modifier = Modifier.size(30.dp))
        }
        Text(
            text = "NOW PLAYING",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
        )
        if (musicVideoUnavailable) {
            Text(
                text = "No MV found",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (musicVideoLoading) {
            Text(
                text = "Loading MV...",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
        } else if (showMusicVideo) {
            TextButton(onClick = onMusicVideo) {
                Text(
                    if (musicVideoUnavailable) "Retry" else "MV",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun SongTitleRow(song: Song, liked: Boolean, onToggleLike: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedContent(
            targetState = song.title,
            transitionSpec = {
                (fadeIn(tween(180)) + slideInVertically { it / 5 }) togetherWith
                    (fadeOut(tween(130)) + slideOutVertically { -it / 5 })
            },
            label = "song-title-reveal",
        ) { title ->
            Text(
                text = title,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(4.dp))
        AnimatedContent(
            targetState = song.displayArtist,
            transitionSpec = {
                (fadeIn(tween(180)) + slideInVertically { it / 5 }) togetherWith
                    (fadeOut(tween(130)) + slideOutVertically { -it / 5 })
            },
            label = "song-artist-reveal",
        ) { artist ->
            Text(
                text = artist,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        IconButton(onClick = onToggleLike) {
            AnimatedContent(
                targetState = liked,
                transitionSpec = {
                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.75f, animationSpec = tween(180))) togetherWith
                        (fadeOut(tween(100)) + scaleOut(targetScale = 0.75f, animationSpec = tween(100)))
                },
                label = "like-icon-swap",
            ) { isLiked ->
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isLiked) "Unlike" else "Like",
                    tint = if (isLiked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun SeekBar(state: com.akita.app.playback.PlaybackUiState, onSeek: (Long) -> Unit) {
    var dragValue by remember(state.currentSong?.id) { mutableStateOf<Float?>(null) }
    val duration = state.durationMs.coerceAtLeast(1L)
    val value = (dragValue ?: state.positionMs.toFloat()).coerceIn(0f, duration.toFloat())

    Column {
        Slider(
            value = value,
            onValueChange = { dragValue = it },
            onValueChangeFinished = {
                dragValue?.let { onSeek(it.toLong()) }
                dragValue = null
            },
            valueRange = 0f..duration.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.onSurface,
                activeTrackColor = MaterialTheme.colorScheme.onSurface,
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth()) {
            Text(
                text = formatDuration((dragValue ?: state.positionMs.toFloat()).toLong()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = formatDuration(state.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TransportControls(
    state: com.akita.app.playback.PlaybackUiState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onToggleShuffle) {
            Icon(
                Icons.Rounded.Shuffle,
                contentDescription = "Shuffle",
                tint = if (state.shuffle) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onPrevious) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(40.dp))
        }
        Box(contentAlignment = Alignment.Center) {
            FilledIconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                AnimatedContent(
                    targetState = state.isPlaying,
                    transitionSpec = {
                        (fadeIn(tween(140)) + scaleIn(initialScale = 0.8f, animationSpec = tween(160))) togetherWith
                            (fadeOut(tween(100)) + scaleOut(targetScale = 0.8f, animationSpec = tween(100)))
                    },
                    label = "play-pause-icon-swap",
                ) { isPlaying ->
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(38.dp),
                    )
                }
            }
            if (state.isBuffering) {
                CircularProgressIndicator(
                    modifier = Modifier.size(84.dp),
                    strokeWidth = 2.dp,
                    color = Color.White.copy(alpha = 0.7f),
                )
            }
        }
        IconButton(onClick = onNext) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(40.dp))
        }
        IconButton(onClick = onCycleRepeat) {
            Icon(
                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne
                else Icons.Rounded.Repeat,
                contentDescription = state.repeatMode.label,
                tint = if (state.repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Small speed control under the transport row. It shows only the icon at normal speed and the
 * current multiplier once the user changes it.
 */
@Composable
private fun SpeedButton(speed: Float, onClick: () -> Unit) {
    val changed = abs(speed - 1f) > 0.001f
    TextButton(onClick = onClick) {
        Icon(
            Icons.Rounded.Speed,
            contentDescription = "Playback speed",
            modifier = Modifier.size(18.dp),
            tint = if (changed) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (changed) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = formatSpeed(speed),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaybackSpeedSheet(
    currentSpeed: Float,
    onSelect: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            Text(
                text = "Playback speed",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(16.dp))
            SpeedGroup(
                title = "Slow",
                speeds = listOf(0.75f, 0.80f, 0.85f, 0.90f, 0.95f),
                currentSpeed = currentSpeed,
                onSelect = onSelect,
            )
            SpeedGroup(
                title = "Normal",
                speeds = listOf(1.00f),
                currentSpeed = currentSpeed,
                onSelect = onSelect,
            )
            SpeedGroup(
                title = "Fast",
                speeds = listOf(1.05f, 1.10f, 1.15f, 1.20f, 1.25f),
                currentSpeed = currentSpeed,
                onSelect = onSelect,
            )
        }
    }
}

@Composable
private fun SpeedGroup(
    title: String,
    speeds: List<Float>,
    currentSpeed: Float,
    onSelect: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            speeds.forEach { speed ->
                FilterChip(
                    selected = abs(currentSpeed - speed) < 0.001f,
                    onClick = { onSelect(speed) },
                    label = { Text(formatSpeed(speed)) },
                )
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}

private fun formatSpeed(speed: Float): String = String.format(Locale.US, "%.2f×", speed)

/**
 * Inline lyrics section shown below the playback controls on the Now Playing screen.
 * Reads from the Room cache first so lyrics work fully offline.
 */
@Composable
private fun NowPlayingLyricsSection(
    song: Song,
    positionMs: Long,
    lyricsState: com.akita.app.ui.screens.lyrics.LyricsUiState,
    lyricsViewModel: LyricsViewModel,
    onSeek: (Long) -> Unit,
    onExpand: () -> Unit,
) {
    val state = lyricsState
    val viewModel = lyricsViewModel

    val lyrics = state.lyrics
    val lines = lyrics?.lines.orEmpty()
    val offsetMs = lyrics?.offsetMs ?: 0L
    val hasTranslation = lines.any { !it.translation.isNullOrBlank() }

    var showTranslation by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf(positionMs) }
    LaunchedEffect(positionMs) {
        while (true) {
            position = positionMs
            kotlinx.coroutines.delay(500)
        }
    }
    val shiftedLines = remember(lines, offsetMs) { LrcParser.applyOffset(lines, offsetMs) }
    val activeIndex = remember(shiftedLines, position) {
        LrcParser.activeLineIndex(shiftedLines, position)
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && shiftedLines.isNotEmpty()) {
            val target = (activeIndex - 2).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 12.dp),
    ) {
        androidx.compose.material3.Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Lyrics",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onExpand) {
                            Icon(
                                Icons.Rounded.Fullscreen,
                                contentDescription = "Expand lyrics",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (hasTranslation) {
                            TextButton(onClick = { showTranslation = !showTranslation }) {
                                Text(if (showTranslation) "Hide translation" else "Translate")
                            }
                        }
                        if (state.isLoading && state.lyrics == null) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                when {
                    state.isLoading && state.lyrics == null -> Box(
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }

                    state.error != null -> Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Lyrics unavailable",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { viewModel.refresh() }) {
                            Text("Retry")
                        }
                    }

                    state.notFound -> EmptyLyrics(
                        title = "No lyrics found",
                        message = "No synced lyrics available for this track.",
                    )

                    state.lyrics?.instrumental == true -> EmptyLyrics(
                        title = "Instrumental",
                        message = "This track has no lyrics.",
                    )

                    lines.isNotEmpty() -> androidx.compose.foundation.lazy.LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(shiftedLines, key = { index, line -> "$index-${line.timeMs}" }) { index, line ->
                            val isActive = index == activeIndex
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = line.text.ifBlank { "♪" },
                                    style = if (isActive) MaterialTheme.typography.titleMedium
                                    else MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isActive) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSeek(line.timeMs) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                                if (showTranslation && !line.translation.isNullOrBlank()) {
                                    Text(
                                        text = line.translation!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, bottom = 4.dp),
                                    )
                                }
                            }
                        }
                    }

                    state.lyrics?.plainText?.isNotEmpty() == true -> PlainLyricsInline(
                        text = state.lyrics!!.plainText ?: "",
                    )

                    else -> EmptyLyrics(
                        title = "No lyrics found",
                        message = "No synced lyrics available for this track.",
                    )
                }

                if (lines.isNotEmpty()) {
                    OffsetControlsInline(offsetMs = offsetMs, onOffset = viewModel::adjustOffset, onReset = viewModel::resetOffset)
                    state.lyrics?.source?.let { source ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Lyrics from $source",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullscreenLyrics(
    song: Song,
    lyricsState: com.akita.app.ui.screens.lyrics.LyricsUiState,
    lyricsViewModel: LyricsViewModel,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val lyrics = lyricsState.lyrics
    val lines = lyrics?.lines.orEmpty()
    val offsetMs = lyrics?.offsetMs ?: 0L
    val hasTranslation = lines.any { !it.translation.isNullOrBlank() }

    var showTranslation by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf(positionMs) }
    LaunchedEffect(positionMs) {
        while (true) {
            position = positionMs
            kotlinx.coroutines.delay(500)
        }
    }
    val shiftedLines = remember(lines, offsetMs) { LrcParser.applyOffset(lines, offsetMs) }
    val activeIndex = remember(shiftedLines, position) {
        LrcParser.activeLineIndex(shiftedLines, position)
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && shiftedLines.isNotEmpty()) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    var dragAccum by remember { mutableStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragAccum > 120f) onClose()
                        dragAccum = 0f
                    },
                    onVerticalDrag = { _, dragAmount ->
                        dragAccum += dragAmount
                    },
                )
            },
    ) {
        AsyncImage(
            model = song.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(40.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f)),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.displayArtist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hasTranslation) {
                    TextButton(onClick = { showTranslation = !showTranslation }) {
                        Text(
                            if (showTranslation) "Hide" else "Translate",
                            color = Color.White,
                        )
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close fullscreen lyrics",
                        tint = Color.White,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            if (shiftedLines.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (lyricsState.notFound) "No lyrics available"
                        else "Loading lyrics…",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.7f),
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    itemsIndexed(shiftedLines, key = { index, line -> "$index-${line.timeMs}" }) { index, line ->
                        val isActive = index == activeIndex
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSeek(line.timeMs) },
                        ) {
                            Text(
                                text = line.text.ifBlank { "♪" },
                                fontSize = if (isActive) 22.sp else 18.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = if (isActive) Color.White else Color.White.copy(alpha = 0.4f),
                                textAlign = TextAlign.Center,
                            )
                            if (showTranslation && !line.translation.isNullOrBlank()) {
                                Text(
                                    text = line.translation!!,
                                    fontSize = 14.sp,
                                    color = Color.White.copy(alpha = 0.5f),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    item { Spacer(Modifier.height(60.dp)) }
                }
            }
        }
    }
}

@Composable
private fun EmptyLyrics(title: String, message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SyncedLyricsInline(
    lines: List<LyricLine>,
    offsetMs: Long,
    onOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
) {
    val shiftedLines = remember(lines, offsetMs) { LrcParser.applyOffset(lines, offsetMs) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        shiftedLines.forEach { line ->
            Text(
                text = line.text.ifBlank { "♪" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }

    OffsetControlsInline(offsetMs = offsetMs, onOffset = onOffset, onReset = onResetOffset)
}

@Composable
private fun PlainLyricsInline(text: String) {
    Text(
        text = if (text.isBlank()) "No lyrics available." else text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.35f,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    )
}

@Composable
private fun OffsetControlsInline(offsetMs: Long, onOffset: (Long) -> Unit, onReset: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Offset",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        TextButton(onClick = { onOffset(-500L) }) { Text("−0.5s") }
        Text(
            text = "${if (offsetMs > 0) "+" else ""}${"%.1f".format(offsetMs / 1000.0)}s",
            style = MaterialTheme.typography.labelSmall,
            color = if (offsetMs == 0L) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.primary,
        )
        TextButton(onClick = { onOffset(500L) }) { Text("+0.5s") }
        Spacer(Modifier.weight(1f))
        if (offsetMs != 0L) {
            TextButton(onClick = onReset) { Text("Reset") }
        }
    }
}

@Composable
private fun VideoPane(
    player: androidx.media3.exoplayer.ExoPlayer,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onAudioOnly: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }
    var controlsVisible by remember(player) { mutableStateOf(true) }
    var verticalDragDistance by remember { mutableStateOf(0f) }
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    LaunchedEffect(controlsVisible, isPlaying) {
        if (controlsVisible && isPlaying) {
            kotlinx.coroutines.delay(3_000)
            controlsVisible = false
        }
    }

    val paneModifier = if (isFullscreen) {
        Modifier.fillMaxSize()
    } else {
        modifier.fillMaxWidth().aspectRatio(16f / 9f)
    }

    Box(
        modifier = paneModifier
            .then(
                if (isFullscreen) {
                    Modifier.pointerInput(isFullscreen) {
                        detectVerticalDragGestures(
                            onDragStart = { verticalDragDistance = 0f },
                            onVerticalDrag = { change, dragAmount ->
                                verticalDragDistance += dragAmount
                                change.consume()
                            },
                            onDragEnd = {
                                if (verticalDragDistance > 80f) onToggleFullscreen()
                                verticalDragDistance = 0f
                            },
                            onDragCancel = { verticalDragDistance = 0f },
                        )
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    this.player = player
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
            },
            onRelease = { it.player = null },
            modifier = Modifier.matchParentSize().background(Color.Black),
        )

        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { controlsVisible = !controlsVisible },
        )

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.matchParentSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                TextButton(
                    onClick = onAudioOnly,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                ) {
                    Text("Audio Only", color = Color.White, fontSize = 12.sp)
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause video" else "Play video",
                            tint = Color.White,
                        )
                    }
                    Slider(
                        value = if (dragging) dragValue else progress,
                        onValueChange = {
                            dragging = true
                            dragValue = it
                        },
                        onValueChangeFinished = {
                            if (durationMs > 0L) player.seekTo((dragValue * durationMs).toLong())
                            dragging = false
                        },
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                        ),
                    )
                    Text(
                        text = "${formatDuration(positionMs)} / ${formatDuration(durationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                    IconButton(onClick = onToggleFullscreen) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
