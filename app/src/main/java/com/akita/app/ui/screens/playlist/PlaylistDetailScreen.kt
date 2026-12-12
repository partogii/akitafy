package com.akita.app.ui.screens.playlist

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akita.app.core.CoverStore
import com.akita.app.core.openInBrave
import com.akita.app.core.shareSong
import com.akita.app.domain.model.Song
import com.akita.app.ui.components.EmptyState
import com.akita.app.ui.components.PlaylistCover
import com.akita.app.ui.components.SongActionsSheet
import com.akita.app.ui.components.SongRow
import com.akita.app.ui.player.PlayerViewModel
import com.akita.app.ui.theme.AkitaGreen
import com.akita.app.ui.theme.AkitaInk

@Composable
fun PlaylistDetailScreen(
    onBack: () -> Unit,
    onSearch: () -> Unit,
    viewModel: PlaylistViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    var actionsSong by remember { mutableStateOf<Song?>(null) }

    val coverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val id = playlist?.playlist?.id ?: return@rememberLauncherForActivityResult
            CoverStore.cropAndSave(context, uri, "playlist-$id", false)?.let(viewModel::setCover)
        }
    }

    val current = playlist
    if (current == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Loading playlist…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val songs = current.songs
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xFF16402B),
                            0.65f to Color(0xFF0C1912),
                            1f to MaterialTheme.colorScheme.background,
                        ),
                    )
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Rename playlist") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    renameOpen = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Change cover") },
                                leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    coverPicker.launch(
                                        PickVisualMediaRequest(
                                            ActivityResultContracts.PickVisualMedia.ImageOnly,
                                        ),
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete playlist") },
                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    deleteOpen = true
                                },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(124.dp)
                            .clip(RoundedCornerShape(18.dp)),
                    ) {
                        PlaylistCover(
                            coverUri = current.playlist.coverUri,
                            seed = current.playlist.id,
                            size = 124.dp,
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = current.playlist.name,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${songs.size} ${if (songs.size == 1) "song" else "songs"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { if (songs.isNotEmpty()) playerViewModel.play(songs, 0) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = CircleShape,
                        enabled = songs.isNotEmpty(),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Play")
                    }
                    Button(
                        onClick = {
                            if (songs.isNotEmpty()) playerViewModel.play(songs, 0, shuffle = true)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        shape = CircleShape,
                        enabled = songs.isNotEmpty(),
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                }
            }
        }

        if (songs.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.MusicNote,
                    title = "This playlist is empty",
                    message = "Search for a song and use “Add to playlist” to fill it up.",
                    actionLabel = "Find music",
                    onAction = onSearch,
                )
            }
        } else {
            itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                SongRow(
                    song = song,
                    onClick = { playerViewModel.play(songs, index) },
                    trailing = {
                        var rowMenu by remember(song.id) { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { rowMenu = true }) {
                                Icon(
                                    Icons.Rounded.MoreVert,
                                    contentDescription = "Song options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            DropdownMenu(
                                expanded = rowMenu,
                                onDismissRequest = { rowMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Play next") },
                                    onClick = {
                                        rowMenu = false
                                        playerViewModel.playNext(song)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Add to queue") },
                                    onClick = {
                                        rowMenu = false
                                        playerViewModel.addToQueue(song)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Move up") },
                                    enabled = index > 0,
                                    leadingIcon = {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = null)
                                    },
                                    onClick = {
                                        rowMenu = false
                                        viewModel.move(songs, index, index - 1)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Move down") },
                                    enabled = index < songs.lastIndex,
                                    leadingIcon = {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = null)
                                    },
                                    onClick = {
                                        rowMenu = false
                                        viewModel.move(songs, index, index + 1)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Remove from playlist") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = null)
                                    },
                                    onClick = {
                                        rowMenu = false
                                        viewModel.removeSong(song.id)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("More actions") },
                                    onClick = {
                                        rowMenu = false
                                        actionsSong = song
                                    },
                                )
                            }
                        }
                    },
                )
            }
            item { Spacer(Modifier.height(100.dp)) }
        }
    }

    if (renameOpen) {
        var name by remember { mutableStateOf(current.playlist.name) }
        AlertDialog(
            onDismissRequest = { renameOpen = false },
            title = { Text("Rename playlist") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.rename(name)
                        renameOpen = false
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameOpen = false }) { Text("Cancel") }
            },
        )
    }

    if (deleteOpen) {
        AlertDialog(
            onDismissRequest = { deleteOpen = false },
            title = { Text("Delete playlist?") },
            text = { Text("“${current.playlist.name}” will be removed. Songs stay in your library.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteOpen = false
                        viewModel.delete {
                            CoverStore.delete("playlist-${current.playlist.id}", context)
                            onBack()
                        }
                    },
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteOpen = false }) { Text("Cancel") }
            },
        )
    }

    actionsSong?.let { song ->
        SongActionsSheet(
            song = song,
            onDismiss = { actionsSong = null },
            onPlayNext = { playerViewModel.playNext(song) },
            onAddToQueue = { playerViewModel.addToQueue(song) },
            onPlayRadio = { playerViewModel.playRadio(song) },
            onOpenInBrave = { context.openInBrave(song.url) },
            onShare = { context.shareSong(song.title, song.displayArtist, song.url) },
        )
    }
}
