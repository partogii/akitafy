package com.akita.app.domain.model

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val translation: String? = null,
)

data class Lyrics(
    val songId: String,
    /** Non-null and non-empty when time-synced lyrics were found. */
    val lines: List<LyricLine> = emptyList(),
    /** Plain, unsynced lyrics. */
    val plainText: String? = null,
    val instrumental: Boolean = false,
    /** Per-song manual correction, applied on top of the file timings. */
    val offsetMs: Long = 0L,
    val matchedTitle: String? = null,
    val matchedArtist: String? = null,
    val source: String? = null,
    val syncedAvailable: Boolean = lines.isNotEmpty(),
    val translationLanguage: String? = null,
) {
    val hasAnyLyrics: Boolean
        get() = syncedAvailable || !plainText.isNullOrBlank() || instrumental

    companion object {
        fun unavailable(songId: String) = Lyrics(songId = songId)
    }
}
