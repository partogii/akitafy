package com.akita.app.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.akita.app.core.openInBrave
import com.akita.app.core.shareSong
import com.akita.app.domain.model.ArtistSummary
import com.akita.app.domain.model.PlaylistSummary
import com.akita.app.domain.model.SearchHistoryItem
import com.akita.app.domain.model.SearchHistoryType
import com.akita.app.domain.model.SearchTab
import com.akita.app.domain.model.Song
import com.akita.app.ui.components.EmptyState
import com.akita.app.ui.components.SongActionsSheet
import com.akita.app.ui.components.SongRow
import com.akita.app.ui.components.SongRowSkeleton
import com.akita.app.ui.player.PlayerViewModel

@Composable
fun SearchScreen(
    onOpenPlaylist: (Long) -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenAlbum: (PlaylistSummary) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    var actionsSong by remember { mutableStateOf<Song?>(null) }
    var playlistUrlDialogOpen by remember { mutableStateOf(false) }

    LaunchedEffect(state.importedPlaylistId) {
        state.importedPlaylistId?.let { id ->
            viewModel.consumeImportedPlaylist()
            onOpenPlaylist(id)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SearchHeader(
            query = state.query,
            onQueryChange = viewModel::onQueryChange,
            onSubmit = {
                focusManager.clearFocus()
                keyboard?.hide()
                viewModel.submit()
            },
            onClear = viewModel::clearQuery,
            onOpenPlaylistUrlImport = { playlistUrlDialogOpen = true },
        )

        when {
            !state.isSearchable -> HistoryAndEmpty(
                history = state.history,
                onSearch = { query ->
                    focusManager.clearFocus()
                    keyboard?.hide()
                    viewModel.submit(query)
                },
                onOpenItem = { item ->
                    focusManager.clearFocus()
                    keyboard?.hide()
                    when (item.type) {
                        SearchHistoryType.QUERY -> viewModel.submit(item.title)
                        SearchHistoryType.SONG -> item.asSongOrNull()?.let { song ->
                            viewModel.recordSong(song)
                            playerViewModel.playSong(song)
                        }
                        SearchHistoryType.ARTIST -> item.asArtistOrNull()?.let { artist ->
                            viewModel.recordArtist(artist)
                            onOpenArtist(artist)
                        }
                        SearchHistoryType.ALBUM -> item.asAlbumOrNull()?.let { album ->
                            viewModel.recordAlbum(album)
                            onOpenAlbum(album)
                        }
                    }
                },
                onDelete = viewModel::deleteHistory,
                onClear = viewModel::clearHistory,
            )

            else -> {
                SearchTabs(selected = state.tab, onSelect = viewModel::selectTab)
                if (state.isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.Transparent,
                    )
                }
                SearchResults(
                    state = state,
                    onRetry = viewModel::retry,
                    onLoadMore = viewModel::loadMore,
                    onPlaySong = { song ->
                        viewModel.recordSong(song)
                        // When user clicks song title, go to album detail screen
                        // using the artist name to find the album
                        onOpenAlbum(
                            com.akita.app.domain.model.PlaylistSummary(
                                url = song.url,
                                name = song.title,
                                uploader = song.artist,
                                thumbnailUrl = song.thumbnailUrl,
                                itemCount = 1
                            )
                        )
                    },
                    onSongOptions = { actionsSong = it },
                    onImportPlaylist = viewModel::importPlaylist,
                    onOpenArtist = { artist ->
                        viewModel.recordArtist(artist)
                        onOpenArtist(artist)
                    },
                    onOpenAlbum = { album ->
                        viewModel.recordAlbum(album)
                        onOpenAlbum(album)
                    },
                    onClearQuery = viewModel::clearQuery,
                )
            }
        }
    }

    state.importing?.let { playlist ->
        ImportDialog(playlistName = playlist)
    }

    state.importError?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissImportError,
            title = { Text("Import failed") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissImportError) { Text("OK") }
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

    if (playlistUrlDialogOpen) {
        PlaylistUrlImportDialog(
            onDismiss = { playlistUrlDialogOpen = false },
            onImport = { url ->
                playlistUrlDialogOpen = false
                viewModel.importPlaylistUrl(url)
            },
        )
    }
}

