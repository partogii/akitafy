package com.akita.app.core

/**
 * Extracts a YouTube video id from the many URL shapes users can throw at Akitafy.
 * Kept free of Android imports so it can be unit tested.
 */
object YouTubeLink {

    private val patterns = listOf(
        Regex("""(?:v=|/shorts/|youtu\.be/|/embed/|/live/|/v/)([A-Za-z0-9_-]{11})"""),
        Regex("""^([A-Za-z0-9_-]{11})$"""),
    )

    fun parseVideoId(input: String?): String? {
        if (input.isNullOrBlank()) return null
        patterns.forEach { pattern ->
            pattern.find(input.trim())?.let { match -> return match.groupValues[1] }
        }
        return null
    }

    fun parseSongVideoId(id: String?, url: String?): String? =
        parseVideoId(id) ?: parseVideoId(url)

    fun watchUrl(videoId: String) = "https://www.youtube.com/watch?v=$videoId"
}
