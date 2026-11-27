package com.akita.app.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akita.app.domain.model.Song
import com.akita.app.ui.components.EmptyState
import com.akita.app.ui.components.PlaylistCover
import com.akita.app.ui.components.SongRow
import com.akita.app.ui.player.PlayerViewModel

private enum class LibraryTab(val label: String) {
    PLAYLISTS("Playlists"),
    LIKED("Liked"),
    RECENTLY_PLAYED("Recent"),
    DOWNLOADS("Downloads"),
}

@Composable
fun LibraryScreen(
    onOpenLiked: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onSearch: () -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableStateOf(LibraryTab.PLAYLISTS) }
    var showCreateDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Library",
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp),
        )
        TabRow(
            selectedTabIndex = selectedTab.ordinal,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary,
            divider = {},
        ) {
            LibraryTab.entries.forEach { tab ->
                Tab(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    text = { Text(tab.label) },
                )
            }
        }

        when (selectedTab) {
            LibraryTab.PLAYLISTS -> PlaylistsTab(
                state = state,
                onOpenPlaylist = onOpenPlaylist,
                onSearch = onSearch,
                onCreate = { showCreateDialog = true },
            )
            LibraryTab.LIKED -> LikedTab(
                state = state,
                onOpenLiked = onOpenLiked,
                onSearch = onSearch,
                onPlaySong = { index ->
                    playerViewModel.play(state.likedSongs, index)
                },
                onPlayAll = { playerViewModel.play(state.likedSongs, 0) },
            )
            LibraryTab.RECENTLY_PLAYED -> RecentlyPlayedTab(
                state = state,
                viewModel = viewModel,
                playerViewModel = playerViewModel,
            )
            LibraryTab.DOWNLOADS -> DownloadsTab(
                state = state,
                onOpenDownloads = onOpenDownloads,
                onPlay = { item -> item.song?.let(playerViewModel::playSong) },
                onSearch = onSearch,
            )
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name ->
                viewModel.createPlaylist(name)
                showCreateDialog = false
            },
        )
    }
}

@Composable
private fun PlaylistsTab(
    state: LibraryUiState,
    onOpenPlaylist: (Long) -> Unit,
    onSearch: () -> Unit,
    onCreate: () -> Unit,
) {
    if (state.playlists.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            EmptyState(
                icon = Icons.Rounded.LibraryMusic,
                title = "No playlists yet",
                message = "Create a playlist and add songs from search or the player.",
                actionLabel = "Create playlist",
                onAction = onCreate,
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${state.playlists.size} playlists",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                FloatingActionButton(
                    onClick = onCreate,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create playlist")
                }
            }
        }
        items(state.playlists, key = { it.id }) { playlist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPlaylist(playlist.id) }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlaylistCover(coverUri = playlist.coverUri, seed = playlist.id, size = 60.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${playlist.songCount} ${if (playlist.songCount == 1) "song" else "songs"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}

@Composable
private fun LikedTab(
    state: LibraryUiState,
    onOpenLiked: () -> Unit,
    onSearch: () -> Unit,
    onPlaySong: (Int) -> Unit,
    onPlayAll: () -> Unit,
) {
    if (state.likedSongs.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.Favorite,
            title = "No liked songs",
            message = "Tap the heart on any song and it will land here.",
            actionLabel = "Find music",
            onAction = onSearch,
        )
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Liked songs · ${state.likedSongs.size}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "Play all",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable(onClick = onPlayAll),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "Open",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable(onClick = onOpenLiked),
                )
            }
        }
        items(state.likedSongs.size) { index ->
            val song = state.likedSongs[index]
            SongRow(song = song, onClick = { onPlaySong(index) })
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun RecentlyPlayedTab(
    state: LibraryUiState,
    viewModel: LibraryViewModel,
    playerViewModel: PlayerViewModel,
) {
    val recent = state.recentlyPlayed
    if (recent.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            EmptyState(
                icon = Icons.Rounded.History,
                title = "No recent plays",
                message = "Songs you play will appear here.",
                actionLabel = "Find music",
                onAction = {},
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Recently played · ${recent.size}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { viewModel.clearRecentlyPlayed() },
                    colors = ButtonDefaults.textButtonColors(
                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                    ),
                ) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Clear all history",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Clear all",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        items(recent.size, key = { index -> recent[index].id }) { index ->
            val song = recent[index]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = {
                        val idx = state.recentlyPlayed.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                        playerViewModel.play(state.recentlyPlayed, idx)
                    })
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .background(
                        MaterialTheme.colorScheme.background,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SongRow(
                    song = song,
                    onClick = null,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { viewModel.removeRecentlyPlayed(song.id) },
                ) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Remove from history",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ClearHistoryDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clear all recent plays?") },
        text = { Text("This will remove your entire recently played history. This cannot be undone.") },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                ),
            ) { Text("Clear all", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun DownloadsTab(
    state: LibraryUiState,
    onOpenDownloads: () -> Unit,
    onPlay: (com.akita.app.domain.model.DownloadItem) -> Unit,
    onSearch: () -> Unit,
) {
    val completed = state.downloads.filter {
        it.status == com.akita.app.domain.model.DownloadStatus.COMPLETED
    }
    if (completed.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.Download,
            title = "No downloads",
            message = "Download songs to listen offline, with synced lyrics included.",
            actionLabel = "Find music",
            onAction = onSearch,
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "${completed.size} offline songs",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "${state.downloads.count { it.status.isActive }} in progress",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "Manage",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable(onClick = onOpenDownloads),
                )
            }
        }
        items(completed.size) { index ->
            val item = completed[index]
            item.song?.let { song ->
                SongRow(song = song, onClick = { onPlay(item) })
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun CreatePlaylistDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New playlist") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Playlist name") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onCreate(name.trim()) }) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
