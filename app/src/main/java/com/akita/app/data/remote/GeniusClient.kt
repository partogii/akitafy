package com.akita.app.data.remote

import com.akita.app.core.AkitaException
import com.akita.app.domain.model.Lyrics
import com.akita.app.domain.model.Song
import com.akita.app.domain.util.TitleCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeniusClient @Inject constructor(
    private val client: OkHttpClient,
) {
    suspend fun findLyrics(song: Song, apiKey: String): Lyrics = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) throw AkitaException.NotFound("Lyrics")
        val (artist, title) = TitleCleaner.splitArtistTitle(song.title, song.artist)
        val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
        val searchUrl = "https://api.genius.com/search?q=${java.net.URLEncoder.encode(query, "UTF-8")}"
        val searchBody = client.newCall(
            Request.Builder().url(searchUrl).header("Authorization", "Bearer $apiKey").get().build(),
        ).execute().use { response ->
            if (!response.isSuccessful) throw AkitaException.Http(response.code)
            response.body?.string().orEmpty()
        }
        val songUrl = Regex("\"url\":\\s*\"(https://genius.com/[^\"]+)\"").find(searchBody)?.groupValues?.get(1)
            ?: throw AkitaException.NotFound("Lyrics")
        val html = client.newCall(Request.Builder().url(songUrl).get().build()).execute().use { response ->
            if (!response.isSuccessful) throw AkitaException.Http(response.code)
            response.body?.string().orEmpty()
        }
        val lyrics = extractLyrics(html) ?: throw AkitaException.NotFound("Lyrics")
        Lyrics(
            songId = "",
            plainText = lyrics,
            matchedTitle = title,
            matchedArtist = artist,
        )
    }

    private fun extractLyrics(html: String): String? {
        val containers = Regex("data-lyrics-container=\"true\"[^>]*>(.*?)</div>", RegexOption.DOT_MATCHES_ALL)
            .findAll(html).map { it.groupValues[1] }.toList()
        if (containers.isEmpty()) return null
        val text = containers.joinToString("\n") { stripTags(it) }
            .replace(Regex("""\s{3,}"""), "\n\n")
            .trim()
        return text.takeIf { it.isNotBlank() }
    }

    private fun stripTags(html: String): String =
        html.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#39;", "'")
            .replace("&quot;", "\"")
            .trim()
}
