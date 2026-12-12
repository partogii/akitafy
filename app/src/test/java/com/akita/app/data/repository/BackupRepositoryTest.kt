package com.akita.app.data.repository

import com.akita.app.domain.model.Playlist
import com.akita.app.domain.model.PlaylistWithSongs
import com.akita.app.domain.model.SearchHistoryItem
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRepositoryTest {

    private val songA = Song(
        id = "aaaaaaaaaaa",
        title = "Song A",
        artist = "Artist",
        durationMs = 180_000,
        thumbnailUrl = null,
    )
    private val songB = Song(
        id = "bbbbbbbbbbb",
        title = "Song B",
        artist = "Artist",
        durationMs = 200_000,
        thumbnailUrl = null,
    )

    @Test
    fun `round trips playlists and likes`() = runTest {
        val library = FakeLibraryRepository()
        library.like(songA)
        library.createPlaylist("Road trip", listOf(songA, songB))

        val backup = BackupRepositoryImpl(library)
        val json = backup.exportJson()
        assertTrue(json.contains("Road trip"))
        assertTrue(json.contains("akita-backup"))

        val restored = FakeLibraryRepository()
        val summary = BackupRepositoryImpl(restored).importJson(json)

        assertEquals(1, summary.playlists)
        assertEquals(1, summary.likedSongs)
        assertEquals("Road trip", restored.playlists.value.first().name)
        assertEquals(2, restored.getPlaylistSongs(restored.playlists.value.first().id).size)
        assertTrue(restored.liked.value.any { it.id == songA.id })
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects files that are not akita backups`() = runTest {
        BackupRepositoryImpl(FakeLibraryRepository())
            .importJson("""{"format":"something-else"}""")
    }

    private class FakeLibraryRepository : LibraryRepository {
        val liked = MutableStateFlow<List<Song>>(emptyList())
        val playlists = MutableStateFlow<List<Playlist>>(emptyList())
        private val contents = mutableMapOf<Long, List<Song>>()
        private var nextId = 1L

        fun like(song: Song) {
            liked.value = liked.value + song
        }

        fun createPlaylist(name: String, songs: List<Song>): Long {
            val id = nextId++
            playlists.value = playlists.value + Playlist(
                id = id,
                name = name,
                songCount = songs.size,
            )
            contents[id] = songs
            return id
        }

        override fun observeLikedSongs(): Flow<List<Song>> = liked
        override fun observeLikedCount(): Flow<Int> = liked.map { it.size }
        override fun observeIsLiked(songId: String): Flow<Boolean> =
            liked.map { songs -> songs.any { it.id == songId } }

        override suspend fun setLiked(song: Song, liked: Boolean) {
            this.liked.value = if (liked) {
                this.liked.value.filterNot { it.id == song.id } + song
            } else {
                this.liked.value.filterNot { it.id == song.id }
            }
        }

        override fun observePlaylists(): Flow<List<Playlist>> = playlists
        override fun observePlaylist(playlistId: Long): Flow<PlaylistWithSongs?> =
            playlists.map { list ->
                list.firstOrNull { it.id == playlistId }?.let {
                    PlaylistWithSongs(it, contents[playlistId].orEmpty())
                }
            }

        override suspend fun getPlaylistSongs(playlistId: Long): List<Song> =
            contents[playlistId].orEmpty()

        override suspend fun searchLocalSongs(query: String, limit: Int): List<Song> =
            liked.value
                .filter {
                    it.title.contains(query, ignoreCase = true) ||
                        it.artist.contains(query, ignoreCase = true)
                }
                .take(limit)

        override suspend fun createPlaylist(name: String, coverUri: String?): Long =
            createPlaylist(name, emptyList())

        override suspend fun renamePlaylist(playlistId: Long, name: String) {
            playlists.value = playlists.value.map {
                if (it.id == playlistId) it.copy(name = name) else it
            }
        }

        override suspend fun setPlaylistCover(playlistId: Long, coverUri: String?) {
            playlists.value = playlists.value.map {
                if (it.id == playlistId) it.copy(coverUri = coverUri) else it
            }
        }

        override suspend fun deletePlaylist(playlistId: Long) {
            playlists.value = playlists.value.filterNot { it.id == playlistId }
            contents.remove(playlistId)
        }

        override suspend fun addSongToPlaylist(playlistId: Long, song: Song): Boolean {
            val current = contents[playlistId].orEmpty()
            if (current.any { it.id == song.id }) return false
            contents[playlistId] = current + song
            return true
        }

        override suspend fun addSongsToPlaylist(playlistId: Long, songs: List<Song>): Int {
            var added = 0
            songs.forEach { song ->
                if (addSongToPlaylist(playlistId, song)) added++
            }
            return added
        }

        override suspend fun removeSongFromPlaylist(playlistId: Long, songId: String) {
            contents[playlistId] = contents[playlistId].orEmpty().filterNot { it.id == songId }
        }

        override suspend fun reorderPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
            val current = contents[playlistId].orEmpty().toMutableList()
            if (fromIndex in current.indices && toIndex in current.indices) {
                current.add(toIndex, current.removeAt(fromIndex))
                contents[playlistId] = current
            }
        }

        override fun observeRecentlyPlayed(limit: Int): Flow<List<Song>> = MutableStateFlow(emptyList())
        override suspend fun recordPlayed(song: Song) = Unit
        override suspend fun clearRecentlyPlayed() = Unit
        override suspend fun removeRecentlyPlayed(songId: String) = Unit

  override suspend fun recentlyPlayedIds(days: Int): List<String> = emptyList()
        override fun observeSearchHistory(limit: Int): Flow<List<SearchHistoryItem>> = MutableStateFlow(emptyList())
        override suspend fun recordSearch(query: String) = Unit
        override suspend fun recordSearchItem(item: SearchHistoryItem, replaceQuery: String?) = Unit
        override suspend fun deleteSearch(query: String) = Unit
        override suspend fun clearSearchHistory() = Unit
    }
}
