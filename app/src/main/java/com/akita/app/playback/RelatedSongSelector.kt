package com.akita.app.playback

import com.akita.app.domain.model.Song
import com.akita.app.domain.util.TitleCleaner
import java.util.Locale

internal fun rankRelatedSongs(
    current: Song,
    lastFm: List<Song>,
    similarArtists: List<Song>,
    musicSearch: List<Song>,
    genreSongs: List<Song>,
    excludedIds: Set<String>,
): List<Song> {
    val currentTitle = current.title.trim().lowercase(Locale.ROOT)
    val candidates = (lastFm + similarArtists + musicSearch + genreSongs)
        .distinctBy(Song::id)
        .filter { song ->
            song.id != current.id &&
                song.id !in excludedIds &&
                !song.isLive &&
                song.title.trim().lowercase(Locale.ROOT) != currentTitle &&
                !NON_MUSIC_TITLE_MARKER.containsMatchIn(song.title)
        }
    val firstFromArtist = ArrayList<Song>()
    val remaining = ArrayList<Song>()
    val seenArtists = HashSet<String>()
    candidates.forEach { song ->
        val artist = normalizeArtist(song.artist)
        if (artist.isBlank() || seenArtists.add(artist)) {
            firstFromArtist += song
        } else {
            remaining += song
        }
    }
    return firstFromArtist + remaining
}

private fun normalizeArtist(value: String): String =
    TitleCleaner.cleanArtist(value)
        .trim()
        .lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]"), "")

private val NON_MUSIC_TITLE_MARKER = Regex(
    """\b(?:reaction|reacts|review|interview|podcast|vlog|gameplay|trailer|tutorial|how\s+to|news|highlights|full\s+episode)\b""",
    RegexOption.IGNORE_CASE,
)
