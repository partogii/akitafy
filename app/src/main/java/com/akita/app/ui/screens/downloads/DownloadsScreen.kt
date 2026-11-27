package com.akita.app.ui.screens.downloads

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import com.akita.app.core.CoverStore
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akita.app.domain.model.DownloadItem
import com.akita.app.domain.model.DownloadStatus
import com.akita.app.ui.components.CoverArt
import com.akita.app.ui.components.EmptyState
import com.akita.app.ui.player.PlayerViewModel

@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onSearch: () -> Unit,
    viewModel: DownloadsViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val totalBytes by viewModel.totalBytes.collectAsStateWithLifecycle()
    var coverTarget by remember { mutableStateOf<String?>(null) }
    var cropPending by remember { mutableStateOf<android.net.Uri?>(null) }

    val context = LocalContext.current

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) cropPending = uri
    }

    val cropLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = cropPending
        val songId = coverTarget
        if (result.resultCode == android.app.Activity.RESULT_OK && uri != null && songId != null) {
            CoverStore.cropAndSave(context, uri, "download-$songId-custom", false)?.let {
                viewModel.setCustomCover(songId, it)
            }
        }
        cropPending = null
        coverTarget = null
    }

    androidx.compose.runtime.LaunchedEffect(cropPending) {
        val uri = cropPending ?: return@LaunchedEffect
        CoverStore.cropAndSave(context, uri, "download-${coverTarget}-custom", false)?.let {
            viewModel.setCustomCover(coverTarget!!, it)
        }
        cropPending = null
        coverTarget = null
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            DownloadsHeader(
                totalBytes = totalBytes,
                count = downloads.count { it.status == DownloadStatus.COMPLETED },
                onBack = onBack,
            )
        }

        if (downloads.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Download,
                    title = "No downloads yet",
                    message = "Tap the download action on any song. Downloads keep playing with no connection, lyrics included.",
                    actionLabel = "Find music",
                    onAction = onSearch,
                )
            }
        } else {
            items(downloads, key = { it.songId }) { item ->
                DownloadRow(
                    item = item,
                    onPlay = {
                        item.song?.let { playerViewModel.playSong(it) }
                    },
                    onPause = { viewModel.pause(item.songId) },
                    onResume = { viewModel.resume(item.songId) },
                    onRetry = { viewModel.retry(item.songId) },
                    onCancel = { viewModel.cancel(item.songId) },
                    onRemove = { viewModel.remove(item.songId) },
                    onChangeCover = {
                        coverTarget = item.songId
                        picker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onResetCover = { viewModel.setCustomCover(item.songId, null) },
                )
            }
            item { Spacer(Modifier.height(90.dp)) }
        }
    }
}

@Composable
private fun DownloadsHeader(totalBytes: Long, count: Int, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color(0xFF163A28),
                    0.7f to Color(0xFF0B1712),
                    1f to MaterialTheme.colorScheme.background,
                ),
            )
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 18.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }
        Column(Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = "Downloads",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "$count ${if (count == 1) "song" else "songs"} · ${formatBytes(totalBytes)} used",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DownloadRow(
    item: DownloadItem,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onChangeCover: () -> Unit,
    onResetCover: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val song = item.song
    val cover = item.customCoverPath ?: item.coverPath ?: song?.thumbnailUrl

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = item.status == DownloadStatus.COMPLETED) { onPlay() }
            .padding(horizontal = 20.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                CoverArt(url = cover, size = 54.dp)
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = song?.title ?: item.songId,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(song?.displayArtist ?: "Unknown artist")
                        append(" · ")
                        append(item.percentLabel)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when (item.status) {
                        DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
                        DownloadStatus.COMPLETED -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.error != null && item.status == DownloadStatus.FAILED) {
                    Text(
                        text = item.error.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            when (item.status) {
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> IconButton(onClick = onPause) {
                    Icon(Icons.Rounded.Pause, contentDescription = "Pause download")
                }

                DownloadStatus.PAUSED -> IconButton(onClick = onResume) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume download")
                }

                DownloadStatus.FAILED -> IconButton(onClick = onRetry) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Retry download")
                }

                else -> Unit
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "Download options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (item.status == DownloadStatus.COMPLETED) {
                        DropdownMenuItem(
                            text = { Text("Change cover") },
                            leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                            onClick = {
                                menu = false
                                onChangeCover()
                            },
                        )
                        if (item.customCoverPath != null) {
                            DropdownMenuItem(
                                text = { Text("Reset cover") },
                                onClick = {
                                    menu = false
                                    onResetCover()
                                },
                            )
                        }
                    }
                    if (item.status.isActive) {
                        DropdownMenuItem(
                            text = { Text("Cancel download") },
                            leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null) },
                            onClick = {
                                menu = false
                                onCancel()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete from device") },
                        onClick = {
                            menu = false
                            onRemove()
                        },
                    )
                }
            }
        }

        if (item.status == DownloadStatus.DOWNLOADING) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { item.progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 67.dp)
                    .height(3.dp)
                    .clip(MaterialTheme.shapes.small),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}
