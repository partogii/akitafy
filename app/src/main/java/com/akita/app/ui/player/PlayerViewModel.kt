package com.akita.app.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akita.app.domain.model.DownloadItem
import com.akita.app.domain.model.DownloadStatus
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.DownloadRepository
import com.akita.app.domain.repository.LibraryRepository
import com.akita.app.domain.repository.MusicRepository
import com.akita.app.playback.PlayerController
import com.akita.app.playback.PlaybackUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val controller: PlayerController,
    private val libraryRepository: LibraryRepository,
    private val downloadRepository: DownloadRepository,
    private val musicRepository: MusicRepository,
) : ViewModel() {

    val state: StateFlow<PlaybackUiState> = controller.state

    @OptIn(ExperimentalCoroutinesApi::class)
    val isLiked: StateFlow<Boolean> = state
        .map { it.currentSong?.id }
        .distinctUntilChanged()
        .flatMapLatest { songId ->
            if (songId == null) flowOf(false) else libraryRepository.observeIsLiked(songId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentDownload: StateFlow<DownloadItem?> = state
        .map { it.currentSong?.id }
        .distinctUntilChanged()
        .flatMapLatest { songId ->
            if (songId == null) flowOf(null) else downloadRepository.observeDownload(songId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun resolveVideoStream(song: Song): com.akita.app.domain.model.VideoPlaybackStream? =
        musicRepository.resolveMusicVideo(
            song,
            com.akita.app.domain.model.AudioQuality.HIGH,
        )

    suspend fun resolveAudioStream(songId: String): com.akita.app.domain.model.AudioStream? =
        runCatching { musicRepository.resolveStream(songId, com.akita.app.domain.model.AudioQuality.HIGH) }.getOrNull()

    fun downloadCurrent() {
        val song = state.value.currentSong ?: return
        val download = currentDownload.value
        viewModelScope.launch {
            when (download?.status) {
                null, DownloadStatus.CANCELLED, DownloadStatus.FAILED ->
                    downloadRepository.download(song)
                DownloadStatus.PAUSED -> downloadRepository.resume(song.id)
                DownloadStatus.COMPLETED -> downloadRepository.remove(song.id)
                DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING ->
                    downloadRepository.pause(song.id)
            }
        }
    }

    fun toggleLike() {
        val song = state.value.currentSong ?: return
        val liked = isLiked.value
        viewModelScope.launch { libraryRepository.setLiked(song, !liked) }
    }

    fun play(songs: List<Song>, startIndex: Int, shuffle: Boolean = false) =
        controller.playQueue(songs, startIndex, shuffle)

    fun playSong(song: Song) = controller.playSong(song)
    fun playRadio(song: Song) = controller.playSong(song)
    fun playNext(song: Song) = controller.playNext(song)
    fun addToQueue(song: Song) = controller.addToQueue(song)
    fun play() = controller.play()
    fun setAudioMuted(muted: Boolean) = controller.setAudioMuted(muted)
    fun togglePlayPause() = controller.togglePlayPause()
    fun next() = controller.next()
    fun previous() = controller.previous()
    fun seekTo(positionMs: Long) = controller.seekTo(positionMs)
    fun toggleShuffle() = controller.toggleShuffle()
    fun cycleRepeat() = controller.cycleRepeat()
    fun setSleepTimer(minutes: Int) = controller.setSleepTimer(minutes)
    fun setPlaybackSpeed(speed: Float) = controller.setPlaybackSpeed(speed)
    fun setReverbPreset(preset: String) = controller.setReverbPreset(preset)
    fun skipToQueueItem(index: Int) = controller.skipToQueueItem(index)
    fun removeQueueItem(index: Int) = controller.removeQueueItem(index)
    fun moveQueueItem(from: Int, to: Int) = controller.moveQueueItem(from, to)
    fun clearQueue() = controller.clearQueue()
    fun dismissError() = controller.dismissError()
}
