package com.akita.app.data.repository

import com.akita.app.core.AkitaException
import com.akita.app.data.local.MusicVideoCacheDao
import com.akita.app.data.local.entity.MUSIC_VIDEO_CACHE_VERSION
import com.akita.app.data.local.entity.MusicVideoCacheEntity
import com.akita.app.data.remote.NewPipeMusicSource
import com.akita.app.data.remote.LastFmClient
import com.akita.app.data.remote.YouTubeApiMusicSource
import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.AudioStream
import com.akita.app.domain.model.ImportedPlaylist
import com.akita.app.domain.model.SearchPage
import com.akita.app.domain.model.SearchTab
import com.akita.app.domain.model.Song
import com.akita.app.domain.model.VideoPlaybackStream
import com.akita.app.domain.util.GenreNormalizer
import com.akita.app.domain.util.TitleCleaner
import com.akita.app.domain.repository.MusicRepository
import com.akita.app.domain.repository.SettingsRepository
import com.akita.app.domain.source.SearchSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MusicRepositoryImpl @Inject constructor(
    private val newPipeSource: NewPipeMusicSource,
    private val youTubeApiSource: YouTubeApiMusicSource,
    private val settingsRepository: SettingsRepository,
    private val lastFmClient: LastFmClient,
    private val musicVideoCacheDao: MusicVideoCacheDao,
) : MusicRepository {

    override suspend fun search(query: String, tab: SearchTab): SearchSession {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return EmptySearchSession
        val primary = try {
            newPipeSource.search(trimmed, tab)
        } catch (error: Throwable) {
            return fallbackSearch(trimmed, tab, error)
        }

        // Load the first page eagerly so a failing primary source can fall back before the UI
        // commits to rendering results.
        val firstPage = try {
            primary.loadMore()
        } catch (error: Throwable) {
            return fallbackSearch(trimmed, tab, error)
        }
        return BufferedSearchSession(firstPage, primary)
    }

    private suspend fun fallbackSearch(
        query: String,
        tab: SearchTab,
        primaryError: Throwable,
    ): SearchSession {
        val settings = settingsRepository.settings.first()
        if (
            !settings.useApiSearch ||
            !settings.hasApiKey ||
            tab == SearchTab.PLAYLISTS ||
            tab == SearchTab.ARTISTS ||
            tab == SearchTab.ALBUMS
        ) {
            throw primaryError
        }
        return try {
            val fallback = youTubeApiSource.search(query, tab)
            BufferedSearchSession(fallback.loadMore(), fallback)
        } catch (_: Throwable) {
            // Surface the original, more useful NewPipe error rather than a quota error.
            throw primaryError
        }
    }

    override suspend fun suggestions(query: String): List<String> =
        newPipeSource.suggestions(query)

    override suspend fun getSong(videoId: String): Song = newPipeSource.getSong(videoId)

    override suspend fun relatedSongs(videoId: String, limit: Int): List<Song> {
        return newPipeSource.relatedSongs(videoId, limit)
    }

    override suspend fun searchMusicSongs(query: String, limit: Int): List<Song> {
        val trimmed = query.trim()
        if (trimmed.isBlank() || limit <= 0) return emptyList()

        val session = newPipeSource.search(trimmed, SearchTab.SONGS)
        val songs = LinkedHashMap<String, Song>()
        var hasMore = true
        var pagesLoaded = 0
        while (hasMore && songs.size < limit && pagesLoaded < MAX_MUSIC_SEARCH_PAGES) {
            val page = session.loadMore()
            page.songs.forEach { songs.putIfAbsent(it.id, it) }
            hasMore = page.hasMore
            pagesLoaded++
        }
        return songs.values.take(limit)
    }

    override suspend fun genreFor(song: Song): String? {
        val settings = settingsRepository.settings.first()
        if (settings.lastFmApiKey.isNotBlank()) {
            val tags = runCatching {
                lastFmClient.trackTags(song.displayArtist, song.title, settings.lastFmApiKey)
            }.getOrDefault(emptyList())
            val chosen = GenreNormalizer.normalize(
                if (tags.isNotEmpty()) tags else runCatching {
                    lastFmClient.artistTags(song.displayArtist, settings.lastFmApiKey)
                }.getOrDefault(emptyList()),
            )
            if (chosen != null) return chosen
        }
        val videoTags = runCatching { newPipeSource.videoTags(song.id) }.getOrDefault(emptyList())
        return GenreNormalizer.normalize(videoTags)
    }

    override suspend fun songsForGenre(genre: String, limit: Int): List<Song> {
        if (genre.isBlank()) return emptyList()
        return runCatching {
            newPipeSource.search("$genre music", SearchTab.SONGS).loadMore().songs
                .filter { !it.isLive }
                .distinctBy { it.id }
                .take(limit)
        }.getOrDefault(emptyList())
    }

    override suspend fun recommendationsFor(seed: Song, limit: Int): List<Song> {
        val recommendations = LinkedHashMap<String, Song>()
        runCatching { newPipeSource.relatedSongs(seed.id, limit) }
            .getOrDefault(emptyList())
            .filter { it.id != seed.id }
            .forEach { recommendations[it.id] = it }
        if (recommendations.size >= limit) return recommendations.values.take(limit)

        val key = settingsRepository.settings.first().lastFmApiKey
        if (key.isBlank()) return recommendations.values.take(limit)
        val remaining = (limit - recommendations.size).coerceAtLeast(1)
        val fallback = runCatching {
            lastFmClient.recommendations(
                artist = seed.displayArtist,
                track = seed.title,
                apiKey = key,
                limit = remaining * 2,
            )
        }.getOrDefault(emptyList())
        fallback.forEach { suggestion ->
            if (recommendations.size >= limit || suggestion.searchQuery.isBlank()) return@forEach
            val match = runCatching {
                newPipeSource.search(suggestion.searchQuery, SearchTab.SONGS)
                    .loadMore()
                    .songs
                    .firstOrNull()
            }.getOrNull()
            if (match != null && match.id != seed.id) recommendations[match.id] = match
        }
        return recommendations.values.take(limit)
    }

    override suspend fun lastFmSimilarSongs(seed: Song, limit: Int): List<Song> {
        val key = settingsRepository.settings.first().lastFmApiKey
        if (key.isBlank()) return emptyList()
        val suggestions = lastFmClient.similarTrackRecommendations(
            artist = TitleCleaner.cleanArtist(seed.displayArtist),
            track = seed.title,
            apiKey = key,
            limit = limit.coerceAtMost(8),
        )
        val resolved = LinkedHashMap<String, Song>()
        suggestions.forEach { suggestion ->
            if (resolved.size >= limit || suggestion.searchQuery.isBlank()) return@forEach
            val match = runCatching {
                newPipeSource.search(suggestion.searchQuery, SearchTab.SONGS)
                    .loadMore()
                    .songs
                    .firstOrNull { it.id != seed.id }
            }.getOrNull() ?: return@forEach
            resolved[match.id] = match
        }
        return resolved.values.take(limit)
    }

    override suspend fun songsFromSimilarArtists(seed: Song, limit: Int): List<Song> {
        if (limit <= 0) return emptyList()
        val key = settingsRepository.settings.first().lastFmApiKey
        if (key.isBlank()) return emptyList()
        val artistName = TitleCleaner.cleanArtist(seed.displayArtist)
        val artists = lastFmClient.similarArtistNames(artistName, key, limit.coerceAtMost(5))
        val songs = LinkedHashMap<String, Song>()
        artists.forEach { artist ->
            if (songs.size >= limit) return@forEach
            val candidates = try {
                newPipeSource.search("$artist official audio", SearchTab.SONGS)
                    .loadMore()
                    .songs
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                emptyList()
            }
            val artistKey = normalizeMusicArtist(artist)
            val match = candidates.firstOrNull { candidate ->
                candidate.id != seed.id &&
                    !candidate.isLive &&
                    normalizeMusicArtist(candidate.artist).let { candidateArtist ->
                        candidateArtist == artistKey ||
                            candidateArtist == "${artistKey}topic"
                    }
            }
            if (match != null) songs.putIfAbsent(match.id, match)
        }
        return songs.values.take(limit)
    }

    override suspend fun resolveStream(videoId: String, quality: AudioQuality): AudioStream {
        if (videoId.isBlank()) throw AkitaException.NotFound("Song")
        return newPipeSource.resolveStream(videoId, quality)
    }

    override suspend fun resolveDownloadStream(videoId: String): AudioStream {
        if (videoId.isBlank()) throw AkitaException.NotFound("Song")
        return newPipeSource.resolveDownloadStream(videoId)
    }

    override suspend fun resolveVideoStream(
        videoId: String,
        quality: AudioQuality,
    ): VideoPlaybackStream {
        if (videoId.isBlank()) throw AkitaException.NotFound("Song")
        return newPipeSource.resolveVideoStream(videoId, quality)
    }

    override suspend fun resolveMusicVideo(
        song: Song,
        quality: AudioQuality,
    ): VideoPlaybackStream? {
        if (song.id.isBlank()) throw AkitaException.NotFound("Song")

        val cachedVideoId = musicVideoCacheDao.get(song.id)
            ?.takeIf { it.version == MUSIC_VIDEO_CACHE_VERSION }
            ?.videoId
            ?.takeIf { it.isNotBlank() }
        if (cachedVideoId != null) {
            try {
                return newPipeSource.resolveVideoStream(cachedVideoId, quality)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // A dead or region-locked cached video must not stick forever.
                musicVideoCacheDao.delete(song.id)
            }
        }

        val selected = searchMusicVideoCandidate(song, excludeVideoId = cachedVideoId) ?: return null
        val stream = newPipeSource.resolveVideoStream(selected.id, quality)
        musicVideoCacheDao.upsert(
            MusicVideoCacheEntity(song.id, selected.id, MUSIC_VIDEO_CACHE_VERSION),
        )
        return stream
    }

    private suspend fun searchMusicVideoCandidate(
        song: Song,
        excludeVideoId: String? = null,
    ): Song? {
        val query = listOf(TitleCleaner.cleanArtist(song.artist), TitleCleaner.cleanTitle(song.title), "official music video")
            .filter(String::isNotBlank)
            .joinToString(" ")
        val session = search(query, SearchTab.VIDEOS)
        val candidates = mutableListOf<Song>()
        var pagesLoaded = 0
        var hasMore = true
        while (hasMore && pagesLoaded < MAX_MUSIC_VIDEO_SEARCH_PAGES) {
            val page = session.loadMore()
            candidates += page.songs
            hasMore = page.hasMore
            pagesLoaded++
        }
        return selectMusicVideoCandidate(
            song,
            candidates.filter { it.id != excludeVideoId }.distinctBy(Song::id),
        )
    }

    override suspend fun trending(limit: Int): List<Song> {
        val settings = settingsRepository.settings.first()
        if (settings.useApiSearch && settings.hasApiKey) {
            runCatching { youTubeApiSource.trending(limit) }
                .onSuccess { if (it.isNotEmpty()) return it }
        }
        return newPipeSource.trending(limit)
    }

    override suspend fun importPlaylist(url: String): ImportedPlaylist =
        newPipeSource.importPlaylist(url)

    private object EmptySearchSession : SearchSession {
        override val hasMore: Boolean = false
        override suspend fun loadMore(): SearchPage = SearchPage()
    }

    private companion object {
        const val MAX_MUSIC_VIDEO_SEARCH_PAGES = 2
        const val MAX_MUSIC_SEARCH_PAGES = 3
    }

    private fun normalizeMusicArtist(value: String): String =
        value.lowercase(java.util.Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")
}
