package com.akita.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akita.app.domain.model.DownloadItem
import com.akita.app.domain.model.DownloadStatus
import com.akita.app.domain.model.Song
import com.akita.app.ui.theme.AkitafyRedBright

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween

/**
 * Shared bottom sheet for every "…" on a song: queue actions, likes, playlists, downloads,
 * the Brave fallback and sharing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongActionsSheet(
    song: Song,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayRadio: () -> Unit,
    onOpenInBrave: () -> Unit,
    onShare: () -> Unit,
    viewModel: SongActionsViewModel = hiltViewModel(),
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val liked by viewModel.observeLiked(song.id).collectAsStateWithLifecycle(initialValue = false)
    val download by viewModel.observeDownload(song.id)
        .collectAsStateWithLifecycle(initialValue = null)
    var showPlaylistPicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(bottom = 28.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverArt(url = song.thumbnailUrl, size = 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.displayArtist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            ActionRow(Icons.Rounded.Queue, "Play next") {
                onPlayNext()
                onDismiss()
            }
            ActionRow(Icons.Rounded.PlaylistAdd, "Add to queue") {
                onAddToQueue()
                onDismiss()
            }
            ActionRow(Icons.Rounded.Add, "Add to playlist") { showPlaylistPicker = true }
            ActionRow(Icons.Rounded.Radio, "Start radio") {
                onPlayRadio()
                onDismiss()
            }
            ActionRow(
                icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (liked) "Remove from Liked songs" else "Add to Liked songs",
                tint = if (liked) AkitafyRedBright else null,
            ) {
                viewModel.toggleLike(song, liked)
                onDismiss()
            }

            DownloadAction(
                item = download,
                onDownload = { viewModel.download(song) },
                onPause = { viewModel.pauseDownload(song.id) },
                onResume = { viewModel.resumeDownload(song.id) },
                onRetry = { viewModel.retryDownload(song.id) },
                onRemove = { viewModel.removeDownload(song.id) },
            )

            ActionRow(Icons.Rounded.OpenInBrowser, "Open in Brave") {
                onOpenInBrave()
                onDismiss()
            }
            ActionRow(Icons.Rounded.Share, "Share song") {
                onShare()
                onDismiss()
            }
        }
    }

    val playlists = viewModel.playlists.collectAsStateWithLifecycle().value
    if (showPlaylistPicker && playlists != null) {
        PlaylistPickerDialog(
            playlists = playlists,
            onDismiss = { showPlaylistPicker = false },
            onPick = { playlistId ->
                viewModel.addToPlaylist(playlistId, song)
                showPlaylistPicker = false
                onDismiss()
            },
            onCreate = { name ->
                viewModel.createPlaylistWithSong(name, song)
                showPlaylistPicker = false
                onDismiss()
            },
        )
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.width(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint ?: MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun DownloadAction(
    item: DownloadItem?,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    when (item?.status) {
        null, DownloadStatus.CANCELLED -> ActionRow(
            Icons.Rounded.Download,
            "Download for offline",
            onClick = onDownload,
        )

        DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (item.status == DownloadStatus.QUEUED) "Waiting to download"
                        else "Downloading… ${item.progress}%",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { item.progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                TextButton(onClick = onPause) { Text("Pause") }
            }
        }

        DownloadStatus.PAUSED, DownloadStatus.FAILED -> ActionRow(
            Icons.Rounded.Download,
            if (item.status == DownloadStatus.PAUSED) "Resume download" else "Retry download",
            onClick = if (item.status == DownloadStatus.PAUSED) onResume else onRetry,
        )

        DownloadStatus.COMPLETED -> ActionRow(
            Icons.Rounded.DownloadDone,
            "Remove download",
            tint = MaterialTheme.colorScheme.primary,
            onClick = onRemove,
        )
    }
}

@Composable
private fun PlaylistPickerDialog(
    playlists: List<com.akita.app.domain.model.Playlist>,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit,
    onCreate: (String) -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(playlists.isEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to playlist") },
        text = {
            Column {
                if (!creating) {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                        items(playlists, key = { it.id }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(playlist.id) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PlaylistCover(
                                    coverUri = playlist.coverUri,
                                    seed = playlist.id,
                                    size = 44.dp,
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { creating = true }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier.size(44.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Text("New playlist", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Playlist name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
        },
        confirmButton = {
            if (creating) {
                TextButton(
                    onClick = { if (newName.isNotBlank()) onCreate(newName.trim()) },
                ) { Text("Create & add") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
