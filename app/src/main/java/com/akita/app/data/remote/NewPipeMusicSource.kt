package com.akita.app.data.remote

import com.akita.app.core.AkitaException
import com.akita.app.data.local.toDomain
import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.AudioStream
import com.akita.app.domain.model.ArtistSummary
import com.akita.app.domain.model.ImportedPlaylist
import com.akita.app.domain.model.PlaylistSummary
import com.akita.app.domain.model.SearchPage
import com.akita.app.domain.model.SearchTab
import com.akita.app.domain.model.Song
import com.akita.app.domain.model.VideoPlaybackStream
import com.akita.app.domain.source.MusicSource
import com.akita.app.domain.source.SearchSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.ListExtractor
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.YoutubeService
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream as NpAudioStream
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

internal fun <T> selectHighestBitrateStream(
    streams: List<T>,
    bitrate: (T) -> Int,
    isM4a: (T) -> Boolean,
    isWebm: (T) -> Boolean,
): T? {
    val bestBitrate = streams.maxOfOrNull { bitrate(it).coerceAtLeast(0) } ?: return null
    val topTier = streams.filter { bitrate(it).coerceAtLeast(0) == bestBitrate }
    return topTier.firstOrNull(isM4a)
        ?: topTier.firstOrNull(isWebm)
        ?: topTier.first()
}

/**
 * Primary catalog implementation. No API key, everything on YouTube.
 *
 * All NewPipeExtractor types are confined to this file so a breaking YouTube change or an
 * extractor upgrade only touches one place.
 */
