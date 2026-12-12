package com.akita.app.ui.screens.home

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.akita.app.core.openInBrave
import com.akita.app.core.shareSong
import com.akita.app.domain.model.Song
import com.akita.app.ui.components.AkitafyWordmark
import com.akita.app.ui.components.CoverArt
import com.akita.app.ui.components.EmptyState
import java.io.File
import com.akita.app.ui.components.SectionHeader
import com.akita.app.ui.components.SongActionsSheet
import com.akita.app.ui.components.SongCardSkeleton
import com.akita.app.ui.components.SongRow
import com.akita.app.ui.components.SongRowSkeleton
import com.akita.app.ui.player.PlayerViewModel
import com.akita.app.ui.screens.settings.SettingsViewModel
import com.akita.app.ui.theme.AkitafyCream
import com.akita.app.ui.theme.AkitafyRed
import java.time.LocalTime

@Composable
fun HomeScreen(
    onSearch: () -> Unit,
    onOpenLiked: () -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var actionsSong by remember { mutableStateOf<Song?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            HomeHeader(
                displayName = settings.displayName,
                profilePicturePath = settings.profilePicturePath,
                likedCount = state.likedCount,
                onSearch = onSearch,
                onOpenLiked = onOpenLiked,
                onOpenSettings = onOpenSettings,
            )
        }

        if (
            state.isLoading &&
            state.recentlyPlayed.isEmpty() &&
            state.madeForYou.isEmpty() &&
            state.becauseYouListenedTo.isEmpty() &&
            state.genreSections.isEmpty() &&
            state.trending.isEmpty()
        ) {
            item {
                SectionHeader("Made for you")
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(4) { SongCardSkeleton() }
                }
                SectionHeader("Trending music")
                repeat(4) { SongRowSkeleton() }
            }
        }

        if (state.error != null && state.trending.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = state.error.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = viewModel::refresh) { Text("Retry") }
                }
            }
        }

        if (state.recentlyPlayed.isNotEmpty()) {
            item { SectionHeader("Recently played") }
            items(state.recentlyPlayed.take(5), key = { "recent-${it.id}" }) { song ->
                SongRow(
                    song = song,
                    onClick = { onPlaySong(song, state.recentlyPlayed) },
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
        }

        if (state.madeForYou.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Made for you",
                    actionLabel = "Shuffle",
                    onAction = {
                        playerViewModel.play(state.madeForYou, 0, shuffle = true)
                    },
                )
            }
            item {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(state.madeForYou, key = { "foryou-${it.id}" }) { song ->
                        SongCard(song = song, onClick = {
                            onPlaySong(song, state.madeForYou)
                        }, onLongClick = { actionsSong = song })
                    }
                }
            }
        }

        state.becauseYouListenedTo.forEach { section ->
            if (section.songs.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(12.dp))
                    SectionHeader(title = "Because you listened to ${section.seed.title}")
                }
                item {
                    LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(section.songs, key = { "because-${section.seed.id}-${it.id}" }) { song ->
                            SongCard(
                                song = song,
                                onClick = { onPlaySong(song, section.songs) },
                                onLongClick = { actionsSong = song },
                            )
                        }
                    }
                }
            }
        }

        state.genreSections.forEach { section ->
            item {
                Spacer(Modifier.height(12.dp))
                SectionHeader(title = section.genre)
            }
            item {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(section.songs, key = { "genre-${section.genre}-${it.id}" }) { song ->
                        SongCard(
                            song = song,
                            onClick = { onPlaySong(song, section.songs) },
                            onLongClick = { actionsSong = song },
                        )
                    }
                }
            }
        }

        if (state.trending.isNotEmpty()) {
            item {
                Spacer(Modifier.height(12.dp))
                SectionHeader(
                    title = "Trending music",
                    actionLabel = "Refresh",
                    onAction = viewModel::refresh,
                )
            }
            items(state.trending, key = { "trend-${it.id}" }) { song ->
                SongRow(
                    song = song,
                    onClick = { onPlaySong(song, state.trending) },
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
        }

        if (state.isEmpty && !state.isLoading && state.error == null) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Search,
                    title = "Find your next favourite song",
                    message = "Akitafy searches the whole YouTube catalog. Start with an artist, a track or a mood.",
                    actionLabel = "Search YouTube",
                    onAction = onSearch,
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Text(
                    text = "Streaming from YouTube · ad-free audio · no account",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { Spacer(Modifier.height(96.dp)) }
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
private fun HomeHeader(
    displayName: String,
    profilePicturePath: String?,
    likedCount: Int,
    onSearch: () -> Unit,
    onOpenLiked: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val name = displayName.trim().ifBlank { "there" }
    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> "Good Morning, $name"
        in 12..17 -> "Good Afternoon, $name"
        else -> "Good Evening, $name"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color(0xFF3A1114),
                    0.55f to Color(0xFF150A0B),
                    1f to MaterialTheme.colorScheme.background,
                ),
            )
            .padding(horizontal = 20.dp)
            .padding(top = 18.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AkitafyWordmark(modifier = Modifier.weight(1f))
            if (!profilePicturePath.isNullOrBlank()) {
                AsyncImage(
                    model = File(profilePicturePath),
                    contentDescription = "Profile picture",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenSettings),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Person, contentDescription = "Profile", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = onOpenSettings) {
                Icon(
                    Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = greeting,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "What do you want to hear?",
            style = MaterialTheme.typography.headlineLarge,
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickTile(
                label = "Search",
                icon = Icons.Rounded.Search,
                container = AkitafyRed,
                content = AkitafyCream,
                onClick = onSearch,
                modifier = Modifier.weight(1f),
            )
            QuickTile(
                label = if (likedCount > 0) "Liked · $likedCount" else "Liked songs",
                icon = Icons.Rounded.Favorite,
                container = MaterialTheme.colorScheme.surfaceContainerHigh,
                content = MaterialTheme.colorScheme.onSurface,
                onClick = onOpenLiked,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun QuickTile(
    label: String,
    icon: ImageVector,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
        )
    }
}

@Composable
private fun SongCard(song: Song, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(146.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Box {
            if (song.thumbnailUrl.isNullOrBlank()) {
                CoverArt(url = null, size = 146.dp, corner = 14.dp)
            } else {
                AsyncImage(
                    model = song.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(146.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
            ) {
                IconButton(onClick = onLongClick, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "Song options",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = song.title,
            style = MaterialTheme.typography.titleSmall,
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
