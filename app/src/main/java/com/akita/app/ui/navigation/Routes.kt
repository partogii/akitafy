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

    fun playlist(id: Long) = "playlist/$id"

    val bottomBarRoutes = setOf(HOME, SEARCH, LIBRARY, SETTINGS)
}
