package com.akita.app.data.remote

import com.akita.app.core.AkitaException
import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.AudioStream
import com.akita.app.domain.model.ImportedPlaylist
import com.akita.app.domain.model.PlaylistSummary
import com.akita.app.domain.model.SearchPage
import com.akita.app.domain.model.SearchTab
import com.akita.app.domain.model.Song
import com.akita.app.domain.model.VideoPlaybackStream
import com.akita.app.domain.repository.SettingsRepository
import com.akita.app.domain.source.MusicSource
import com.akita.app.domain.source.SearchSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Optional secondary source using the YouTube Data API v3.
 *
 * Quota note: `search.list` costs **100 units** of the default 10,000 units/day, so this is
 * strictly a fallback for when NewPipeExtractor fails. `videos.list` costs 1 unit. Stream URLs
 * cannot be obtained from the Data API, so playback always goes through NewPipeExtractor.
 */
@Singleton
class YouTubeApiMusicSource @Inject constructor(
    private val client: OkHttpClient,
    private val settingsRepository: SettingsRepository,
) : MusicSource {

    override val id: String = "youtube-api"
    override val displayName: String = "YouTube Data API v3"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    override suspend fun search(query: String, tab: SearchTab): SearchSession {
        if (tab == SearchTab.ARTISTS || tab == SearchTab.ALBUMS) {
            throw AkitaException.Unavailable("Artist and album search requires NewPipeExtractor.")
        }
        val key = currentKey()
        return ApiSearchSession(query, tab, key)
    }

    override suspend fun suggestions(query: String): List<String> = emptyList()

    override suspend fun getSong(videoId: String): Song = withContext(Dispatchers.IO) {
        val key = currentKey()
        val url = "https://www.googleapis.com/youtube/v3/videos".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet,contentDetails")
            .addQueryParameter("id", videoId)
            .addQueryParameter("key", key)
            .build()
        val response = call(url.toString())
        val item = response.items.firstOrNull() ?: throw AkitaException.NotFound("Video")
        item.toSong()
    }

    override suspend fun relatedSongs(videoId: String, limit: Int): List<Song> {
        // relatedToVideoId was removed from the Data API in 2023; the router uses NewPipe for this.
        throw AkitaException.Extraction("Related videos are only available through NewPipeExtractor.")
    }

    override suspend fun resolveStream(videoId: String, quality: AudioQuality): AudioStream {
        throw AkitaException.Extraction("The YouTube Data API does not expose audio stream URLs.")
    }

    override suspend fun resolveDownloadStream(videoId: String): AudioStream {
        throw AkitaException.Extraction("Downloads require NewPipeExtractor.")
    }

    override suspend fun videoTags(videoId: String): List<String> = emptyList()

    override suspend fun resolveVideoStream(
        videoId: String,
        quality: AudioQuality,
    ): VideoPlaybackStream {
        throw AkitaException.Unavailable("Video playback requires NewPipeExtractor.")
    }

    override suspend fun importPlaylist(url: String): ImportedPlaylist {
        throw AkitaException.Extraction("Playlist import uses NewPipeExtractor.")
    }

    override suspend fun trending(limit: Int): List<Song> = withContext(Dispatchers.IO) {
        val key = currentKey()
        val requestUrl = "https://www.googleapis.com/youtube/v3/videos".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet,contentDetails")
            .addQueryParameter("chart", "mostPopular")
            .addQueryParameter("videoCategoryId", "10")
            .addQueryParameter("maxResults", limit.coerceIn(1, 50).toString())
            .addQueryParameter("key", key)
            .build()
        call(requestUrl.toString()).items.map { it.toSong() }
    }

    private suspend fun currentKey(): String {
        val key = settingsRepository.settings.first().apiKey
        if (key.isBlank()) {
            throw AkitaException.Extraction("No YouTube Data API key configured.")
        }
        return key
    }

    private fun call(url: String): ApiVideoListResponse = runCatching {
        client.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw AkitaException.Http(response.code, apiError(body))
            }
            json.decodeFromString(ApiVideoListResponse.serializer(), body)
        }
    }.getOrElse { error ->
        throw if (error is AkitaException) error else AkitaException.NoNetwork(error)
    }

    private fun apiError(body: String): String? = runCatching {
        val element = json.parseToJsonElement(body).let { it as? kotlinx.serialization.json.JsonObject }
        val error = element?.get("error") as? kotlinx.serialization.json.JsonObject
        error?.get("message")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
    }.getOrNull()

    private inner class ApiSearchSession(
        private val query: String,
        private val tab: SearchTab,
        private val key: String,
    ) : SearchSession {
        private var nextToken: String? = null
        private var started = false

        override val hasMore: Boolean
            get() = !started || nextToken != null

        override suspend fun loadMore(): SearchPage = withContext(Dispatchers.IO) {
            val type = if (tab == SearchTab.PLAYLISTS) "playlist" else "video"
            val builder = "https://www.googleapis.com/youtube/v3/search".toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet")
                .addQueryParameter("type", type)
                .addQueryParameter("q", query)
                .addQueryParameter("maxResults", "25")
                .addQueryParameter("key", key)
            if (tab == SearchTab.SONGS) builder.addQueryParameter("videoCategoryId", "10")
            nextToken?.let { builder.addQueryParameter("pageToken", it) }

            val body = runCatching {
                client.newCall(Request.Builder().url(builder.build()).get().build()).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw AkitaException.Http(response.code, apiError(text))
                    text
                }
            }.getOrElse { error ->
                throw if (error is AkitaException) error else AkitaException.NoNetwork(error)
            }

            val response = json.decodeFromString(ApiSearchResponse.serializer(), body)
            started = true
            nextToken = response.nextPageToken

            if (tab == SearchTab.PLAYLISTS) {
                val playlists = response.items.mapNotNull { item ->
                    val id = item.id?.playlistId ?: return@mapNotNull null
                    PlaylistSummary(
                        url = "https://www.youtube.com/playlist?list=$id",
                        name = item.snippet?.title.orEmpty().ifBlank { "Playlist" },
                        uploader = item.snippet?.channelTitle,
                        thumbnailUrl = item.snippet?.bestThumbnail(),
                    )
                }
                SearchPage(playlists = playlists, hasMore = nextToken != null)
            } else {
                val ids = response.items.mapNotNull { it.id?.videoId }
                val durations = fetchDurations(ids)
                val songs = response.items.mapNotNull { item ->
                    val videoId = item.id?.videoId ?: return@mapNotNull null
                    val snippet = item.snippet ?: return@mapNotNull null
                    Song(
                        id = videoId,
                        title = snippet.title.ifBlank { videoId },
                        artist = snippet.channelTitle,
                        durationMs = durations[videoId] ?: 0L,
                        thumbnailUrl = snippet.bestThumbnail(),
                        url = NewPipeMusicSource.watchUrl(videoId),
                    )
                }
                SearchPage(songs = songs, hasMore = nextToken != null)
            }
        }

        private fun fetchDurations(ids: List<String>): Map<String, Long> {
            if (ids.isEmpty()) return emptyMap()
            return runCatching {
                val url = "https://www.googleapis.com/youtube/v3/videos".toHttpUrl().newBuilder()
                    .addQueryParameter("part", "contentDetails")
                    .addQueryParameter("id", ids.joinToString(","))
                    .addQueryParameter("maxResults", "50")
                    .addQueryParameter("key", key)
                    .build()
                client.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
                    if (!response.isSuccessful) return emptyMap()
                    val text = response.body?.string().orEmpty()
                    val list = json.decodeFromString(ApiVideoListResponse.serializer(), text)
                    list.items.mapNotNull { item ->
                        val millis = parseIsoDuration(item.contentDetails?.duration) ?: return@mapNotNull null
                        item.id to millis
                    }.toMap()
                }
            }.getOrDefault(emptyMap())
        }
    }

    private fun parseIsoDuration(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        return runCatching { Duration.parse(value).toMillis() }.getOrNull()
    }

    @Serializable
    private data class ApiSearchResponse(
        val items: List<ApiSearchItem> = emptyList(),
        val nextPageToken: String? = null,
    )

    @Serializable
    private data class ApiSearchItem(
        val id: ApiId? = null,
        val snippet: ApiSnippet? = null,
    )

    @Serializable
    private data class ApiId(
        val videoId: String? = null,
        val playlistId: String? = null,
    )

    @Serializable
    private data class ApiSnippet(
        val title: String = "",
        val channelTitle: String = "",
        val thumbnails: Map<String, ApiThumbnail> = emptyMap(),
    ) {
        fun bestThumbnail(): String? =
            thumbnails["maxres"]?.url
                ?: thumbnails["standard"]?.url
                ?: thumbnails["high"]?.url
                ?: thumbnails["medium"]?.url
                ?: thumbnails["default"]?.url
    }

    @Serializable
    private data class ApiThumbnail(val url: String = "")

    @Serializable
    private data class ApiVideoListResponse(
        val items: List<ApiVideoItem> = emptyList(),
    )

    @Serializable
    private data class ApiVideoItem(
        val id: String = "",
        val snippet: ApiSnippet? = null,
        @SerialName("contentDetails") val contentDetails: ApiContentDetails? = null,
    ) {
        fun toSong(): Song = Song(
            id = id,
            title = snippet?.title.orEmpty().ifBlank { id },
            artist = snippet?.channelTitle.orEmpty(),
            durationMs = runCatching {
                Duration.parse(contentDetails?.duration ?: "PT0S").toMillis()
            }.getOrDefault(0L),
            thumbnailUrl = snippet?.bestThumbnail(),
            url = NewPipeMusicSource.watchUrl(id),
        )
    }

    @Serializable
    private data class ApiContentDetails(val duration: String? = null)
}
