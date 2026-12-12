package com.akita.app.ui.screens.lyrics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akita.app.core.userMessage
import com.akita.app.domain.model.Lyrics
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.LyricsRepository
import com.akita.app.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LyricsUiState(
    val song: Song? = null,
    val lyrics: Lyrics? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
) {
    val notFound: Boolean
        get() = !isLoading && error == null && lyrics != null && !lyrics.hasAnyLyrics
}

@HiltViewModel
class LyricsViewModel @Inject constructor(
    private val playerController: PlayerController,
    private val lyricsRepository: LyricsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(LyricsUiState())
    val state: StateFlow<LyricsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            playerController.state
                .map { it.currentSong }
                .distinctUntilChanged()
                .collect { song ->
                    if (song == null) {
                        _state.value = LyricsUiState()
                        return@collect
                    }
                    load(song, forceRefresh = false)
                }
        }
    }

    private var cacheJob: kotlinx.coroutines.Job? = null
    private var loadJob: kotlinx.coroutines.Job? = null

    fun load(song: Song, forceRefresh: Boolean) {
        cacheJob?.cancel()
        loadJob?.cancel()
        _state.value = LyricsUiState(song = song, isLoading = true)
        cacheJob = viewModelScope.launch {
            lyricsRepository.observeLyrics(song.id).collect { cached ->
                if (cached != null && cached.hasAnyLyrics) {
                    _state.update { it.copy(lyrics = cached, isLoading = false) }
                }
            }
        }
        loadJob = viewModelScope.launch {
            try {
                val fetched = lyricsRepository.getLyrics(song, forceRefresh)
                _state.update { it.copy(lyrics = fetched, isLoading = false, error = null) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(isLoading = false, error = error.userMessage()) }
            }
        }
    }

    fun refresh() {
        val song = _state.value.song ?: return
        load(song, forceRefresh = true)
    }

    fun adjustOffset(deltaMs: Long) {
        val song = _state.value.song ?: return
        val current = _state.value.lyrics?.offsetMs ?: 0L
        val updated = (current + deltaMs).coerceIn(-30_000L, 30_000L)
        _state.update { state ->
            state.copy(lyrics = state.lyrics?.copy(offsetMs = updated))
        }
        viewModelScope.launch { lyricsRepository.setOffset(song.id, updated) }
    }

    fun resetOffset() {
        val song = _state.value.song ?: return
        _state.update { state -> state.copy(lyrics = state.lyrics?.copy(offsetMs = 0L)) }
        viewModelScope.launch { lyricsRepository.setOffset(song.id, 0L) }
    }
}
