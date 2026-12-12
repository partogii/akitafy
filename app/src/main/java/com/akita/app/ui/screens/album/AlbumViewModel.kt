package com.akita.app.ui.screens.album

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akita.app.core.userMessage
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.MusicRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AlbumUiState(
    val title: String = "",
    val artist: String = "",
    val thumbnailUrl: String? = null,
    val songs: List<Song> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class AlbumViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(AlbumUiState())
    val state: StateFlow<AlbumUiState> = _state.asStateFlow()

    fun load(albumUrl: String) {
        viewModelScope.launch {
            _state.value = AlbumUiState(isLoading = true)
            try {
                val album = musicRepository.importPlaylist(albumUrl)
                _state.value = AlbumUiState(
                    title = album.name,
                    artist = album.description.orEmpty(),
                    thumbnailUrl = album.thumbnailUrl,
                    songs = album.songs,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.value = AlbumUiState(error = error.userMessage())
            }
        }
    }
}
