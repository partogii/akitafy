package com.akita.app.ui.screens.liked

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akita.app.core.openInBrave
import com.akita.app.core.shareSong
import com.akita.app.domain.model.Song
import com.akita.app.ui.components.EmptyState
import com.akita.app.ui.components.SongActionsSheet
import com.akita.app.ui.components.SongRow
import com.akita.app.ui.player.PlayerViewModel
import com.akita.app.ui.theme.AkitafyCream
import com.akita.app.ui.theme.AkitafyRed
import com.akita.app.ui.theme.AkitafyRedDeep

@Composable
fun LikedScreen(
    onBack: () -> Unit,
    onSearch: () -> Unit,
    viewModel: LikedViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var actionsSong by remember { mutableStateOf<Song?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            LikedHeader(
                count = songs.size,
                onBack = onBack,
                onPlayAll = { if (songs.isNotEmpty()) playerViewModel.play(songs, 0) },
                onShuffle = { if (songs.isNotEmpty()) playerViewModel.play(songs, 0, shuffle = true) },
            )
        }

        if (songs.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Favorite,
                    title = "Nothing liked yet",
                    message = "Tap the heart next to any song and it will show up here, ready to play.",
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
                        IconButton(onClick = { actionsSong = song }) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = "Song options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
            }
            item { Spacer(Modifier.height(100.dp)) }
        }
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

@Composable
private fun LikedHeader(
    count: Int,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color(0xFF17402B),
                    0.6f to Color(0xFF0C1A12),
                    1f to MaterialTheme.colorScheme.background,
                ),
            )
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 18.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(AkitafyRed, AkitafyRedDeep))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = AkitafyCream,
                    modifier = Modifier.size(54.dp),
                )
            }
            Spacer(Modifier.size(16.dp))
            Column {
                Text(
                    text = "Liked songs",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$count ${if (count == 1) "song" else "songs"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onPlayAll,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = CircleShape,
                enabled = count > 0,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(6.dp))
                Text("Play all")
            }
            Button(
                onClick = onShuffle,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                shape = CircleShape,
                enabled = count > 0,
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Shuffle")
            }
        }
    }
}
