package com.akita.app.ui.screens.playlist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akita.app.domain.model.PlaylistWithSongs
import com.akita.app.domain.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlaylistViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    private val playlistId: Long =
        savedStateHandle.get<Long>("playlistId")
            ?: savedStateHandle.get<String>("playlistId")?.toLongOrNull()
            ?: 0L

    val playlist = libraryRepository.observePlaylist(playlistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun rename(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { libraryRepository.renamePlaylist(playlistId, name.trim()) }
    }

    fun setCover(uri: String?) {
        viewModelScope.launch { libraryRepository.setPlaylistCover(playlistId, uri) }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            libraryRepository.deletePlaylist(playlistId)
            onDeleted()
        }
    }

    fun removeSong(songId: String) {
        viewModelScope.launch { libraryRepository.removeSongFromPlaylist(playlistId, songId) }
    }

    fun move(songs: List<com.akita.app.domain.model.Song>, from: Int, to: Int) {
        if (from !in songs.indices || to !in songs.indices || from == to) return
        viewModelScope.launch { libraryRepository.reorderPlaylist(playlistId, from, to) }
    }
}
