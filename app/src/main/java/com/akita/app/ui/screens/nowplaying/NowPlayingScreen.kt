package com.akita.app.ui.screens.nowplaying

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.LifecycleEventObserver
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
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
    var actionsOpen by remember { mutableStateOf(false) }
    var fullscreenLyrics by remember { mutableStateOf(false) }
    var speedSheetOpen by remember { mutableStateOf(false) }
    val albumViewMode = settings.albumViewMode
    var videoMode by remember { mutableStateOf(false) }
    var videoFullscreen by remember { mutableStateOf(false) }
    var videoPositionMs by remember { mutableStateOf(0L) }
    var videoDurationMs by remember { mutableStateOf(0L) }
    var videoIsPlaying by remember { mutableStateOf(false) }
    var resumeAudioAfterVideo by remember { mutableStateOf(false) }
    val videoPlayer = remember { mutableStateOf<androidx.media3.exoplayer.ExoPlayer?>(null) }
    val scope = rememberCoroutineScope()

    /** Leaves video mode, seeks the audio player to [position] and resumes playback if it was playing. */
    fun stopVideo(position: Long? = null) {
        val player = videoPlayer.value
        val target = position ?: player?.currentPosition ?: state.positionMs
        player?.release()
        videoPlayer.value = null
        videoFullscreen = false
        videoMode = false
        videoIsPlaying = false
        viewModel.seekTo(target)
        if (resumeAudioAfterVideo) {
            resumeAudioAfterVideo = false
            if (!state.isPlaying) viewModel.togglePlayPause()
        }
    }

    fun startVideo() {
        val songId = song?.id ?: return
        if (videoMode) return
        resumeAudioAfterVideo = state.isPlaying
        if (state.isPlaying) viewModel.togglePlayPause()
        scope.launch {
            val stream = viewModel.resolveVideoStream(songId)
            if (stream == null) {
                if (resumeAudioAfterVideo) {
                    resumeAudioAfterVideo = false
                    viewModel.togglePlayPause()
                }
                return@launch
            }
            val player = androidx.media3.exoplayer.ExoPlayer.Builder(context).build()
            player.setMediaItem(androidx.media3.common.MediaItem.fromUri(stream.url))
            player.prepare()
            player.seekTo(state.positionMs)
            player.playWhenReady = true
            videoPlayer.value = player
            videoPositionMs = state.positionMs
            videoDurationMs = 0L
            videoIsPlaying = true
            videoMode = true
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
                if (resumeAudioAfterVideo) {
                    resumeAudioAfterVideo = false
                    viewModel.togglePlayPause()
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
            if (resumeAudioAfterVideo) {
                resumeAudioAfterVideo = false
                if (!state.isPlaying) viewModel.togglePlayPause()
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
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NowPlayingTopBar(
                onBack = onBack,
                onOpenQueue = onOpenQueue,
                onToggleAlbumView = {
                    settingsViewModel.setAlbumViewMode(!albumViewMode)
                },
                albumViewMode = albumViewMode,
                showWatchVideo = settings.musicVideoEnabled && !videoMode,
                onWatchVideo = { startVideo() },
                showAudioOnly = videoMode,
                onAudioOnly = { stopVideo() },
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
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                } else if (!videoMode && albumViewMode) {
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
                } else {
                    val artSize = minOf(maxWidth - 32.dp, 330.dp)
                    Vinyl(
                        coverUrl = com.akita.app.core.HighResThumbnail.url(song),
                        isPlaying = state.isPlaying,
                        size = artSize,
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
            SeekBar(state = state, onSeek = viewModel::seekTo)
            Spacer(Modifier.height(10.dp))
            TransportControls(
                state = state,
                onTogglePlay = viewModel::togglePlayPause,
                onNext = viewModel::next,
                onPrevious = viewModel::previous,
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
                        Icons.Rounded.QueueMusic,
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
                positionMs = state.positionMs,
                lyricsState = lyricsState,
                lyricsViewModel = lyricsViewModel,
                onSeek = viewModel::seekTo,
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
                positionMs = state.positionMs,
                onSeek = viewModel::seekTo,
                onClose = { fullscreenLyrics = false },
            )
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
            onOpenInBrave = { context.openInBrave(song.url) },
            onShare = { context.shareSong(song.title, song.displayArtist, song.url) },
        )
    }

    BackHandler(enabled = fullscreenLyrics) { fullscreenLyrics = false }
}

@Composable
private fun NowPlayingTopBar(onBack: () -> Unit, onOpenQueue: () -> Unit, onToggleAlbumView: () -> Unit, albumViewMode: Boolean, showWatchVideo: Boolean, onWatchVideo: () -> Unit, showAudioOnly: Boolean, onAudioOnly: () -> Unit) {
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
        if (showWatchVideo) {
            IconButton(onClick = onWatchVideo) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Watch Video")
            }
        }
        if (showAudioOnly) {
            TextButton(onClick = onAudioOnly) { Text("Audio Only") }
        }
        IconButton(onClick = onToggleAlbumView) {
            Icon(
                if (albumViewMode) Icons.Rounded.QueueMusic else Icons.Rounded.QueueMusic,
                contentDescription = if (albumViewMode) "Switch to vinyl view" else "Switch to album view",
            )
        }
        IconButton(onClick = onOpenQueue) {
            Icon(Icons.Rounded.QueueMusic, contentDescription = "Queue")
        }
    }
}

@Composable
private fun SongTitleRow(song: Song, liked: Boolean, onToggleLike: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = song.title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = song.displayArtist,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        IconButton(onClick = onToggleLike) {
            Icon(
                imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (liked) "Unlike" else "Like",
                tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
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
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    modifier = Modifier.size(38.dp),
                )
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
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(modifier = modifier.fillMaxWidth()) {
        AndroidView(
            factory = { ctx ->
                android.view.SurfaceView(ctx).also { view -> player.setVideoSurfaceView(view) }
            },
            update = { view -> player.setVideoSurfaceView(view) },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause video" else "Play video",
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
            )
            Text(
                text = formatDuration(positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = onToggleFullscreen) {
                Icon(
                    imageVector = Icons.Rounded.Fullscreen,
                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                )
            }
        }
    }
}
