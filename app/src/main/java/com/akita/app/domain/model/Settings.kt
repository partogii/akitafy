package com.akita.app.domain.model

enum class AudioQuality(val label: String, val description: String) {
    LOW("Low", "Uses less data (approx. 48 kbps)"),
    NORMAL("Normal", "Balanced quality (approx. 128 kbps)"),
    HIGH("High", "Best available audio (approx. 256 kbps)");

    companion object {
        fun fromName(value: String?): AudioQuality =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: NORMAL
    }
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    BLACK("Pure black"),
    SYSTEM("Follow system"),
}

data class AppSettings(
    val apiKey: String = "",
    val lastFmApiKey: String = "",
    val geniusApiKey: String = "",
    val useApiSearch: Boolean = false,
    val audioQuality: AudioQuality = AudioQuality.NORMAL,
    val downloadQuality: AudioQuality = AudioQuality.HIGH,
    val offlineMode: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: String = "Normal",
    val playbackSpeed: Float = 1.0f,
    val downloadOverWifiOnly: Boolean = false,
    val autoPlayNext: Boolean = true,
    val spotifyCanvasEnabled: Boolean = true,
    val spotifyAccessToken: String = "",
    val spotifyClientId: String = "",
    val spotifyClientSecret: String = "",
    val appleMusicDeveloperToken: String = "",
    val musicVideoEnabled: Boolean = true,
    val autoUpdateEnabled: Boolean = true,
    val albumViewMode: Boolean = false,
    val displayName: String = "",
    val profilePicturePath: String? = null,
) {
    val hasApiKey: Boolean get() = apiKey.isNotBlank()
    val hasLastFmApiKey: Boolean get() = lastFmApiKey.isNotBlank()
}
