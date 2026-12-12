package com.akita.app.ui.screens.album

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.akita.app.domain.model.Song
import com.akita.app.ui.components.AlbumHeaderSkeleton
import com.akita.app.ui.components.SongRow
import com.akita.app.ui.components.SongRowSkeleton

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AlbumScreen(
    albumUrl: String,
    fallbackTitle: String,
    onBack: () -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    viewModel: AlbumViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(albumUrl) { viewModel.load(albumUrl) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.title.ifBlank { fallbackTitle }, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        when {
            state.isLoading -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                item { AlbumHeaderSkeleton() }
                items(6) { SongRowSkeleton() }
            }
            state.error != null -> Text(
                text = state.error.orEmpty(),
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                color = MaterialTheme.colorScheme.error,
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        Box(
                            modifier = Modifier.size(112.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Album, contentDescription = null)
                            AsyncImage(
                                model = state.thumbnailUrl,
                                contentDescription = state.title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                state.title.ifBlank { fallbackTitle },
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 2,
                            )
                            Text(
                                state.artist.ifBlank { "Album" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                            if (state.songs.isNotEmpty()) {
                                TextButton(onClick = { onPlaySong(state.songs.first(), state.songs) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Text("Play album")
                                }
                            }
                        }
                    }
                }
                items(state.songs, key = { it.id }) { song ->
                    SongRow(
                        song = song,
                        onClick = { onPlaySong(song, state.songs) },
                        modifier = Modifier.padding(vertical = 3.dp),
                    )
                }
                item { Spacer(Modifier.height(96.dp)) }
            }
        }
    }
}
