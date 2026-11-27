package com.akita.app.data.repository

import androidx.room.withTransaction
import com.akita.app.data.local.AkitaDatabase
import com.akita.app.data.local.DiscoveryDao
import com.akita.app.data.local.entity.GenreRecommendationEntity
import com.akita.app.data.local.entity.SongPlayCount
import com.akita.app.data.local.toDomain
import com.akita.app.domain.model.GenreSection
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.GenreRepository
import com.akita.app.domain.repository.LibraryRepository
import com.akita.app.domain.repository.MusicRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GenreRepositoryImpl @Inject constructor(
    private val database: AkitaDatabase,
    private val discoveryDao: DiscoveryDao,
    private val libraryRepository: LibraryRepository,
    private val musicRepository: MusicRepository,
) : GenreRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeSections(): Flow<List<GenreSection>> =
        discoveryDao.observeGenreRecommendations().map { rows ->
            rows.mapNotNull { row ->
                runCatching {
                    val songs = json.decodeFromString(
                        ListSerializer(Song.serializer()),
                        row.songsJson,
                    )
                    GenreSection(row.genre, songs, row.playCount)
                }.getOrNull()
            }
        }

    override suspend fun refresh() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val since = now - TimeUnit.DAYS.toMillis(30)
        val counts = discoveryDao.topPlayedSongs(since, limit = 40)

        val seedSongs = if (counts.isNotEmpty()) {
            val songs = songIdsToSongs(counts.map { it.songId })
            counts.mapNotNull { count ->
                songs[count.songId]?.let { song -> song to count.playCount }
            }
        } else {
            libraryRepository.observeRecentlyPlayed(limit = 30).first().map { song -> song to 1 }
        }

        if (seedSongs.isEmpty()) {
            database.withTransaction { discoveryDao.clearGenreRecommendations() }
            return@withContext
        }

        val weights = LinkedHashMap<String, Int>()
        seedSongs.take(25).forEach { (song, weight) ->
            val genre = runCatching { musicRepository.genreFor(song) }.getOrNull() ?: return@forEach
            weights[genre] = (weights[genre] ?: 0) + weight
        }

        val topGenres = weights.entries.sortedByDescending { it.value }.take(5)
        val sections = topGenres.mapNotNull { (genre, weight) ->
            val songs = runCatching { musicRepository.songsForGenre(genre, limit = 15) }
                .getOrDefault(emptyList())
            if (songs.isEmpty()) null else GenreSection(genre, songs, weight)
        }

        val entities = sections.mapIndexed { index, section ->
            GenreRecommendationEntity(
                genre = section.genre,
                position = index,
                songsJson = json.encodeToString(ListSerializer(Song.serializer()), section.songs),
                playCount = section.playCount,
                updatedAt = now,
            )
        }

        database.withTransaction {
            discoveryDao.clearGenreRecommendations()
            discoveryDao.insertGenreRecommendations(entities)
        }
    }

    override suspend fun refreshIfStale() {
        val latest = discoveryDao.latestGenreUpdate() ?: 0L
        if (System.currentTimeMillis() - latest >= TimeUnit.HOURS.toMillis(24)) {
            refresh()
        }
    }

    private suspend fun songIdsToSongs(ids: List<String>): Map<String, Song> {
        if (ids.isEmpty()) return emptyMap()
        val dao = database.songDao()
        return dao.getByIds(ids).map { it.toDomain() }.associateBy { it.id }
    }
}
