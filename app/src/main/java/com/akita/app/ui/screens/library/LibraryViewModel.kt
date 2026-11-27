package com.akita.app.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akita.app.domain.model.DownloadItem
import com.akita.app.domain.model.Playlist
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.DownloadRepository
import com.akita.app.domain.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val playlists: List<Playlist> = emptyList(),
    val likedSongs: List<Song> = emptyList(),
    val recentlyPlayed: List<Song> = emptyList(),
    val downloads: List<DownloadItem> = emptyList(),
    val totalDownloadBytes: Long = 0L,
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    downloadRepository: DownloadRepository,
) : ViewModel() {

    val uiState: StateFlow<LibraryUiState> = combine(
        libraryRepository.observePlaylists(),
        libraryRepository.observeLikedSongs(),
        libraryRepository.observeRecentlyPlayed(limit = 20),
        downloadRepository.observeDownloads(),
        downloadRepository.observeTotalBytes(),
    ) { playlists, liked, recent, downloads, bytes ->
        LibraryUiState(
            playlists = playlists,
            likedSongs = liked,
            recentlyPlayed = recent,
            downloads = downloads,
            totalDownloadBytes = bytes,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { libraryRepository.createPlaylist(name) }
    }

    fun removeRecentlyPlayed(songId: String) {
        viewModelScope.launch { libraryRepository.removeRecentlyPlayed(songId) }
    }

    fun clearRecentlyPlayed() {
        viewModelScope.launch { libraryRepository.clearRecentlyPlayed() }
    }
}
