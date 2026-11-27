package com.akita.app.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akita.app.core.userMessage
import com.akita.app.domain.model.PlaylistSummary
import com.akita.app.domain.model.SearchTab
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.LibraryRepository
import com.akita.app.domain.repository.MusicRepository
import com.akita.app.domain.source.SearchSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val submittedQuery: String = "",
    val tab: SearchTab = SearchTab.SONGS,
    val history: List<String> = emptyList(),
    val songs: List<Song> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val hasSearched: Boolean = false,
    val error: String? = null,
    val importing: String? = null,
    val importError: String? = null,
    val importedPlaylistId: Long? = null,
) {
    /** Results replace the history list as soon as a useful query exists. */
    val isSearchable: Boolean
        get() = hasSearched && query.isNotBlank()

    val isEmpty: Boolean
        get() = hasSearched && !isLoading && error == null && songs.isEmpty() && playlists.isEmpty()
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var session: SearchSession? = null
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            libraryRepository.observeSearchHistory(12).collect { history ->
                _uiState.update { it.copy(history = history) }
            }
        }
    }

    /**
     * Search-as-you-type: debounce the keystrokes, then load the first page for the current tab.
     * Results replace the history list immediately, so tapping a row starts playback directly.
     */
    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query, importError = null) }
        searchJob?.cancel()
        session = null
        val trimmed = query.trim()

        if (trimmed.length < 2) {
            _uiState.update {
                it.copy(
                    submittedQuery = "",
                    hasSearched = false,
                    songs = emptyList(),
                    playlists = emptyList(),
                    isLoading = false,
                    isLoadingMore = false,
                    hasMore = false,
                    error = null,
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                submittedQuery = trimmed,
                hasSearched = true,
                isLoading = true,
                isLoadingMore = false,
                hasMore = false,
                error = null,
            )
        }
        searchJob = viewModelScope.launch {
            delay(LIVE_SEARCH_DEBOUNCE_MS)
            performSearch(trimmed, _uiState.value.tab, recordHistory = false)
        }
    }

    fun submit(query: String = _uiState.value.query) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        _uiState.update {
            it.copy(
                query = trimmed,
                submittedQuery = trimmed,
                hasSearched = true,
                error = null,
                importedPlaylistId = null,
            )
        }
        startSearch(trimmed, _uiState.value.tab, recordHistory = true, clearResults = false)
    }

    /** Only explicit searches and song selections belong in the recent-search list. */
    fun recordCurrentQuery() {
        val trimmed = _uiState.value.submittedQuery.trim()
        if (trimmed.length < 2) return
        viewModelScope.launch { libraryRepository.recordSearch(trimmed) }
    }

    fun selectTab(tab: SearchTab) {
        if (_uiState.value.tab == tab) return
        _uiState.update {
            it.copy(tab = tab, songs = emptyList(), playlists = emptyList(), error = null)
        }
        val query = _uiState.value.submittedQuery
        if (query.isNotBlank()) startSearch(query, tab, recordHistory = false, clearResults = true)
    }

    fun loadMore() {
        val state = _uiState.value
        if (!state.hasMore || state.isLoading || state.isLoadingMore) return
        val activeSession = session ?: return
        val query = state.submittedQuery
        val tab = state.tab
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            try {
                val page = activeSession.loadMore()
                if (_uiState.value.submittedQuery != query || _uiState.value.tab != tab) return@launch
                _uiState.update {
                    it.copy(
                        songs = (it.songs + page.songs).distinctBy { song -> song.id },
                        playlists = (it.playlists + page.playlists).distinctBy { playlist -> playlist.url },
                        hasMore = page.hasMore,
                        isLoadingMore = false,
                    )
                }
            } catch (error: Throwable) {
                if (_uiState.value.submittedQuery != query || _uiState.value.tab != tab) return@launch
                _uiState.update {
                    it.copy(isLoadingMore = false, hasMore = false, error = error.userMessage())
                }
            }
        }
    }

    fun retry() {
        val state = _uiState.value
        if (state.submittedQuery.isBlank()) return
        startSearch(state.submittedQuery, state.tab, recordHistory = false, clearResults = true)
    }

    fun clearQuery() {
        searchJob?.cancel()
        session = null
        _uiState.update {
            it.copy(
                query = "",
                submittedQuery = "",
                hasSearched = false,
                songs = emptyList(),
                playlists = emptyList(),
                isLoading = false,
                isLoadingMore = false,
                hasMore = false,
                error = null,
                importError = null,
            )
        }
    }

    fun deleteHistory(query: String) {
        viewModelScope.launch { libraryRepository.deleteSearch(query) }
    }

    fun clearHistory() {
        viewModelScope.launch { libraryRepository.clearSearchHistory() }
    }

    fun importPlaylist(playlist: PlaylistSummary) {
        startPlaylistImport(playlist.url, playlist.name)
    }

    fun importPlaylistUrl(url: String) {
        val trimmedUrl = url.trim()
        if (!isYouTubePlaylistUrl(trimmedUrl)) {
            _uiState.update {
                it.copy(
                    importError = "Paste a YouTube playlist URL that includes a list parameter.",
                )
            }
            return
        }
        startPlaylistImport(trimmedUrl, "Importing playlist")
    }

    private fun startPlaylistImport(url: String, displayName: String) {
        if (_uiState.value.importing != null) return
        _uiState.update { it.copy(importing = displayName, importError = null) }
        viewModelScope.launch {
            try {
                val imported = musicRepository.importPlaylist(url)
                val id = libraryRepository.createPlaylist(
                    name = imported.name,
                    coverUri = imported.thumbnailUrl,
                )
                libraryRepository.addSongsToPlaylist(id, imported.songs)
                _uiState.update { it.copy(importing = null, importedPlaylistId = id) }
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(importing = null, importError = error.userMessage())
                }
            }
        }
    }

    private fun isYouTubePlaylistUrl(url: String): Boolean =
        YOUTUBE_PLAYLIST_URL.matches(url)

    fun dismissImportError() {
        _uiState.update { it.copy(importError = null) }
    }

    fun consumeImportedPlaylist() {
        _uiState.update { it.copy(importedPlaylistId = null) }
    }

    private fun startSearch(
        query: String,
        tab: SearchTab,
        recordHistory: Boolean,
        clearResults: Boolean,
    ) {
        searchJob?.cancel()
        session = null
        _uiState.update {
            it.copy(
                isLoading = true,
                isLoadingMore = false,
                hasMore = false,
                error = null,
                songs = if (clearResults) emptyList() else it.songs,
                playlists = if (clearResults) emptyList() else it.playlists,
            )
        }
        searchJob = viewModelScope.launch {
            performSearch(query, tab, recordHistory)
        }
    }

    private suspend fun performSearch(query: String, tab: SearchTab, recordHistory: Boolean) {
        if (recordHistory) libraryRepository.recordSearch(query)
        try {
            val newSession = musicRepository.search(query, tab)
            session = newSession
            val page = newSession.loadMore()
            if (_uiState.value.submittedQuery != query || _uiState.value.tab != tab) return
            _uiState.update {
                it.copy(
                    songs = page.songs,
                    playlists = page.playlists,
                    hasMore = page.hasMore,
                    isLoading = false,
                    error = null,
                )
            }
        } catch (error: Throwable) {
            if (_uiState.value.submittedQuery != query || _uiState.value.tab != tab) return
            _uiState.update {
                it.copy(isLoading = false, hasMore = false, error = error.userMessage())
            }
        }
    }

    private companion object {
        const val LIVE_SEARCH_DEBOUNCE_MS = 300L

        val YOUTUBE_PLAYLIST_URL = Regex(
            """^https?://(?:www\.|m\.|music\.)?youtube\.com/.*(?:[?&]list=)[^&\s]+.*$""",
            RegexOption.IGNORE_CASE,
        )
    }
}
