package com.akita.app.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akita.app.domain.model.DownloadItem
import com.akita.app.domain.model.DownloadStatus
import com.akita.app.domain.model.Playlist
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.DownloadRepository
import com.akita.app.domain.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SongActionsViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val downloadRepository: DownloadRepository,
) : ViewModel() {

    /** Null until the library emits, so the picker can show a loading state instead of create mode. */
    val playlists = libraryRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun observeLiked(songId: String): Flow<Boolean> = libraryRepository.observeIsLiked(songId)

    fun observeDownload(songId: String): Flow<DownloadItem?> =
        downloadRepository.observeDownload(songId)

    fun toggleLike(song: Song, currentlyLiked: Boolean) {
        viewModelScope.launch {
            // Toggle like status
            libraryRepository.setLiked(song, !currentlyLiked)
            // If liking the song (not unliking), also download it
            if (!currentlyLiked) {
                downloadRepository.download(song)
            }
        }
    }

    fun addToPlaylist(playlistId: Long, song: Song) {
        viewModelScope.launch { libraryRepository.addSongToPlaylist(playlistId, song) }
    }

    fun createPlaylistWithSong(name: String, song: Song) {
        viewModelScope.launch {
            val id = libraryRepository.createPlaylist(name)
            libraryRepository.addSongToPlaylist(id, song)
        }
    }

    fun download(song: Song) {
        viewModelScope.launch { downloadRepository.download(song) }
    }

    fun pauseDownload(songId: String) {
        viewModelScope.launch { downloadRepository.pause(songId) }
    }

    fun resumeDownload(songId: String) {
        viewModelScope.launch { downloadRepository.resume(songId) }
    }

    fun retryDownload(songId: String) {
        viewModelScope.launch { downloadRepository.retry(songId) }
    }

    fun cancelDownload(songId: String) {
        viewModelScope.launch { downloadRepository.cancel(songId) }
    }

    fun removeDownload(songId: String) {
        viewModelScope.launch { downloadRepository.remove(songId) }
    }
}

val DownloadItem.isCompleted: Boolean
    get() = status == DownloadStatus.COMPLETED && audioPath != null

val Playlist.subtitle: String
    get() = "$songCount ${if (songCount == 1) "song" else "songs"}"