@Singleton
class NewPipeMusicSource @Inject constructor(
    okHttpClient: OkHttpClient,
) : MusicSource {

    private val service: YoutubeService = runCatching {
        synchronized(INIT_LOCK) {
            if (!initialized) {
                val downloader: Downloader = OkHttpDownloader(okHttpClient)
                NewPipe.init(downloader, Localization.fromLocale(Locale.getDefault()))
                initialized = true
            }
        }
        NewPipe.getService(ServiceList.YouTube.serviceId) as YoutubeService
    }.getOrElse { throw AkitaException.Extraction("Could not initialise the YouTube catalog.", it) }

    override val id: String = "newpipe"
    override val displayName: String = "NewPipeExtractor"

    override suspend fun search(query: String, tab: SearchTab): SearchSession = io {
        val filter = when (tab) {
            SearchTab.SONGS -> YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
            SearchTab.VIDEOS -> YoutubeSearchQueryHandlerFactory.VIDEOS
            SearchTab.PLAYLISTS -> YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS
            SearchTab.ARTISTS -> YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS
            SearchTab.ALBUMS -> YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS
        }
        val handler = service.searchQHFactory.fromQuery(query, listOf(filter), "")
        val extractor = service.getSearchExtractor(handler)
        extractor.fetchPage()
        NewPipeSearchSession(extractor)
    }

    override suspend fun suggestions(query: String): List<String> = io {
        if (query.isBlank()) return@io emptyList()
        runCatching {
            service.suggestionExtractor.suggestionList(query).take(8)
        }.getOrDefault(emptyList())
    }

    override suspend fun getSong(videoId: String): Song = io {
        val extractor = service.getStreamExtractor(watchUrl(videoId))
        extractor.fetchPage()
        Song(
            id = videoId,
            title = extractor.name.orEmpty().ifBlank { videoId },
            artist = extractor.uploaderName.orEmpty(),
            durationMs = extractor.length.coerceAtLeast(0L) * 1000,
            thumbnailUrl = extractor.thumbnails.bestThumbnail(),
            url = watchUrl(videoId),
            isLive = extractor.streamType == StreamType.LIVE_STREAM ||
                extractor.streamType == StreamType.AUDIO_LIVE_STREAM,
        )
    }

    override suspend fun relatedSongs(videoId: String, limit: Int): List<Song> = io {
        val extractor = service.getStreamExtractor(watchUrl(videoId))
        extractor.fetchPage()
        extractor.relatedItems?.items.orEmpty()
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { it.toSongOrNull() }
            .distinctBy { it.id }
            .take(limit)
    }

    override suspend fun resolveStream(videoId: String, quality: AudioQuality): AudioStream = io {
        val extractor = try {
            service.getStreamExtractor(watchUrl(videoId)).also { it.fetchPage() }
        } catch (error: Throwable) {
            throw error.toAkitaException()
        }

        if (extractor.streamType == StreamType.LIVE_STREAM ||
            extractor.streamType == StreamType.AUDIO_LIVE_STREAM
        ) {
            throw AkitaException.Unavailable("Live streams cannot be played in audio-only mode.")
        }

        val streams = extractor.audioStreams
            .filter { !it.url.isNullOrBlank() }
            .filter {
                it.audioTrackType == null ||
                    it.audioTrackType == org.schabi.newpipe.extractor.stream.AudioTrackType.ORIGINAL
            }
        if (streams.isEmpty()) {
            throw AkitaException.Unavailable(
                "No audio stream is available for this video. It may be region-locked or age-restricted.",
            )
        }

        val chosen = pickStream(streams, quality)
        AudioStream(
            url = requireNotNull(chosen.url),
            mimeType = chosen.format?.mimeType,
            averageBitrate = chosen.averageBitrate.takeIf { it > 0 },
            contentLength = null,
        )
    }

    override suspend fun resolveDownloadStream(videoId: String): AudioStream = io {
        val extractor = try {
            service.getStreamExtractor(watchUrl(videoId)).also { it.fetchPage() }
        } catch (error: Throwable) {
            throw error.toAkitaException()
        }

        if (extractor.streamType == StreamType.LIVE_STREAM ||
            extractor.streamType == StreamType.AUDIO_LIVE_STREAM
        ) {
            throw AkitaException.Unavailable("Live streams cannot be downloaded.")
        }

        val streams = extractor.audioStreams
            .filter { !it.url.isNullOrBlank() }
            .filter {
                it.audioTrackType == null ||
                    it.audioTrackType == org.schabi.newpipe.extractor.stream.AudioTrackType.ORIGINAL
            }
        if (streams.isEmpty()) {
            throw AkitaException.Unavailable(
                "No audio stream is available for this video. It may be region-locked or age-restricted.",
            )
        }

        // Keep the highest bitrate tier, then prefer m4a over webm so the stored file uses the
        // most compatible container without giving up quality.
        val chosen = requireNotNull(
            selectHighestBitrateStream(
                streams = streams,
                bitrate = { it.averageBitrate },
                isM4a = ::isM4aStream,
                isWebm = ::isWebmStream,
            ),
        )

        AudioStream(
            url = requireNotNull(chosen.url),
            mimeType = chosen.format?.mimeType,
            averageBitrate = chosen.averageBitrate.takeIf { it > 0 },
            contentLength = null,
        )
    }

    private fun isM4aStream(stream: NpAudioStream): Boolean =
        stream.format?.mimeType?.let {
            it.contains("mp4", ignoreCase = true) || it.contains("m4a", ignoreCase = true)
        } == true

    private fun isWebmStream(stream: NpAudioStream): Boolean =
        stream.format?.mimeType?.contains("webm", ignoreCase = true) == true

    override suspend fun videoTags(videoId: String): List<String> = io {
        runCatching {
            service.getStreamExtractor(watchUrl(videoId)).also { it.fetchPage() }.tags
        }.getOrDefault(emptyList())
    }

    override suspend fun resolveVideoStream(
        videoId: String,
        quality: AudioQuality,
    ): VideoPlaybackStream = io {
        val extractor = try {
            service.getStreamExtractor(watchUrl(videoId)).also { it.fetchPage() }
        } catch (error: Throwable) {
            throw error.toAkitaException()
        }

        val combinedStreams = extractor.videoStreams
            .filter { !it.url.isNullOrBlank() && !it.isVideoOnly() }
        if (combinedStreams.isNotEmpty()) {
            val chosen = pickVideoStream(combinedStreams, quality)
            return@io VideoPlaybackStream(videoUrl = requireNotNull(chosen.url))
        }

        val videoOnlyStreams = extractor.videoOnlyStreams.filter { !it.url.isNullOrBlank() }
        val audioStreams = extractor.audioStreams.filter { !it.url.isNullOrBlank() }
        if (videoOnlyStreams.isEmpty() || audioStreams.isEmpty()) {
            throw AkitaException.Unavailable("No playable video and audio streams are available for this video.")
        }

        val chosenVideo = pickVideoStream(videoOnlyStreams, quality)
        val chosenAudio = pickStream(audioStreams, quality)
        VideoPlaybackStream(
            videoUrl = requireNotNull(chosenVideo.url),
            audioUrl = requireNotNull(chosenAudio.url),
        )
    }

    override suspend fun importPlaylist(url: String): ImportedPlaylist = io {
        val extractor = try {
            service.getPlaylistExtractor(url).also { it.fetchPage() }
        } catch (error: Throwable) {
            throw error.toAkitaException()
        }
        val name = extractor.name.orEmpty().ifBlank { "Imported playlist" }
        val description = runCatching { extractor.description?.content }.getOrNull()
        val thumbnail = runCatching { extractor.thumbnails.bestThumbnail() }.getOrNull()

        val songs = LinkedHashMap<String, Song>()
        var page: ListExtractor.InfoItemsPage<StreamInfoItem>? = extractor.initialPage
        var nextPage: Page? = page?.nextPage
        while (page != null && songs.size < MAX_IMPORT_SIZE) {
            page.items.forEach { item -> item.toSongOrNull()?.let { songs[it.id] = it } }
            if (nextPage == null) break
            page = runCatching { extractor.getPage(nextPage) }.getOrNull()
            nextPage = page?.nextPage
        }
        if (songs.isEmpty()) {
            throw AkitaException.NotFound("Playlist")
        }
        ImportedPlaylist(name, description, thumbnail, songs.values.toList())
    }

    override suspend fun trending(limit: Int): List<Song> = io {
        val kioskList = service.kioskList
        val extractor = runCatching { kioskList.getExtractorById("trending_music", null) }
            .recoverCatching { kioskList.getExtractorById("Trending", null) }
            .getOrElse { throw AkitaException.Extraction("Could not load trending music.", it) }
        extractor.fetchPage()
        extractor.initialPage.items
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { it.toSongOrNull() }
            .distinctBy { it.id }
            .take(limit)
    }

    private fun pickStream(streams: List<NpAudioStream>, quality: AudioQuality): NpAudioStream {
        val target = when (quality) {
            AudioQuality.LOW -> 48_000
            AudioQuality.NORMAL -> 128_000
            AudioQuality.HIGH -> 256_000
        }
        fun isM4a(stream: NpAudioStream): Boolean =
            stream.format?.mimeType?.contains("mp4", ignoreCase = true) == true

        val withBitrate = streams.map { it to it.averageBitrate.coerceAtLeast(0) }
        val candidates = if (quality == AudioQuality.HIGH) {
            withBitrate.filter { (_, bitrate) -> bitrate > 0 }
        } else {
            withBitrate.filter { (stream, _) -> isM4a(stream) }.ifEmpty { withBitrate }
        }
        return candidates
            .minWithOrNull(
                compareBy(
                    { (_, bitrate) -> if (quality == AudioQuality.HIGH) -bitrate else kotlin.math.abs(bitrate - target) },
                    { (stream, _) -> if (isM4a(stream)) 0 else 1 },
                ),
            )
            ?.first
            ?: streams.first()
    }

    private fun pickVideoStream(
        streams: List<org.schabi.newpipe.extractor.stream.VideoStream>,
        quality: AudioQuality,
    ): org.schabi.newpipe.extractor.stream.VideoStream {
        val preferredHeight = if (quality == AudioQuality.LOW) 480 else 720
        val fallbackHeight = if (preferredHeight == 720) 480 else 720
        return streams.firstOrNull { it.height == preferredHeight }
            ?: streams.firstOrNull { it.height == fallbackHeight }
            ?: streams.filter { it.height in 1..preferredHeight }.maxByOrNull { it.height }
            ?: streams.minByOrNull { kotlin.math.abs(it.height - preferredHeight) }
            ?: streams.first()
    }

    private inner class NewPipeSearchSession(
        private val extractor: org.schabi.newpipe.extractor.search.SearchExtractor,
    ) : SearchSession {
        private var nextPage: Page? = null
        private var started = false
        private var exhausted = false

        override val hasMore: Boolean
            get() = !exhausted && (nextPage != null || !started)

        override suspend fun loadMore(): SearchPage = io {
            if (exhausted) return@io SearchPage(hasMore = false)
            val page: ListExtractor.InfoItemsPage<org.schabi.newpipe.extractor.InfoItem> = try {
                if (!started) {
                    started = true
                    extractor.initialPage
                } else {
                    val token = nextPage ?: return@io SearchPage(hasMore = false)
                    extractor.getPage(token)
                }
            } catch (error: Throwable) {
                throw error.toAkitaException()
            }
            nextPage = page.nextPage.takeIf { page.hasNextPage() }
            if (nextPage == null) exhausted = true

            val songs = page.items.filterIsInstance<StreamInfoItem>().mapNotNull { it.toSongOrNull() }
            val playlists = page.items.filterIsInstance<PlaylistInfoItem>().map { it.toSummary() }
            val artists = page.items.filterIsInstance<ChannelInfoItem>().mapNotNull { item ->
                val url = item.url?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = item.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                ArtistSummary(
                    name = name,
                    url = url,
                    thumbnailUrl = item.thumbnails.bestThumbnail(),
                    subscriberCount = item.subscriberCount.takeIf { it >= 0L },
                    verified = item.isVerified,
                )
            }
            SearchPage(
                songs = songs,
                playlists = playlists,
                artists = artists,
                hasMore = nextPage != null,
            )
        }
    }

    private fun StreamInfoItem.toSongOrNull(): Song? {
        val videoId = parseVideoId(url) ?: return null
        if (streamType == StreamType.NONE) return null
        return Song(
            id = videoId,
            title = name.orEmpty().ifBlank { "Untitled" },
            artist = uploaderName.orEmpty(),
            durationMs = duration.coerceAtLeast(0L) * 1000,
            thumbnailUrl = thumbnails.bestThumbnail(),
            url = watchUrl(videoId),
            isLive = streamType == StreamType.LIVE_STREAM || streamType == StreamType.AUDIO_LIVE_STREAM,
        )
    }

    private fun PlaylistInfoItem.toSummary(): PlaylistSummary = PlaylistSummary(
        url = url.orEmpty(),
        name = name.orEmpty().ifBlank { "Playlist" },
        uploader = uploaderName,
        thumbnailUrl = thumbnails.bestThumbnail(),
        itemCount = streamCount.takeIf { it > 0 },
    )

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    companion object {
        private val INIT_LOCK = Any()
        private const val MAX_IMPORT_SIZE = 500
        private var initialized = false

        private val watchIdPattern = Regex(
            """(?:v=|/shorts/|youtu\.be/|/embed/|/live/)([A-Za-z0-9_-]{11})""",
        )

        fun watchUrl(videoId: String) = "https://www.youtube.com/watch?v=$videoId"

        fun parseVideoId(url: String?): String? {
            if (url.isNullOrBlank()) return null
            watchIdPattern.find(url)?.let { return it.groupValues[1] }
            if (url.length == 11 && url.all { it.isLetterOrDigit() || it == '-' || it == '_' }) return url
            return null
        }

        private fun List<Image>?.bestThumbnail(): String? {
            val images = this?.filter { !it.url.isNullOrBlank() }.orEmpty()
            if (images.isEmpty()) return null
            val preferred = images.filter { it.height in 200..900 }
            return (preferred.ifEmpty { images }).maxByOrNull { it.width.toLong() * it.height }?.url
        }

        private fun watchUrl(videoId: String, service: StreamingService): String =
            "https://www.youtube.com/watch?v=$videoId"
    }
}

internal fun Throwable.toAkitaException(): AkitaException = when (this) {
    is AkitaException -> this
    is AgeRestrictedContentException ->
        AkitaException.Unavailable("This video is age-restricted and cannot be played here.")
    is GeographicRestrictionException ->
        AkitaException.Unavailable("This video is not available in your region.")
    is PrivateContentException ->
        AkitaException.Unavailable("This video is private or has been removed.")
    is ContentNotAvailableException ->
        AkitaException.Unavailable(message ?: "This video is not available.")
    is ReCaptchaException ->
        AkitaException.Extraction("YouTube asked for a captcha. Open youtube.com in a browser, then retry.")
    is java.net.UnknownHostException ->
        AkitaException.NoNetwork(this)
    is ExtractionException ->
        AkitaException.Extraction(message ?: "YouTube returned something Akitafy could not read.", this)
    is java.io.IOException ->
        AkitaException.NoNetwork(this)
    else ->
        AkitaException.Extraction(message ?: "Could not reach YouTube.", this)
}
