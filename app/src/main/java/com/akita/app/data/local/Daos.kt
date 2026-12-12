package com.akita.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.akita.app.data.local.entity.LikedSongEntity
import com.akita.app.data.local.entity.MusicVideoCacheEntity
import com.akita.app.data.local.entity.PlaylistEntity
import com.akita.app.data.local.entity.PlaylistItemEntity
import com.akita.app.data.local.entity.RecentPlayEntity
import com.akita.app.data.local.entity.RecentWithSong
import com.akita.app.data.local.entity.SearchHistoryEntity
import com.akita.app.data.local.entity.SongEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {
    @Upsert
    suspend fun upsert(song: SongEntity)

    @Upsert
    suspend fun upsertAll(songs: List<SongEntity>)

    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun getById(id: String): SongEntity?

    @Query("SELECT * FROM songs WHERE id = :id")
    fun observeById(id: String): Flow<SongEntity?>

    @Query("SELECT * FROM songs WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<SongEntity>

    @Query(
        "SELECT * FROM songs " +
            "WHERE title LIKE :pattern ESCAPE '\\' " +
            "OR artist LIKE :pattern ESCAPE '\\' " +
            "ORDER BY cachedAt DESC LIMIT :limit"
    )
    suspend fun search(pattern: String, limit: Int): List<SongEntity>

    @Query("DELETE FROM songs WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface MusicVideoCacheDao {
    @Query("SELECT * FROM music_video_cache WHERE songId = :songId")
    suspend fun get(songId: String): MusicVideoCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MusicVideoCacheEntity)

    @Query("DELETE FROM music_video_cache WHERE songId = :songId")
    suspend fun delete(songId: String)
}

@Dao
interface LikedDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun like(entity: LikedSongEntity)

    @Query("DELETE FROM liked_songs WHERE songId = :songId")
    suspend fun unlike(songId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM liked_songs WHERE songId = :songId)")
    fun observeIsLiked(songId: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM liked_songs WHERE songId = :songId)")
    suspend fun isLiked(songId: String): Boolean

    @Query(
        "SELECT s.* FROM songs s INNER JOIN liked_songs l ON s.id = l.songId " +
            "ORDER BY l.likedAt DESC"
    )
    fun observeLikedSongs(): Flow<List<SongEntity>>

    @Query("SELECT COUNT(*) FROM liked_songs")
    fun observeLikedCount(): Flow<Int>

    @Query("SELECT songId FROM liked_songs ORDER BY likedAt DESC")
    suspend fun likedIds(): List<String>
}

data class PlaylistRow(
    val id: Long,
    val name: String,
    val coverUri: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val songCount: Int,
)

data class PlaylistSongRow(
    val playlistId: Long,
    val position: Int,
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val thumbnailUrl: String?,
    val url: String,
    val isLive: Boolean,
)

