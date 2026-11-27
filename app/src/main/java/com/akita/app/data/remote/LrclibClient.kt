package com.akita.app.data.remote

import com.akita.app.core.AkitaException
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

        val queries = buildList {
            // 1. Full title as-is + artist
            add(artist to song.title)
            // 2. Title without ft./feat. part + artist
            add(artist to TitleCleaner.stripFeatured(song.title))
            // 3. Title as-is + combined artists
            if (!featured.isNullOrBlank()) {
                add("$artist $featured".trim() to song.title)
            }
            // 4. Title as-is, no artist filter
            add("" to song.title)
        }.distinctBy { "${it.first.lowercase()}|${it.second.lowercase()}" }

        for ((candidateArtist, candidateTitle) in queries) {
            val result = search(candidateArtist, candidateTitle, song.durationMs)
            if (result != null) return@withContext result
        }
        throw AkitaException.NotFound("Lyrics")
    }

    private fun search(artist: String, title: String, durationMs: Long): Lyrics? {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder().apply {
            addQueryParameter("track_name", title)
            if (artist.isNotBlank()) addQueryParameter("artist_name", artist)
        }.build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Akita/1.0 (https://github.com/akita-app)")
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

        val featured = TitleCleaner.extractFeatured(title)

        val candidates = if (featured != null) {
            val withFeatured = results.filter { track ->
                track.artistName.contains(featured, ignoreCase = true)
            }
            if (withFeatured.isNotEmpty()) withFeatured else results
        } else {
            results
        }

        val best = candidates
            .filter { track ->
                if (durationMs > 0 && track.duration != null) {
                    val trackDuration = track.duration.times(1000).toLong()
                    kotlin.math.abs(trackDuration - durationMs) <= 10_000
                } else {
                    true
                }
            }
            .maxByOrNull { score(it, artist, title, durationMs) }
            ?: return null
        if (score(best, artist, title, durationMs) < MIN_SCORE) return null
        if (best.instrumental) {
            return Lyrics(
                songId = "",
                instrumental = true,
                matchedTitle = best.trackName,
                matchedArtist = best.artistName,
            )
        }
        val synced = best.syncedLyrics
        val plain = best.plainLyrics
        if (synced.isNullOrBlank() && plain.isNullOrBlank()) return null

        val lines = LrcParser.parse(synced)
        return Lyrics(
            songId = "",
            lines = lines,
            plainText = plain?.takeIf { it.isNotBlank() } ?: if (lines.isEmpty()) synced else null,
            matchedTitle = best.trackName,
            matchedArtist = best.artistName,
        )
    }

    private fun score(track: LrclibTrack, artist: String, title: String, durationMs: Long): Int {
        var score = 0
        val trackTitle = TitleCleaner.normalized(track.trackName)
        val wantedTitle = TitleCleaner.normalized(title)
        if (trackTitle == wantedTitle) score += 60
        else if (trackTitle.contains(wantedTitle) || wantedTitle.contains(trackTitle)) score += 35

        val trackArtist = TitleCleaner.normalized(track.artistName)
        val wantedArtist = TitleCleaner.normalized(artist)
        if (wantedArtist.isNotBlank() && trackArtist.isNotBlank()) {
            if (trackArtist == wantedArtist) score += 25
            else if (trackArtist.contains(wantedArtist) || wantedArtist.contains(trackArtist)) score += 15
        }
        val featured = TitleCleaner.extractFeatured(title)
        if (!featured.isNullOrBlank()) {
            val wantedFeatured = TitleCleaner.normalized(featured)
            if (wantedFeatured.isNotBlank() && trackArtist.contains(wantedFeatured)) score += 20
        }

        val trackDuration = track.duration?.times(1000)?.toLong()
        if (trackDuration != null && durationMs > 0) {
            val delta = kotlin.math.abs(trackDuration - durationMs)
            if (delta < 3_000) score += 20
            else if (delta < 10_000) score += 8
        }
        if (!track.syncedLyrics.isNullOrBlank()) score += 5
        return score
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
        const val MIN_SCORE = 45
        val ListSerializer = kotlinx.serialization.builtins.ListSerializer(LrclibTrack.serializer())
    }
}
