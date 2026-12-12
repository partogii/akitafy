package com.akita.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akita.app.core.userMessage
import com.akita.app.domain.model.Song
import com.akita.app.domain.model.RecommendationSection
import com.akita.app.domain.repository.GenreRepository
import com.akita.app.domain.repository.LibraryRepository
import com.akita.app.domain.repository.MusicRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val recentlyPlayed: List<Song> = emptyList(),
    val likedCount: Int = 0,
    val madeForYou: List<Song> = emptyList(),
    val becauseYouListenedTo: List<RecommendationSection> = emptyList(),
    val trending: List<Song> = emptyList(),
    val genreSections: List<com.akita.app.domain.model.GenreSection> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
) {
    val isEmpty: Boolean
        get() = recentlyPlayed.isEmpty() && madeForYou.isEmpty() && trending.isEmpty() &&
            genreSections.isEmpty() && !isLoading
}

private data class LoadState(val loading: Boolean = false, val error: String? = null)
private data class DiscoveryState(
    val trending: List<Song>,
    val madeForYou: List<Song>,
    val becauseYouListenedTo: List<RecommendationSection>,
    val load: LoadState,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val musicRepository: MusicRepository,
    private val genreRepository: GenreRepository,
) : ViewModel() {

    private val trending = MutableStateFlow<List<Song>>(emptyList())
    private val madeForYou = MutableStateFlow<List<Song>>(emptyList())
    private val becauseYouListenedTo = MutableStateFlow<List<RecommendationSection>>(emptyList())
    private val load = MutableStateFlow(LoadState(loading = true))
    private val genreSections = genreRepository.observeSections()

    private val libraryState = combine(
        libraryRepository.observeRecentlyPlayed(limit = 12),
        libraryRepository.observeLikedCount(),
    ) { recent, liked -> recent to liked }

    private val discoveryState = combine(
        trending,
        madeForYou,
        becauseYouListenedTo,
        load,
    ) { trendingSongs, forYou, because, loadState ->
        DiscoveryState(trendingSongs, forYou, because, loadState)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        libraryState,
        discoveryState,
        genreSections,
    ) { (recent, liked), discovery, genres ->
        HomeUiState(
            recentlyPlayed = recent,
            likedCount = liked,
            madeForYou = discovery.madeForYou,
            becauseYouListenedTo = discovery.becauseYouListenedTo,
            trending = discovery.trending,
            genreSections = genres,
            isLoading = discovery.load.loading,
            error = discovery.load.error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState(isLoading = true))

    init {
        refresh()
        observeSeeds()
    }

    fun refresh() {
        viewModelScope.launch {
            load.update { it.copy(loading = true, error = null) }
            runCatching { musicRepository.trending(limit = 24) }
                .onSuccess { songs ->
                    trending.value = songs
                    load.update { it.copy(loading = false, error = null) }
                }
                .onFailure { error ->
                    load.update { it.copy(loading = false, error = error.userMessage()) }
                }
        }
    }

    /** Builds home recommendations from music-filtered searches and similar-track sources. */
    private fun observeSeeds() {
        viewModelScope.launch {
            combine(
                libraryRepository.observeRecentlyPlayed(limit = 6),
                libraryRepository.observeLikedSongs(),
            ) { recent, liked -> (recent + liked).distinctBy { it.id }.take(6) }
                .distinctUntilChanged()
                .collectLatest { seeds ->
                    if (seeds.isEmpty()) {
                        madeForYou.value = emptyList()
                        becauseYouListenedTo.value = emptyList()
                        return@collectLatest
                    }
                    val recommendations = seeds.take(5).map { seed ->
                        seed to loadRecommendations(seed)
                    }
                    becauseYouListenedTo.value = recommendations.mapNotNull { (seed, songs) ->
                        if (songs.isEmpty()) null else RecommendationSection(seed, songs)
                    }
                    val made = recommendations.flatMap { it.second }
                        .filter { song -> seeds.none { it.id == song.id } }
                        .distinctBy { it.id }
                        .take(20)
                    madeForYou.value = made
                }
        }
    }

    private suspend fun loadRecommendations(seed: Song): List<Song> =
        try {
            musicRepository.recommendationsFor(seed, limit = 12)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
}