@Composable
private fun SearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    onOpenPlaylistUrlImport: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenPlaylistUrlImport) {
                Text("Import URL")
            }
        }
        TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp)),
            placeholder = { Text("Songs, artists, albums…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}

@Composable
private fun SearchTabs(selected: SearchTab, onSelect: (SearchTab) -> Unit) {
    ScrollableTabRow(
        selectedTabIndex = selected.ordinal,
        edgePadding = 0.dp,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.primary,
        divider = {},
    ) {
        SearchTab.entries.forEach { tab ->
            Tab(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                text = { Text(tab.label) },
            )
        }
    }
}

@Composable
private fun SearchResults(
    state: SearchUiState,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onPlaySong: (Song) -> Unit,
    onSongOptions: (Song) -> Unit,
    onImportPlaylist: (PlaylistSummary) -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenAlbum: (PlaylistSummary) -> Unit,
    onClearQuery: () -> Unit,
) {
    val listState = rememberLazyListState()
    val totalCount = when (state.tab) {
        SearchTab.SONGS -> state.songs.size + state.artists.size
        SearchTab.ARTISTS -> state.artists.size
        SearchTab.PLAYLISTS, SearchTab.ALBUMS -> state.playlists.size
        SearchTab.VIDEOS -> state.songs.size
    }

    LaunchedEffect(listState, totalCount, state.tab) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { lastVisible ->
                if (lastVisible != null && totalCount > 0 && lastVisible >= totalCount - 3) {
                    onLoadMore()
                }
            }
    }

    when {
        state.isLoading && state.songs.isEmpty() && state.playlists.isEmpty() && state.artists.isEmpty() ->
            Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
                repeat(6) { SongRowSkeleton() }
            }

        state.error != null &&
            state.songs.isEmpty() &&
            state.playlists.isEmpty() &&
            state.artists.isEmpty() -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = state.error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry) { Text("Retry") }
        }

        state.isEmpty -> EmptyState(
            icon = Icons.Rounded.SearchOff,
            title = "Nothing found",
            message = "No results for \"${state.submittedQuery}\" in ${state.tab.label}. " +
                "Try a different spelling or another tab.",
            actionLabel = "Clear search",
            onAction = onClearQuery,
        )

        else -> LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            if (state.error != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = state.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetry) { Text("Retry") }
                    }
                }
            }
            when (state.tab) {
                SearchTab.PLAYLISTS -> items(state.playlists, key = { it.url }) { playlist ->
                    PlaylistResultRow(
                        playlist = playlist,
                        typeLabel = "Playlist",
                        onClick = { onImportPlaylist(playlist) },
                    )
                }
                SearchTab.ALBUMS -> items(state.playlists, key = { it.url }) { album ->
                    PlaylistResultRow(
                        playlist = album,
                        typeLabel = "Album",
                        onClick = { onOpenAlbum(album) },
                    )
                }
                SearchTab.ARTISTS -> items(state.artists, key = { it.url }) { artist ->
                    ArtistResultRow(artist = artist, onClick = { onOpenArtist(artist) })
                }
                SearchTab.SONGS -> {
                    if (state.artists.isNotEmpty()) {
                        item {
                            Text(
                                "Artists",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp),
                            )
                        }
                        items(state.artists, key = { "artist-${it.url}" }) { artist ->
                            ArtistResultRow(artist = artist, onClick = { onOpenArtist(artist) })
                        }
                    }
                    itemsIndexed(state.songs, key = { _, song -> song.id }) { _, song ->
                        SongRow(
                            song = song,
                            onClick = { onPlaySong(song) },
                            trailing = {
                                IconButton(onClick = { onSongOptions(song) }) {
                                    Icon(
                                        Icons.Rounded.MoreVert,
                                        contentDescription = "Song options",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        )
                    }
                }
                SearchTab.VIDEOS -> itemsIndexed(state.songs, key = { _, song -> song.id }) { _, song ->
                    SongRow(
                        song = song,
                        onClick = { onPlaySong(song) },
                        trailing = {
                            IconButton(onClick = { onSongOptions(song) }) {
                                Icon(
                                    Icons.Rounded.MoreVert,
                                    contentDescription = "Song options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                }
            }
            if (state.isLoadingMore) {
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(96.dp)) }
        }
    }
}

@Composable
private fun PlaylistResultRow(
    playlist: PlaylistSummary,
    typeLabel: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.PlaylistAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!playlist.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(56.dp),
                )
            }
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(typeLabel)
                    playlist.uploader?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                    playlist.itemCount?.let { append(" · $it songs") }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.AutoMirrored.Rounded.PlaylistAdd,
            contentDescription = "Import playlist",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun ArtistResultRow(artist: ArtistSummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = artist.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(50)),
        )
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryAndEmpty(
    history: List<SearchHistoryItem>,
    onSearch: (String) -> Unit,
    onOpenItem: (SearchHistoryItem) -> Unit,
    onDelete: (SearchHistoryItem) -> Unit,
    onClear: () -> Unit,
) {
    if (history.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.Search,
            title = "Search the entire YouTube catalog",
            message = "Search the entire YouTube catalog",
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Recent searches",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClear) { Text("Clear") }
            }
        }
        items(history, key = { it.id }) { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            if (item.type == SearchHistoryType.QUERY) {
                                onSearch(item.title)
                            } else {
                                onOpenItem(item)
                            }
                        },
                        onLongClick = { onDelete(item) },
                    )
                    .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!item.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when (item.type) {
                            SearchHistoryType.QUERY -> "Search"
                            SearchHistoryType.SONG -> item.subtitle
                                ?.takeIf(String::isNotBlank)
                                ?.let { it }
                                ?: ""
                            SearchHistoryType.ARTIST -> ""
                            SearchHistoryType.ALBUM -> item.subtitle
                                ?.takeIf(String::isNotBlank)
                                ?.let { it }
                                ?: ""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { onDelete(item) }) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Remove",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportDialog(playlistName: String) {
    AlertDialog(
        onDismissRequest = { },
        title = { Text("Importing playlist") },
        text = {
            Column {
                Text(playlistName, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text(
                    "Reading the playlist from YouTube. Longer playlists take a few seconds.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { },
    )
}

@Composable
private fun PlaylistUrlImportDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit,
) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import YouTube playlist") },
        text = {
            Column {
                Text(
                    text = "Paste a public YouTube playlist URL. The URL must include a list parameter.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(16.dp))
                TextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Playlist URL") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onImport(url) },
                enabled = url.isNotBlank(),
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
