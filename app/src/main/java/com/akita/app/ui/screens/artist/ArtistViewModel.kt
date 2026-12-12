package com.akita.app.ui.screens.artist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akita.app.core.userMessage
import com.akita.app.domain.model.SearchTab
import com.akita.app.domain.model.PlaylistSummary
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.MusicRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ArtistUiState(
    val songs: List<Song> = emptyList(),
    val albums: List<PlaylistSummary> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ArtistViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ArtistUiState())
    val state: StateFlow<ArtistUiState> = _state.asStateFlow()

    fun load(artist: String) {
        viewModelScope.launch {
            _state.value = ArtistUiState(isLoading = true)
            try {
                val (songs, albums) = coroutineScope {
                    val songs = async { loadSongs(artist) }
                    val albums = async { loadAlbums(artist) }
                    songs.await() to albums.await()
                }
                _state.value = ArtistUiState(songs = songs, albums = albums)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.value = ArtistUiState(error = error.userMessage())
            }
        }
    }

    private suspend fun loadSongs(artist: String): List<Song> {
        val session = musicRepository.search(artist, SearchTab.SONGS)
        val songs = mutableListOf<Song>()
        repeat(MAX_ARTIST_PAGES) {
            if (it > 0 && !session.hasMore) return@repeat
            val page = session.loadMore()
            songs += page.songs
            if (!page.hasMore) return@repeat
        }
        return songs.distinctBy(Song::id)
    }

    private suspend fun loadAlbums(artist: String): List<PlaylistSummary> {
        val session = musicRepository.search(artist, SearchTab.ALBUMS)
        val albums = mutableListOf<PlaylistSummary>()
        repeat(MAX_ARTIST_PAGES) {
            if (it > 0 && !session.hasMore) return@repeat
            val page = session.loadMore()
            albums += page.playlists
            if (!page.hasMore) return@repeat
        }
        val normalizedArtist = normalize(artist)

        return albums.distinctBy(PlaylistSummary::url).filter { album ->
            val albumArtist = normalize(album.uploader.orEmpty())
            albumArtist.contains(normalizedArtist) || normalize(album.name).contains(normalizedArtist)
        }
    }

    private fun normalize(value: String): String =
        value.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")

    private companion object {
        const val MAX_ARTIST_PAGES = 3
    }
}
