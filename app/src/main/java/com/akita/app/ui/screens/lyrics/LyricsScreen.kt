package com.akita.app.ui.screens.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akita.app.core.openInBrave
import com.akita.app.core.copyLyricsSnippet
import com.akita.app.core.createLyricsShareImage
import com.akita.app.core.shareLyricsImage
import com.akita.app.domain.model.LyricLine
import com.akita.app.domain.util.LrcParser
import com.akita.app.ui.components.EmptyState
import com.akita.app.ui.player.PlayerViewModel
import com.akita.app.ui.theme.AkitafyRedBright
import kotlinx.coroutines.launch

@Composable
fun LyricsScreen(
    onBack: () -> Unit,
    viewModel: LyricsViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playerState by playerViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val song = state.song

    val lyrics = state.lyrics
    val displayLines = remember(lyrics) {
        lyrics?.let { LrcParser.applyOffset(it.lines, it.offsetMs) }.orEmpty()
    }
    val activeIndex = remember(displayLines, playerState.positionMs) {
        LrcParser.activeLineIndex(displayLines, playerState.positionMs)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Lyrics",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (song != null) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            IconButton(onClick = viewModel::refresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh lyrics")
            }
        }

        when {
            song == null -> EmptyState(
                icon = Icons.Rounded.CloudOff,
                title = "Nothing is playing",
                message = "Play a song to see its lyrics here.",
            )

            state.isLoading && state.lyrics == null -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }

            state.error != null -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(44.dp),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = state.error.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = viewModel::refresh) { Text("Try again") }
                Spacer(Modifier.height(10.dp))
                song?.let {
                    TextButton(onClick = { context.openInBrave(it.url) }) {
                        Text("Open in Brave instead")
                    }
                }
            }

            state.notFound -> EmptyState(
                icon = Icons.Rounded.CloudOff,
                title = "No lyrics found",
                message = "LRCLIB has no match for this song. You can retry, or open the video in Brave.",
                actionLabel = "Open in Brave",
                onAction = { song?.let { context.openInBrave(it.url) } },
            )

            state.lyrics?.instrumental == true -> EmptyState(
                icon = Icons.Rounded.CloudOff,
                title = "Instrumental",
                message = "LRCLIB says this track has no lyrics.",
            )

            displayLines.isNotEmpty() -> SyncedLyrics(
                lines = displayLines,
                song = song,
                activeIndex = activeIndex,
                offsetMs = lyrics?.offsetMs ?: 0L,
                onLineClick = { line -> playerViewModel.seekTo(line.timeMs) },
                onOffset = viewModel::adjustOffset,
                onResetOffset = viewModel::resetOffset,
            )

            else -> PlainLyrics(
                text = lyrics?.plainText.orEmpty(),
                offsetMs = lyrics?.offsetMs ?: 0L,
                onOffset = viewModel::adjustOffset,
                onResetOffset = viewModel::resetOffset,
            )
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun SyncedLyrics(
    lines: List<LyricLine>,
    song: com.akita.app.domain.model.Song,
    activeIndex: Int,
    offsetMs: Long,
    onLineClick: (LyricLine) -> Unit,
    onOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
) {
    val listState = rememberLazyListState()
    var selectionStart by remember(lines) { mutableStateOf<Int?>(null) }
    var selectionEnd by remember(lines) { mutableStateOf<Int?>(null) }
    var isPreparingShare by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val selectedRange = selectionStart?.let { start ->
        val end = selectionEnd ?: start
        minOf(start, end)..maxOf(start, end)
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            val target = (activeIndex - 2).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(lines, key = { index, line -> "$index-${line.timeMs}" }) { index, line ->
                val isActive = index == activeIndex
                val isSelected = selectedRange?.contains(index) == true
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            else androidx.compose.ui.graphics.Color.Transparent,
                        )
                        .combinedClickable(
                            onClick = { onLineClick(line) },
                            onLongClick = {
                                shareError = null
                                if (selectionStart == null || selectionEnd != null) {
                                    selectionStart = index
                                    selectionEnd = null
                                } else {
                                    selectionEnd = index
                                }
                            },
                        )
                        .padding(vertical = 2.dp),
                ) {
                    Text(
                        text = line.text.ifBlank { "♪" },
                        style = if (isActive) MaterialTheme.typography.headlineSmall
                        else MaterialTheme.typography.titleMedium,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        color = if (isActive) AkitafyRedBright
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    line.translation?.takeIf { it.isNotBlank() }?.let { translation ->
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = translation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
        selectedRange?.let { range ->
            val selectedLines = lines.slice(range)
            LyricsSelectionActions(
                selectedCount = selectedLines.size,
                canExtendRange = selectionEnd == null,
                isPreparingShare = isPreparingShare,
                error = shareError,
                onCopy = { context.copyLyricsSnippet(song, selectedLines) },
                onShare = {
                    coroutineScope.launch {
                        isPreparingShare = true
                        shareError = null
                        runCatching { context.createLyricsShareImage(song, selectedLines) }
                            .onSuccess { uri -> context.shareLyricsImage(uri, song) }
                            .onFailure { shareError = "Could not prepare the lyrics image. Try again." }
                        isPreparingShare = false
                    }
                },
                onClear = {
                    selectionStart = null
                    selectionEnd = null
                    shareError = null
                },
            )
        }
        OffsetControls(offsetMs = offsetMs, onOffset = onOffset, onReset = onResetOffset)
    }
}

@Composable
private fun LyricsSelectionActions(
    selectedCount: Int,
    canExtendRange: Boolean,
    isPreparingShare: Boolean,
    error: String?,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onClear: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "$selectedCount line${if (selectedCount == 1) "" else "s"} selected",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onCopy) { Text("Copy text") }
            TextButton(onClick = onShare, enabled = !isPreparingShare) {
                Text(if (isPreparingShare) "Preparing…" else "Share image")
            }
            TextButton(onClick = onClear) { Text("Cancel") }
        }
        if (canExtendRange) {
            Text(
                text = "Long-press another line to extend the selection.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        error?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun PlainLyrics(
    text: String,
    offsetMs: Long,
    onOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 26.dp, vertical = 20.dp),
        ) {
            item {
                Text(
                    text = if (text.isBlank()) "Lyrics are not available." else text,
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.35f,
                )
            }
            item { Spacer(Modifier.height(60.dp)) }
        }
        Text(
            text = "Plain lyrics, no timings available for this track.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 26.dp, vertical = 6.dp),
        )
        OffsetControls(offsetMs = offsetMs, onOffset = onOffset, onReset = onResetOffset)
    }
}

@Composable
private fun OffsetControls(offsetMs: Long, onOffset: (Long) -> Unit, onReset: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Offset",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(10.dp))
        TextButton(onClick = { onOffset(-500L) }) { Text("−0.5s") }
        Text(
            text = "${if (offsetMs > 0) "+" else ""}${"%.1f".format(offsetMs / 1000.0)}s",
            style = MaterialTheme.typography.labelLarge,
            color = if (offsetMs == 0L) MaterialTheme.colorScheme.onSurfaceVariant else AkitafyRedBright,
        )
        TextButton(onClick = { onOffset(500L) }) { Text("+0.5s") }
        Spacer(Modifier.weight(1f))
        if (offsetMs != 0L) {
            TextButton(onClick = onReset) { Text("Reset") }
        }
    }
}
