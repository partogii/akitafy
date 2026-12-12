package com.akita.app.ui.navigation

object Routes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val LIKED = "liked"
    const val DOWNLOADS = "downloads"
    const val NOW_PLAYING = "now_playing"
    const val QUEUE = "queue"
    const val LYRICS = "lyrics"
    const val PLAYLIST = "playlist/{playlistId}"
    const val ARTIST = "artist/{artistName}/{artistImageUrl}"
    const val ALBUM = "album/{albumUrl}/{albumName}"
    const val SNAKE_GAME = "snake_game/{playlistId}"

    fun playlist(id: Long) = "playlist/$id"
    fun artist(name: String, imageUrl: String?) =
        "artist/${android.net.Uri.encode(name)}/${android.net.Uri.encode(imageUrl ?: "none")}"
    fun album(url: String, name: String) = "album/${android.net.Uri.encode(url)}/${android.net.Uri.encode(name)}"
    fun snakeGame(id: Long) = "snake_game/$id"

    val bottomBarRoutes = setOf(HOME, SEARCH, LIBRARY, SETTINGS)
}
