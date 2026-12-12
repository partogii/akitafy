package com.akita.app.data.remote

import com.akita.app.core.AkitaException
import com.akita.app.data.repository.LyricsCandidateSelector
import com.akita.app.domain.model.Lyrics
import com.akita.app.domain.model.Song
import com.akita.app.domain.util.LrcParser
import com.akita.app.domain.util.TitleCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * LRCLIB client (https://lrclib.net). Free, no key, no rate limit worth worrying about.
 * Docs: GET /api/search?track_name=&artist_name= and GET /api/get?track_name=&artist_name=&duration=
 */
@Singleton
class LrclibClient @Inject constructor(
    private val client: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun findLyrics(song: Song): Lyrics = withContext(Dispatchers.IO) {
        val (artist, title) = TitleCleaner.splitArtistTitle(song.title, song.artist)
        val featured = TitleCleaner.extractFeatured(song.title) ?: TitleCleaner.extractFeatured(title)
        val cleanTitle = TitleCleaner.cleanTitle(title)

        val queries = buildList {
            add(artist to cleanTitle)
            add(artist to TitleCleaner.cleanTitle(TitleCleaner.stripFeatured(cleanTitle)))
            if (!featured.isNullOrBlank()) {
                add("$artist $featured".trim() to cleanTitle)
            }
            add("" to cleanTitle)
        }.distinctBy { "${it.first.lowercase()}|${it.second.lowercase()}" }

        for ((candidateArtist, candidateTitle) in queries) {
            val result = search(song, candidateArtist, candidateTitle)
            if (result != null) return@withContext result
        }
        throw AkitaException.NotFound("Lyrics")
    }

    private fun search(song: Song, artist: String, title: String): Lyrics? {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder().apply {
            addQueryParameter("track_name", title)
            if (artist.isNotBlank()) addQueryParameter("artist_name", artist)
        }.build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Akitafy/1.0 (https://github.com/partogii/akitafy)")
            .header("Accept", "application/json")
            .get()
            .build()

        val body = runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw AkitaException.Http(response.code)
                response.body?.string().orEmpty()
            }
        }.getOrElse { error ->
            throw if (error is AkitaException) error else AkitaException.NoNetwork(error)
        }

        val results = runCatching {
            json.decodeFromString(ListSerializer, body)
        }.getOrElse { return null }

        val best = results
            .mapNotNull { track ->
                val synced = track.syncedLyrics
                val plain = track.plainLyrics
                val lyricText = plain?.takeIf { it.isNotBlank() } ?: synced
                if (!track.instrumental && !LyricsCandidateSelector.hasUsableLyrics(lyricText)) {
                    return@mapNotNull null
                }
                val candidateScore = LyricsCandidateSelector.score(
                    song = song,
                    candidateTitle = track.trackName,
                    candidateArtist = track.artistName,
                    candidateDurationMs = track.duration?.times(1000)?.toLong(),
                    hasSyncedLyrics = !synced.isNullOrBlank(),
                ) ?: return@mapNotNull null
                track to candidateScore
            }
            .maxByOrNull { it.second }
            ?.first
            ?: return null
        if (best.instrumental) {
            return Lyrics(
                songId = "",
                instrumental = true,
                matchedTitle = best.trackName,
                matchedArtist = best.artistName,
            )
        }
        val synced = LyricsCandidateSelector.cleanLyrics(best.syncedLyrics)
        val plain = LyricsCandidateSelector.cleanLyrics(best.plainLyrics)
        if (synced.isNullOrBlank() && plain.isNullOrBlank()) return null

        val lines = LrcParser.parse(synced)
        val plainText = plain?.takeIf { LyricsCandidateSelector.hasUsableLyrics(it) }
            ?: synced?.takeIf { lines.isEmpty() && LyricsCandidateSelector.hasUsableLyrics(it) }
        return Lyrics(
            songId = "",
            lines = lines,
            plainText = plainText,
            matchedTitle = best.trackName,
            matchedArtist = best.artistName,
        )
    }

    @Serializable
    private data class LrclibTrack(
        val id: Long = 0,
        @SerialName("trackName") val trackName: String = "",
        @SerialName("artistName") val artistName: String = "",
        @SerialName("albumName") val albumName: String? = null,
        val duration: Double? = null,
        val instrumental: Boolean = false,
        val plainLyrics: String? = null,
        val syncedLyrics: String? = null,
    )

    private companion object {
        val ListSerializer = kotlinx.serialization.builtins.ListSerializer(LrclibTrack.serializer())
    }
}
