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
class AzLyricsClient @Inject constructor(
    private val client: OkHttpClient,
) {
    suspend fun findLyrics(song: Song): Lyrics = withContext(Dispatchers.IO) {
        val (artist, title) = TitleCleaner.splitArtistTitle(song.title, song.artist)
        val artistNorm = artist.lowercase().replace(Regex("[^a-z0-9]"), "")
        val titleNorm = TitleCleaner.cleanTitle(title, keepFeatured = false)
            .lowercase().replace(Regex("[^a-z0-9]"), "")
        if (artistNorm.isBlank() || titleNorm.isBlank()) throw AkitaException.NotFound("Lyrics")

        val url = "https://www.azlyrics.com/lyrics/$artistNorm/$titleNorm.html"
        val html = fetchWithRetry(url)
        val lyrics = extractLyrics(html) ?: throw AkitaException.NotFound("Lyrics")
        Lyrics(
            songId = "",
            plainText = lyrics,
            matchedTitle = title,
            matchedArtist = artist,
        )
    }

    private suspend fun fetchWithRetry(url: String): String {
        var attempt = 0
        while (true) {
            try {
                val response = client.newCall(Request.Builder().url(url).get().build()).execute()
                if (response.code == 404) throw AkitaException.NotFound("Lyrics")
                if (response.code == 429) {
                    if (attempt >= 3) throw AkitaException.Http(429)
                    attempt++
                    delay(1000L * attempt)
                    response.close()
                    continue
                }
                if (!response.isSuccessful) throw AkitaException.Http(response.code)
                val body = response.body?.string().orEmpty()
                response.close()
                return body
            } catch (e: AkitaException.NotFound) {
                throw e
            } catch (e: AkitaException) {
                throw e
            } catch (e: Exception) {
                if (attempt >= 3) throw AkitaException.NoNetwork(e)
                attempt++
                delay(500L * attempt)
            }
        }
    }

    private fun extractLyrics(html: String): String? {
        val marker = "Sorry about that."
        val index = html.indexOf(marker)
        if (index < 0) return null
        val after = html.substring(index + marker.length)
        val end = after.indexOf("</div>")
        if (end < 0) return null
        val block = after.substring(0, end)
        val text = block.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#39;", "'")
            .replace("&quot;", "\"")
            .trim()
        return text.takeIf { it.isNotBlank() && it.length > 20 }
    }
}
