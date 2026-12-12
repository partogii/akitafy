package com.akita.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.akita.app.domain.model.AppSettings
import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.ThemeMode
import com.akita.app.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "akita_settings")

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : SettingsRepository {

    private object Keys {
        val API_KEY = stringPreferencesKey("api_key")
        val LAST_FM_API_KEY = stringPreferencesKey("last_fm_api_key")
    val GENIUS_API_KEY = stringPreferencesKey("genius_api_key")
        val USE_API = booleanPreferencesKey("use_api_search")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val DOWNLOAD_QUALITY = stringPreferencesKey("download_quality")
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode")
        val THEME = stringPreferencesKey("theme_mode")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val SPEED = floatPreferencesKey("playback_speed")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
    val MUSIC_VIDEO = booleanPreferencesKey("music_video_enabled")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update_enabled")
        val ALBUM_VIEW_MODE = booleanPreferencesKey("album_view_mode")
    val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
    val SPOTIFY_CANVAS = booleanPreferencesKey("spotify_canvas_enabled")
    val SPOTIFY_ACCESS_TOKEN = stringPreferencesKey("spotify_access_token")
    val SPOTIFY_CLIENT_ID = stringPreferencesKey("spotify_client_id")
    val SPOTIFY_CLIENT_SECRET = stringPreferencesKey("spotify_client_secret")
    val APPLE_MUSIC_TOKEN = stringPreferencesKey("apple_music_token")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val PROFILE_PICTURE_PATH = stringPreferencesKey("profile_picture_path")
    }

    override val settings: Flow<AppSettings> = context.settingsDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            AppSettings(
                apiKey = prefs[Keys.API_KEY].orEmpty(),
                lastFmApiKey = prefs[Keys.LAST_FM_API_KEY].orEmpty(),
                geniusApiKey = prefs[Keys.GENIUS_API_KEY].orEmpty(),
                useApiSearch = prefs[Keys.USE_API] ?: false,
                audioQuality = AudioQuality.fromName(prefs[Keys.AUDIO_QUALITY]),
                downloadQuality = AudioQuality.fromName(prefs[Keys.DOWNLOAD_QUALITY] ?: AudioQuality.HIGH.name),
                offlineMode = prefs[Keys.OFFLINE_MODE] ?: false,
                themeMode = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME] } ?: ThemeMode.DARK,
                equalizerEnabled = prefs[Keys.EQ_ENABLED] ?: false,
                equalizerPreset = prefs[Keys.EQ_PRESET] ?: "Normal",
                playbackSpeed = prefs[Keys.SPEED] ?: 1f,
                downloadOverWifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
                musicVideoEnabled = prefs[Keys.MUSIC_VIDEO] ?: true,
                autoUpdateEnabled = prefs[Keys.AUTO_UPDATE] ?: true,
                albumViewMode = prefs[Keys.ALBUM_VIEW_MODE] ?: false,
                autoPlayNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
                spotifyCanvasEnabled = prefs[Keys.SPOTIFY_CANVAS] ?: true,
                spotifyAccessToken = prefs[Keys.SPOTIFY_ACCESS_TOKEN].orEmpty(),
                spotifyClientId = prefs[Keys.SPOTIFY_CLIENT_ID].orEmpty(),
                spotifyClientSecret = prefs[Keys.SPOTIFY_CLIENT_SECRET].orEmpty(),
                appleMusicDeveloperToken = prefs[Keys.APPLE_MUSIC_TOKEN].orEmpty(),
                displayName = prefs[Keys.DISPLAY_NAME].orEmpty(),
                profilePicturePath = prefs[Keys.PROFILE_PICTURE_PATH],
            )
        }

    override suspend fun setApiKey(key: String) = edit { it[Keys.API_KEY] = key.trim() }

    override suspend fun setLastFmApiKey(key: String) = edit { it[Keys.LAST_FM_API_KEY] = key.trim() }
    override suspend fun setGeniusApiKey(key: String) = edit { it[Keys.GENIUS_API_KEY] = key.trim() }

    override suspend fun setUseApiSearch(enabled: Boolean) = edit { it[Keys.USE_API] = enabled }

    override suspend fun setAudioQuality(quality: AudioQuality) = edit { it[Keys.AUDIO_QUALITY] = quality.name }

    override suspend fun setDownloadQuality(quality: AudioQuality) = edit { it[Keys.DOWNLOAD_QUALITY] = quality.name }

    override suspend fun setOfflineMode(enabled: Boolean) = edit { it[Keys.OFFLINE_MODE] = enabled }

    override suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME] = mode.name }

    override suspend fun setEqualizerEnabled(enabled: Boolean) = edit { it[Keys.EQ_ENABLED] = enabled }

    override suspend fun setEqualizerPreset(preset: String) = edit { it[Keys.EQ_PRESET] = preset }

    override suspend fun setPlaybackSpeed(speed: Float) =
        edit { it[Keys.SPEED] = speed.coerceIn(0.25f, 2.5f) }

    override suspend fun setDownloadOverWifiOnly(enabled: Boolean) = edit { it[Keys.WIFI_ONLY] = enabled }
    override suspend fun setMusicVideoEnabled(enabled: Boolean) = edit { it[Keys.MUSIC_VIDEO] = enabled }
    override suspend fun setAutoUpdateEnabled(enabled: Boolean) = edit { it[Keys.AUTO_UPDATE] = enabled }

    override suspend fun setAlbumViewMode(enabled: Boolean) = edit { it[Keys.ALBUM_VIEW_MODE] = enabled }

    override suspend fun setAutoPlayNext(enabled: Boolean) = edit { it[Keys.AUTO_PLAY_NEXT] = enabled }
    override suspend fun setSpotifyCanvasEnabled(enabled: Boolean) = edit { it[Keys.SPOTIFY_CANVAS] = enabled }
    override suspend fun setSpotifyAccessToken(token: String) = edit { it[Keys.SPOTIFY_ACCESS_TOKEN] = token.trim() }
    override suspend fun setSpotifyClientId(key: String) = edit { it[Keys.SPOTIFY_CLIENT_ID] = key.trim() }
    override suspend fun setSpotifyClientSecret(key: String) = edit { it[Keys.SPOTIFY_CLIENT_SECRET] = key.trim() }
    override suspend fun setAppleMusicDeveloperToken(key: String) = edit { it[Keys.APPLE_MUSIC_TOKEN] = key.trim() }

    override suspend fun setDisplayName(name: String) = edit { it[Keys.DISPLAY_NAME] = name.trim() }

    override suspend fun setProfilePicturePath(path: String?) = edit {
        if (path.isNullOrBlank()) it.remove(Keys.PROFILE_PICTURE_PATH) else it[Keys.PROFILE_PICTURE_PATH] = path
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.settingsDataStore.edit { prefs -> block(prefs) }
    }
}
