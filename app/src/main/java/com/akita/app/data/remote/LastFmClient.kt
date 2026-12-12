package com.akita.app.data.remote

import com.akita.app.core.AkitaException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class LastFmRecommendation(
    val artist: String,
    val track: String? = null,
) {
    val searchQuery: String
        get() = listOf(artist, track).filterNotNull().filter { it.isNotBlank() }.joinToString(" ")
}

/** Optional metadata-only fallback. Playback and catalog resolution remain with NewPipe. */
@Singleton
class LastFmClient @Inject constructor(
    private val client: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun trackTags(
        artist: String,
        track: String,
        apiKey: String,
    ): List<String> = withContext(Dispatchers.IO) {
        if (artist.isBlank() || track.isBlank() || apiKey.isBlank()) return@withContext emptyList()
        val response = runCatching {
            request("track.getInfo", apiKey, artist, track, limit = 1)
        }.getOrNull() ?: return@withContext emptyList()
        response.track?.toptags?.tags.orEmpty().mapNotNull { it.name?.trim()?.takeIf { value -> value.isNotBlank() } }
    }

    suspend fun artistTags(
        artist: String,
        apiKey: String,
    ): List<String> = withContext(Dispatchers.IO) {
        if (artist.isBlank() || apiKey.isBlank()) return@withContext emptyList()
        val response = runCatching {
            request("artist.getInfo", apiKey, artist, track = null, limit = 1)
        }.getOrNull() ?: return@withContext emptyList()
        response.artistInfo?.tags?.tags.orEmpty().mapNotNull { it.name?.trim()?.takeIf { value -> value.isNotBlank() } }
    }

    suspend fun recommendations(
        artist: String,
        track: String,
        apiKey: String,
        limit: Int,
    ): List<LastFmRecommendation> = withContext(Dispatchers.IO) {
        if (artist.isBlank() || apiKey.isBlank()) return@withContext emptyList()
        val tracks = runCatching {
            val response = request(
                method = "track.getsimilar",
                apiKey = apiKey,
                artist = artist,
                track = track,
                limit = limit,
            )
            response.similarTracks?.tracks.orEmpty().mapNotNull { item ->
                val name = item.name?.trim().orEmpty()
                val itemArtist = item.artist?.name?.trim().orEmpty()
                if (name.isBlank() || itemArtist.isBlank()) null else LastFmRecommendation(itemArtist, name)
            }
        }.getOrDefault(emptyList())
        val artists = runCatching {
            val response = request(
                method = "artist.getsimilar",
                apiKey = apiKey,
                artist = artist,
                limit = limit,
            )
            response.similarArtists?.artists.orEmpty().mapNotNull { item ->
                item.name?.trim()?.takeIf { it.isNotBlank() }?.let { LastFmRecommendation(it) }
            }
        }.getOrDefault(emptyList())
        (tracks + artists)
            .distinctBy { it.searchQuery.lowercase() }
            .take(limit)
    }

    suspend fun similarArtistNames(
        artist: String,
        apiKey: String,
        limit: Int,
    ): List<String> = withContext(Dispatchers.IO) {
        if (artist.isBlank() || apiKey.isBlank()) return@withContext emptyList()
        runCatching {
            request(
                method = "artist.getsimilar",
                apiKey = apiKey,
                artist = artist,
                limit = limit,
            ).similarArtists?.artists.orEmpty()
                .mapNotNull { item -> item.name?.trim()?.takeIf(String::isNotBlank) }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .take(limit)
        }.getOrDefault(emptyList())
    }

    suspend fun similarTrackRecommendations(
        artist: String,
        track: String,
        apiKey: String,
        limit: Int,
    ): List<LastFmRecommendation> = withContext(Dispatchers.IO) {
        if (artist.isBlank() || track.isBlank() || apiKey.isBlank()) return@withContext emptyList()
        runCatching {
            request(
                method = "track.getsimilar",
                apiKey = apiKey,
                artist = artist,
                track = track,
                limit = limit,
            ).similarTracks?.tracks.orEmpty().mapNotNull { item ->
                val name = item.name?.trim().orEmpty()
                val itemArtist = item.artist?.name?.trim().orEmpty()
                if (name.isBlank() || itemArtist.isBlank()) null else LastFmRecommendation(itemArtist, name)
            }
        }.getOrDefault(emptyList())
    }

    private fun request(
        method: String,
        apiKey: String,
        artist: String,
        track: String? = null,
        limit: Int,
    ): LastFmResponse {
        val url = ENDPOINT.toHttpUrl().newBuilder()
            .addQueryParameter("method", method)
            .addQueryParameter("artist", artist)
            .apply { track?.takeIf { it.isNotBlank() }?.let { addQueryParameter("track", it) } }
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("format", "json")
            .addQueryParameter("limit", limit.coerceIn(1, 50).toString())
            .build()
        val body = runCatching {
            client.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
                if (!response.isSuccessful) throw AkitaException.Http(response.code)
                response.body?.string().orEmpty()
            }
        }.getOrElse { error ->
            throw if (error is AkitaException) error else AkitaException.NoNetwork(error)
        }
        val response = runCatching { json.decodeFromString(LastFmResponse.serializer(), body) }
            .getOrElse { throw AkitaException.Extraction("Could not read Last.fm recommendations.", it) }
        if (response.error != null) {
            throw AkitaException.Extraction(response.message ?: "Last.fm rejected the API key.")
        }
        return response
    }

    @Serializable
    private data class LastFmResponse(
        val error: Int? = null,
        val message: String? = null,
        val similartracks: SimilarTracks? = null,
        val similarartists: SimilarArtists? = null,
        val track: TrackInfo? = null,
        val artist: ArtistInfo? = null,
    ) {
        val similarTracks get() = similartracks
        val similarArtists get() = similarartists
        val trackInfo get() = track
        val artistInfo get() = artist
    }

    @Serializable
    private data class TrackInfo(
        val toptags: TagList? = null,
    )

    @Serializable
    private data class ArtistInfo(
        val tags: TagList? = null,
    )

    @Serializable
    private data class TagList(
        val tag: List<Tag> = emptyList(),
    ) {
        val tags get() = tag
    }

    @Serializable
    private data class Tag(
        val name: String? = null,
    )

    @Serializable
    private data class SimilarTracks(
        val track: List<SimilarTrack> = emptyList(),
    ) {
        val tracks get() = track
    }

    @Serializable
    private data class SimilarTrack(
        val name: String? = null,
        val artist: Artist? = null,
    )

    @Serializable
    private data class SimilarArtists(
        val artist: List<Artist> = emptyList(),
    ) {
        val artists get() = artist
    }

    @Serializable
    private data class Artist(
        val name: String? = null,
    )

    private companion object {
        const val ENDPOINT = "https://ws.audioscrobbler.com/2.0/"
    }
}
