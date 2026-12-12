package com.akita.app.data.remote

import com.akita.app.core.AkitaException
import com.akita.app.data.repository.LyricsCandidateSelector
import com.akita.app.domain.model.Lyrics
import com.akita.app.domain.model.Song
import com.akita.app.domain.util.TitleCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeniusClient @Inject constructor(
    private val client: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }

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
        val result = runCatching {
            json.decodeFromString<GeniusSearchResponse>(searchBody).response.hits
                .map { it.result }
                .firstOrNull { candidate ->
                    LyricsCandidateSelector.matches(song, candidate.title, candidate.primaryArtist.name)
                }
        }.getOrNull() ?: throw AkitaException.NotFound("Lyrics")
        val songUrl = result.url.takeIf { it.startsWith("https://genius.com/") }
            ?: throw AkitaException.NotFound("Lyrics")
        val html = client.newCall(Request.Builder().url(songUrl).get().build()).execute().use { response ->
            if (!response.isSuccessful) throw AkitaException.Http(response.code)
            response.body?.string().orEmpty()
        }
        val lyrics = extractLyrics(html) ?: throw AkitaException.NotFound("Lyrics")
        Lyrics(
            songId = "",
            plainText = lyrics,
            matchedTitle = result.title,
            matchedArtist = result.primaryArtist.name,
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

    @Serializable
    private data class GeniusSearchResponse(
        val response: GeniusSearchData = GeniusSearchData(),
    )

    @Serializable
    private data class GeniusSearchData(
        val hits: List<GeniusHit> = emptyList(),
    )

    @Serializable
    private data class GeniusHit(
        val result: GeniusResult = GeniusResult(),
    )

    @Serializable
    private data class GeniusResult(
        val title: String = "",
        val url: String = "",
        @SerialName("primary_artist") val primaryArtist: GeniusArtist = GeniusArtist(),
    )

    @Serializable
    private data class GeniusArtist(
        val name: String = "",
    )
}
