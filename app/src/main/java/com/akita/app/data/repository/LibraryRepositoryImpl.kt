package com.akita.app.data.repository

import androidx.room.withTransaction
import com.akita.app.data.local.AkitaDatabase
import com.akita.app.data.local.entity.LikedSongEntity
import com.akita.app.data.local.entity.PlaylistEntity
import com.akita.app.data.local.entity.PlaylistItemEntity
import com.akita.app.data.local.entity.PlayHistoryEntity
import com.akita.app.data.local.entity.RecentPlayEntity
import com.akita.app.data.local.DiscoveryDao
import com.akita.app.data.local.entity.PlayEventEntity
import com.akita.app.data.local.entity.SearchHistoryEntity
import com.akita.app.data.local.toDomain
import com.akita.app.data.local.toEntity
import com.akita.app.domain.model.Playlist
import com.akita.app.domain.model.PlaylistWithSongs
import com.akita.app.domain.model.SearchHistoryItem
import com.akita.app.domain.model.SearchHistoryType
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepositoryImpl @Inject constructor(
    private val database: AkitaDatabase,
) : LibraryRepository {

    private val songDao = database.songDao()
    private val likedDao = database.likedDao()
    private val playlistDao = database.playlistDao()
    private val historyDao = database.historyDao()
    private val discoveryDao = database.discoveryDao()

    override fun observeLikedSongs(): Flow<List<Song>> =
        likedDao.observeLikedSongs().map { rows -> rows.map { it.toDomain() } }

    override fun observeLikedCount(): Flow<Int> = likedDao.observeLikedCount()

    override fun observeIsLiked(songId: String): Flow<Boolean> = likedDao.observeIsLiked(songId)

    override suspend fun setLiked(song: Song, liked: Boolean) {
        songDao.upsert(song.toEntity())
        if (liked) likedDao.like(LikedSongEntity(song.id)) else likedDao.unlike(song.id)
    }

    override fun observePlaylists(): Flow<List<Playlist>> =
        playlistDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observePlaylist(playlistId: Long): Flow<PlaylistWithSongs?> =
        combine(playlistDao.observe(playlistId), playlistDao.observeSongs(playlistId)) { entity, songs ->
            entity?.let {
                PlaylistWithSongs(
                    playlist = it.toDomain(songCount = songs.size),
                    songs = songs.map { row -> row.toDomain() },
                )
            }
        }

    override suspend fun getPlaylistSongs(playlistId: Long): List<Song> =
        playlistDao.getSongs(playlistId).map { it.toDomain() }

    override suspend fun createPlaylist(name: String, coverUri: String?): Long =
        playlistDao.insert(PlaylistEntity(name = name.trim(), coverUri = coverUri))

    override suspend fun renamePlaylist(playlistId: Long, name: String) {
        if (name.isBlank()) return
        playlistDao.rename(playlistId, name.trim(), System.currentTimeMillis())
    }

    override suspend fun setPlaylistCover(playlistId: Long, coverUri: String?) =
        playlistDao.updateCover(playlistId, coverUri, System.currentTimeMillis())

    override suspend fun deletePlaylist(playlistId: Long) =
        database.withTransaction {
            playlistDao.clearItems(playlistId)
            playlistDao.delete(playlistId)
        }

    override suspend fun addSongToPlaylist(playlistId: Long, song: Song): Boolean {
        songDao.upsert(song.toEntity())
        return playlistDao.appendItem(PlaylistItemEntity(playlistId = playlistId, songId = song.id, position = 0))
    }

    override suspend fun addSongsToPlaylist(playlistId: Long, songs: List<Song>): Int {
        var added = 0
        database.withTransaction {
            songs.forEach { song ->
                songDao.upsert(song.toEntity())
                if (playlistDao.appendItem(PlaylistItemEntity(playlistId, song.id, 0))) added++
            }
        }
        return added
    }

    override suspend fun removeSongFromPlaylist(playlistId: Long, songId: String) {
        database.withTransaction {
            playlistDao.removeItem(playlistId, songId)
            renumber(playlistId)
            playlistDao.touch(playlistId, System.currentTimeMillis())
        }
    }

    override suspend fun reorderPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        database.withTransaction {
            val items = playlistDao.getItems(playlistId).toMutableList()
            if (fromIndex !in items.indices || toIndex !in items.indices) return@withTransaction
            val moved = items.removeAt(fromIndex)
            items.add(toIndex, moved)
            items.forEachIndexed { index, item ->
                playlistDao.updateItemPosition(playlistId, item.songId, index)
            }
            playlistDao.touch(playlistId, System.currentTimeMillis())
        }
    }

    private suspend fun renumber(playlistId: Long) {
        playlistDao.getItems(playlistId).forEachIndexed { index, item ->
            playlistDao.updateItemPosition(playlistId, item.songId, index)
        }
    }

    override suspend fun searchLocalSongs(query: String, limit: Int): List<Song> {
        if (query.isBlank()) return emptyList()
        return songDao.search(likePattern(query), limit).map { it.toDomain() }
    }

    override fun observeRecentlyPlayed(limit: Int): Flow<List<Song>> =
        historyDao.observeRecentlyPlayed(limit).map { rows -> rows.mapNotNull { it.toDomain() } }

    override suspend fun recordPlayed(song: Song) {
        songDao.upsert(song.toEntity())
        val now = System.currentTimeMillis()
        val updated = historyDao.bumpRecentlyPlayed(song.id, now)
        if (updated == 0) {
            historyDao.insertRecentlyPlayed(RecentPlayEntity(song.id, now, 1))
        }
        // Keep a time-windowed play log so genre analysis can answer "last 30 days".
        discoveryDao.insertPlayEvent(PlayEventEntity(songId = song.id, playedAt = now))
        discoveryDao.prunePlayEvents(now - 30L * 24 * 60 * 60 * 1000)

        // Separate play history used only by autoplay to avoid recent repeats.
        historyDao.insertPlayHistory(PlayHistoryEntity(songId = song.id, playedAt = now))
        historyDao.prunePlayHistory(now - 7L * 24 * 60 * 60 * 1000)
    }

    override suspend fun recentlyPlayedIds(days: Int): List<String> {
        val since = System.currentTimeMillis() - days.toLong() * 24 * 60 * 60 * 1000
        return historyDao.recentPlayHistoryIds(since)
    }

    override suspend fun clearRecentlyPlayed() = historyDao.clearRecentlyPlayed()

    override suspend fun removeRecentlyPlayed(songId: String) =
        historyDao.deleteRecentlyPlayed(songId)

    override fun observeSearchHistory(limit: Int): Flow<List<SearchHistoryItem>> =
        historyDao.observeSearchHistory(limit).map { rows ->
            rows.map { row ->
                SearchHistoryItem(
                    id = row.query,
                    type = SearchHistoryType.entries.firstOrNull { it.name == row.type }
                        ?: SearchHistoryType.QUERY,
                    title = row.title.ifBlank { row.query },
                    subtitle = row.subtitle,
                    thumbnailUrl = row.thumbnailUrl,
                    targetUrl = row.targetUrl,
                    videoId = row.videoId,
                    durationMs = row.durationMs,
                    timestamp = row.timestamp,
                )
            }
        }

    override suspend fun recordSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        historyDao.recordSearch(
            SearchHistoryEntity(
                query = trimmed,
                timestamp = System.currentTimeMillis(),
                type = SearchHistoryType.QUERY.name,
                title = trimmed,
            ),
        )
    }

    override suspend fun recordSearchItem(item: SearchHistoryItem, replaceQuery: String?) {
        val query = replaceQuery?.trim()?.takeIf(String::isNotBlank)
        if (query != null) historyDao.deleteSearch(query)
        historyDao.recordSearch(
            SearchHistoryEntity(
                query = item.id,
                timestamp = System.currentTimeMillis(),
                type = item.type.name,
                title = item.title,
                subtitle = item.subtitle,
                thumbnailUrl = item.thumbnailUrl,
                targetUrl = item.targetUrl,
                videoId = item.videoId,
                durationMs = item.durationMs,
            ),
        )
    }

    override suspend fun deleteSearch(query: String) = historyDao.deleteSearch(query)

    override suspend fun clearSearchHistory() = historyDao.clearSearchHistory()
}

internal fun likePattern(query: String): String =
    "%" + query.trim()
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_") + "%"
