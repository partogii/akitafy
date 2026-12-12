package com.akita.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akita.app.core.userMessage
import com.akita.app.domain.model.AppSettings
import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.ThemeMode
import com.akita.app.domain.repository.BackupRepository
import com.akita.app.domain.repository.LibraryRepository
import com.akita.app.domain.repository.SettingsRepository
import com.akita.app.data.update.AppUpdateManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val backupRepository: BackupRepository,
    private val libraryRepository: LibraryRepository,
    private val appUpdateManager: AppUpdateManager,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    val updateState = appUpdateManager.state

    fun setApiKey(key: String) = viewModelScope.launch { settingsRepository.setApiKey(key) }

    fun setLastFmApiKey(key: String) = viewModelScope.launch { settingsRepository.setLastFmApiKey(key) }

    fun setGeniusApiKey(key: String) = viewModelScope.launch { settingsRepository.setGeniusApiKey(key) }

    fun setUseApiSearch(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setUseApiSearch(enabled) }

    fun setAudioQuality(quality: AudioQuality) =
        viewModelScope.launch { settingsRepository.setAudioQuality(quality) }

    fun setDownloadQuality(quality: AudioQuality) =
        viewModelScope.launch { settingsRepository.setDownloadQuality(quality) }

    fun setOfflineMode(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setOfflineMode(enabled) }

    fun setThemeMode(mode: ThemeMode) =
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }

    fun setDownloadOverWifiOnly(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setDownloadOverWifiOnly(enabled) }

    fun setMusicVideoEnabled(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setMusicVideoEnabled(enabled) }

    fun setEqualizerEnabled(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setEqualizerEnabled(enabled) }

    fun setEqualizerPreset(preset: String) =
        viewModelScope.launch { settingsRepository.setEqualizerPreset(preset) }

    fun setAlbumViewMode(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setAlbumViewMode(enabled) }

    fun setAutoPlayNext(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setAutoPlayNext(enabled) }

    fun setAutoUpdateEnabled(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setAutoUpdateEnabled(enabled) }

    fun setSpotifyCanvasEnabled(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setSpotifyCanvasEnabled(enabled) }
    fun setSpotifyAccessToken(token: String) =
        viewModelScope.launch { settingsRepository.setSpotifyAccessToken(token) }

    fun setSpotifyClientId(key: String) =
        viewModelScope.launch { settingsRepository.setSpotifyClientId(key) }
    fun setSpotifyClientSecret(key: String) =
        viewModelScope.launch { settingsRepository.setSpotifyClientSecret(key) }
    fun setAppleMusicDeveloperToken(key: String) =
        viewModelScope.launch { settingsRepository.setAppleMusicDeveloperToken(key) }

    fun setPlaybackSpeed(speed: Float) =
        viewModelScope.launch { settingsRepository.setPlaybackSpeed(speed) }

    fun clearSearchHistory() = viewModelScope.launch {
        libraryRepository.clearSearchHistory()
        _message.value = "Search history cleared."
    }

    fun setDisplayName(name: String) =
        viewModelScope.launch { settingsRepository.setDisplayName(name) }

    fun setProfilePicturePath(path: String?) =
        viewModelScope.launch { settingsRepository.setProfilePicturePath(path) }

    fun exportBackup(onJson: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { backupRepository.exportJson() }
                .onSuccess(onJson)
                .onFailure { _message.value = it.userMessage() }
        }
    }

    fun importBackup(json: String) {
        viewModelScope.launch {
            runCatching { backupRepository.importJson(json) }
                .onSuccess { summary ->
                    _message.value =
                        "Restored ${summary.playlists} playlists and ${summary.likedSongs} liked songs."
                }
                .onFailure { _message.value = it.userMessage() }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}
