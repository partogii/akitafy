package com.akita.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.akita.app.domain.model.Song
import com.akita.app.ui.components.MiniPlayer
import com.akita.app.ui.navigation.Routes
import com.akita.app.ui.player.PlayerViewModel
import com.akita.app.ui.screens.about.AboutScreen
import com.akita.app.ui.screens.album.AlbumScreen
import com.akita.app.ui.screens.downloads.DownloadsScreen
import com.akita.app.ui.screens.home.HomeScreen
import com.akita.app.ui.screens.library.LibraryScreen
import com.akita.app.ui.screens.liked.LikedScreen
import com.akita.app.ui.screens.lyrics.LyricsScreen
import com.akita.app.ui.screens.nowplaying.NowPlayingScreen
import com.akita.app.ui.screens.artist.ArtistScreen
import com.akita.app.ui.screens.playlist.PlaylistDetailScreen
import com.akita.app.ui.screens.snake.SnakeGameScreen
import com.akita.app.ui.screens.queue.QueueScreen
import com.akita.app.ui.screens.search.SearchScreen
import com.akita.app.ui.screens.settings.SettingsScreen

private data class BottomDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

private val bottomDestinations = listOf(
    BottomDestination(Routes.HOME, "Home", Icons.Outlined.Home, Icons.Rounded.Home),
    BottomDestination(Routes.SEARCH, "Search", Icons.Outlined.Search, Icons.Rounded.Search),
    BottomDestination(Routes.LIBRARY, "Library", Icons.Outlined.LibraryMusic, Icons.Rounded.LibraryMusic),
    BottomDestination(Routes.SETTINGS, "Settings", Icons.Outlined.Settings, Icons.Rounded.Settings),
)

@Composable
fun AkitaApp(
    navController: NavHostController = rememberNavController(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
    onCheckForUpdates: () -> Unit = {},
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in Routes.bottomBarRoutes
    val playerState by playerViewModel.state.collectAsStateWithLifecycle()

    fun playSong(song: Song) = playerViewModel.playSong(song)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column(Modifier.navigationBarsPadding()) {
                if (playerState.currentSong != null && currentRoute != Routes.NOW_PLAYING) {
                    MiniPlayer(
                        state = playerState,
                        onExpand = { navController.navigate(Routes.NOW_PLAYING) },
                        onTogglePlay = playerViewModel::togglePlayPause,
                        onNext = playerViewModel::next,
                    )
                }
                if (showBottomBar) {
                    AkitaBottomBar(
                        currentRoute = currentRoute,
                        onSelect = { route ->
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onSearch = { navController.navigateToTab(Routes.SEARCH) },
                    onOpenLiked = { navController.navigate(Routes.LIKED) },
                    onPlaySong = { song, queue -> playerViewModel.play(queue, queue.indexOf(song)) },
                    onOpenSettings = { navController.navigateToTab(Routes.SETTINGS) },
                )
            }
            composable(Routes.SEARCH) {
                SearchScreen(
                    onOpenPlaylist = { id -> navController.navigate(Routes.playlist(id)) },
                    onOpenArtist = { artist ->
                        navController.navigate(Routes.artist(artist.name, artist.thumbnailUrl))
                    },
                    onOpenAlbum = { album -> navController.navigate(Routes.album(album.url, album.name)) },
                )
            }
            composable(Routes.LIBRARY) {
                LibraryScreen(
                    onOpenLiked = { navController.navigate(Routes.LIKED) },
                    onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) },
                    onOpenPlaylist = { id -> navController.navigate(Routes.playlist(id)) },
                    onSearch = { navController.navigateToTab(Routes.SEARCH) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onOpenAbout = { navController.navigate(Routes.ABOUT) },
                    onCheckForUpdates = onCheckForUpdates,
                )
            }
            composable(Routes.ABOUT) {
                AboutScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.NOW_PLAYING) {
                NowPlayingScreen(
                    onBack = { navController.popBackStack() },
                    onOpenQueue = { navController.navigate(Routes.QUEUE) },
                )
            }
            composable(Routes.QUEUE) {
                QueueScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.LYRICS) {
                LyricsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.LIKED) {
                LikedScreen(
                    onBack = { navController.popBackStack() },
                    onSearch = { navController.navigateToTab(Routes.SEARCH) },
                )
            }
            composable(Routes.DOWNLOADS) {
                DownloadsScreen(
                    onBack = { navController.popBackStack() },
                    onSearch = { navController.navigateToTab(Routes.SEARCH) },
                )
            }
            composable(
                route = Routes.PLAYLIST,
                arguments = listOf(navArgument("playlistId") { type = NavType.LongType }),
            ) {
                PlaylistDetailScreen(
                    onBack = { navController.popBackStack() },
                    onSearch = { navController.navigateToTab(Routes.SEARCH) },
                )
            }
            composable(
                route = Routes.ARTIST,
                arguments = listOf(
                    navArgument("artistName") { type = NavType.StringType },
                    navArgument("artistImageUrl") { type = NavType.StringType },
                ),
            ) {
                val name = it.arguments?.getString("artistName").orEmpty()
                val imageUrl = it.arguments?.getString("artistImageUrl")?.takeUnless { value -> value == "none" }
                ArtistScreen(
                    artistName = name,
                    artistImageUrl = imageUrl,
                    onBack = { navController.popBackStack() },
                    onPlaySong = { song, queue -> playerViewModel.play(queue, queue.indexOf(song)) },
                    onOpenAlbum = { album -> navController.navigate(Routes.album(album.url, album.name)) },
                )
            }
            composable(
                route = Routes.ALBUM,
                arguments = listOf(
                    navArgument("albumUrl") { type = NavType.StringType },
                    navArgument("albumName") { type = NavType.StringType },
                ),
            ) {
                val url = it.arguments?.getString("albumUrl").orEmpty()
                val name = it.arguments?.getString("albumName").orEmpty()
                AlbumScreen(
                    albumUrl = url,
                    fallbackTitle = name,
                    onBack = { navController.popBackStack() },
                    onPlaySong = { song, queue -> playerViewModel.play(queue, queue.indexOf(song)) },
                )
            }
            composable(
                route = Routes.SNAKE_GAME,
                arguments = listOf(navArgument("playlistId") { type = NavType.LongType }),
            ) {
                SnakeGameScreen(onClose = { navController.popBackStack() })
            }
        }
    }
}

private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun AkitaBottomBar(
    currentRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 0.dp,
    ) {
        bottomDestinations.forEach { destination ->
            val selected = currentRoute == destination.route
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(destination.route) },
                icon = {
                    Icon(
                        imageVector = if (selected) destination.selectedIcon else destination.icon,
                        contentDescription = destination.label,
                    )
                },
                label = { Text(destination.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}
