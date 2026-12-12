package com.akita.app.domain.repository

import com.akita.app.domain.model.AppSettings
import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.Song
import com.akita.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun setApiKey(key: String)
    suspend fun setLastFmApiKey(key: String)
    suspend fun setGeniusApiKey(key: String)
    suspend fun setUseApiSearch(enabled: Boolean)
    suspend fun setAudioQuality(quality: AudioQuality)
    suspend fun setDownloadQuality(quality: AudioQuality)
    suspend fun setOfflineMode(enabled: Boolean)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setEqualizerEnabled(enabled: Boolean)
    suspend fun setEqualizerPreset(preset: String)
    suspend fun setPlaybackSpeed(speed: Float)
    suspend fun setDownloadOverWifiOnly(enabled: Boolean)
    suspend fun setMusicVideoEnabled(enabled: Boolean)
    suspend fun setAutoUpdateEnabled(enabled: Boolean)
    suspend fun setAlbumViewMode(enabled: Boolean)
    suspend fun setAutoPlayNext(enabled: Boolean)
    suspend fun setSpotifyCanvasEnabled(enabled: Boolean)
    suspend fun setSpotifyAccessToken(token: String)
    suspend fun setSpotifyClientId(key: String)
    suspend fun setSpotifyClientSecret(key: String)
    suspend fun setAppleMusicDeveloperToken(key: String)
    suspend fun setDisplayName(name: String)
    suspend fun setProfilePicturePath(path: String?)
}