@Dao
interface PlaylistDao {
    @Insert
    suspend fun insert(playlist: PlaylistEntity): Long

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun get(id: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE id = :id")
    fun observe(id: Long): Flow<PlaylistEntity?>

    @Query(
        "SELECT p.id AS id, p.name AS name, p.coverUri AS coverUri, p.createdAt AS createdAt, " +
            "p.updatedAt AS updatedAt, " +
            "(SELECT COUNT(*) FROM playlist_items i WHERE i.playlistId = p.id) AS songCount " +
            "FROM playlists p ORDER BY p.updatedAt DESC"
    )
    fun observeAll(): Flow<List<PlaylistRow>>

    @Query("UPDATE playlists SET name = :name, updatedAt = :updatedAt WHERE id = :id")
    suspend fun rename(id: Long, name: String, updatedAt: Long)

    @Query("UPDATE playlists SET coverUri = :coverUri, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateCover(id: Long, coverUri: String?, updatedAt: Long)

    @Query("UPDATE playlists SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touch(id: Long, updatedAt: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        "SELECT i.playlistId AS playlistId, i.position AS position, s.id AS id, s.title AS title, " +
            "s.artist AS artist, s.durationMs AS durationMs, s.thumbnailUrl AS thumbnailUrl, " +
            "s.url AS url, s.isLive AS isLive " +
            "FROM playlist_items i INNER JOIN songs s ON s.id = i.songId " +
            "WHERE i.playlistId = :playlistId ORDER BY i.position ASC"
    )
    fun observeSongs(playlistId: Long): Flow<List<PlaylistSongRow>>

    @Query(
        "SELECT i.playlistId AS playlistId, i.position AS position, s.id AS id, s.title AS title, " +
            "s.artist AS artist, s.durationMs AS durationMs, s.thumbnailUrl AS thumbnailUrl, " +
            "s.url AS url, s.isLive AS isLive " +
            "FROM playlist_items i INNER JOIN songs s ON s.id = i.songId " +
            "WHERE i.playlistId = :playlistId ORDER BY i.position ASC"
    )
    suspend fun getSongs(playlistId: Long): List<PlaylistSongRow>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getItems(playlistId: Long): List<PlaylistItemEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun maxPosition(playlistId: Long): Int

    @Query("SELECT COUNT(*) FROM playlist_items WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun contains(playlistId: Long, songId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertItem(item: PlaylistItemEntity): Long

    @Query("UPDATE playlist_items SET position = :position WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun updateItemPosition(playlistId: Long, songId: String, position: Int)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun removeItem(playlistId: Long, songId: String)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun clearItems(playlistId: Long)

    @Transaction
    suspend fun appendItem(item: PlaylistItemEntity): Boolean {
        if (contains(item.playlistId, item.songId) > 0) return false
        val position = maxPosition(item.playlistId) + 1
        insertItem(item.copy(position = position))
        touch(item.playlistId, System.currentTimeMillis())
        return true
    }
}

@Dao
interface HistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordSearch(entity: SearchHistoryEntity)

    @Query("SELECT * FROM search_history ORDER BY timestamp DESC LIMIT :limit")
    fun observeSearchHistory(limit: Int): Flow<List<SearchHistoryEntity>>

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearch(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    @Query("UPDATE recently_played SET playedAt = :playedAt, playCount = playCount + 1 WHERE songId = :songId")
    suspend fun bumpRecentlyPlayed(songId: String, playedAt: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRecentlyPlayed(entity: RecentPlayEntity)

    @Query("SELECT * FROM recently_played ORDER BY playedAt DESC LIMIT :limit")
    fun observeRecentlyPlayed(limit: Int): Flow<List<RecentWithSong>>

    @Query("DELETE FROM recently_played")
    suspend fun clearRecentlyPlayed()

    @Query("DELETE FROM recently_played WHERE songId = :songId")
    suspend fun deleteRecentlyPlayed(songId: String)

    @Insert
    suspend fun insertPlayHistory(entity: com.akita.app.data.local.entity.PlayHistoryEntity)

    @Query("DELETE FROM play_history WHERE playedAt < :cutoff")
    suspend fun prunePlayHistory(cutoff: Long)

    @Query("SELECT DISTINCT songId FROM play_history WHERE playedAt >= :since")
    suspend fun recentPlayHistoryIds(since: Long): List<String>

    @Query("SELECT songId FROM recently_played ORDER BY playedAt DESC LIMIT :limit")
    suspend fun recentSongIds(limit: Int): List<String>
}

@Dao
interface DiscoveryDao {
    @Insert
    suspend fun insertPlayEvent(event: com.akita.app.data.local.entity.PlayEventEntity)

    @Query("DELETE FROM play_events WHERE playedAt < :cutoff")
    suspend fun prunePlayEvents(cutoff: Long)

    @Query(
        "SELECT songId, COUNT(*) AS playCount FROM play_events " +
            "WHERE playedAt >= :since GROUP BY songId ORDER BY playCount DESC LIMIT :limit"
    )
    suspend fun topPlayedSongs(since: Long, limit: Int): List<com.akita.app.data.local.entity.SongPlayCount>

    @Query("SELECT * FROM genre_recommendations ORDER BY position ASC")
    fun observeGenreRecommendations(): Flow<List<com.akita.app.data.local.entity.GenreRecommendationEntity>>

    @Query("SELECT MAX(updatedAt) FROM genre_recommendations")
    suspend fun latestGenreUpdate(): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGenreRecommendations(
        items: List<com.akita.app.data.local.entity.GenreRecommendationEntity>,
    )

    @Query("DELETE FROM genre_recommendations")
    suspend fun clearGenreRecommendations()
}

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE songId = :songId")
    suspend fun get(songId: String): com.akita.app.data.local.entity.LyricsEntity?

    @Query("SELECT * FROM lyrics WHERE songId = :songId")
    fun observe(songId: String): Flow<com.akita.app.data.local.entity.LyricsEntity?>

    @Upsert
    suspend fun upsert(entity: com.akita.app.data.local.entity.LyricsEntity)

    @Query("UPDATE lyrics SET offsetMs = :offsetMs WHERE songId = :songId")
    suspend fun updateOffset(songId: String, offsetMs: Long)

    @Query("DELETE FROM lyrics WHERE songId = :songId")
    suspend fun delete(songId: String)
}

@Dao
interface DownloadDao {
    @Upsert
    suspend fun upsert(entity: com.akita.app.data.local.entity.DownloadEntity)

    @Query("SELECT * FROM downloads WHERE songId = :songId")
    suspend fun get(songId: String): com.akita.app.data.local.entity.DownloadEntity?

    @Query("SELECT * FROM downloads WHERE songId = :songId")
    fun observe(songId: String): Flow<com.akita.app.data.local.entity.DownloadEntity?>

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<com.akita.app.data.local.entity.DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' ORDER BY completedAt DESC")
    fun observeCompleted(): Flow<List<com.akita.app.data.local.entity.DownloadWithSong>>

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAllWithSongs(): Flow<List<com.akita.app.data.local.entity.DownloadWithSong>>

    @Query("DELETE FROM downloads WHERE songId = :songId")
    suspend fun delete(songId: String)

    @Query("UPDATE downloads SET status = :status, error = :error WHERE songId = :songId")
    suspend fun setStatus(songId: String, status: com.akita.app.domain.model.DownloadStatus, error: String?)

    @Query("UPDATE downloads SET progress = :progress, bytes = :bytes WHERE songId = :songId")
    suspend fun setProgress(songId: String, progress: Int, bytes: Long)

    @Query("SELECT COALESCE(SUM(bytes), 0) FROM downloads WHERE status = 'COMPLETED'")
    fun observeTotalBytes(): Flow<Long>
}

@Dao
interface QueueDao {
    @Query("SELECT * FROM queue_items ORDER BY position ASC")
    suspend fun items(): List<com.akita.app.data.local.entity.QueueItemEntity>

    @Query("SELECT * FROM queue_state WHERE id = 1")
    suspend fun state(): com.akita.app.data.local.entity.QueueStateEntity?

    @Upsert
    suspend fun saveState(state: com.akita.app.data.local.entity.QueueStateEntity)

    @Query("DELETE FROM queue_items")
    suspend fun clearItems()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<com.akita.app.data.local.entity.QueueItemEntity>)

    @Transaction
    suspend fun replaceQueue(items: List<com.akita.app.data.local.entity.QueueItemEntity>) {
        clearItems()
        insertItems(items)
    }

    @Query("DELETE FROM queue_state")
    suspend fun clearState()
}
