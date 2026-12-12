package com.akita.app.domain.repository

import com.akita.app.domain.model.Playlist
import com.akita.app.domain.model.PlaylistWithSongs
import com.akita.app.domain.model.SearchHistoryItem
import com.akita.app.domain.model.Song
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    fun observeLikedSongs(): Flow<List<Song>>
    fun observeLikedCount(): Flow<Int>
    fun observeIsLiked(songId: String): Flow<Boolean>
    suspend fun setLiked(song: Song, liked: Boolean)

    fun observePlaylists(): Flow<List<Playlist>>
    fun observePlaylist(playlistId: Long): Flow<PlaylistWithSongs?>
    suspend fun getPlaylistSongs(playlistId: Long): List<Song>
    suspend fun createPlaylist(name: String, coverUri: String? = null): Long
    suspend fun renamePlaylist(playlistId: Long, name: String)
    suspend fun setPlaylistCover(playlistId: Long, coverUri: String?)
    suspend fun deletePlaylist(playlistId: Long)
    suspend fun addSongToPlaylist(playlistId: Long, song: Song): Boolean
    suspend fun addSongsToPlaylist(playlistId: Long, songs: List<Song>): Int
    suspend fun removeSongFromPlaylist(playlistId: Long, songId: String)
    suspend fun reorderPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int)

    suspend fun searchLocalSongs(query: String, limit: Int = 20): List<Song>

    fun observeRecentlyPlayed(limit: Int = 20): Flow<List<Song>>
    suspend fun recordPlayed(song: Song)
    suspend fun clearRecentlyPlayed()
    suspend fun removeRecentlyPlayed(songId: String)

    /** Song ids played in the last [days] days, used by autoplay to avoid repeats. */
    suspend fun recentlyPlayedIds(days: Int = 7): List<String>

    fun observeSearchHistory(limit: Int = 20): Flow<List<SearchHistoryItem>>
    suspend fun recordSearch(query: String)
    suspend fun recordSearchItem(item: SearchHistoryItem, replaceQuery: String? = null)
    suspend fun deleteSearch(query: String)
    suspend fun clearSearchHistory()
}
