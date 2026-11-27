package com.akita.app.domain.util

import java.util.Locale

/**
 * Turns raw Last.fm / YouTube tags into a single, presentable genre name. Returns null for junk
 * tags such as "seen live" or "2024".
 */
object GenreNormalizer {

    private val aliases = mapOf(
        "hip hop" to "Hip-Hop",
        "hip-hop" to "Hip-Hop",
        "hiphop" to "Hip-Hop",
        "rap" to "Hip-Hop",
        "r&b" to "R&B",
        "rnb" to "R&B",
        "r and b" to "R&B",
        "rhythm and blues" to "R&B",
        "kpop" to "K-Pop",
        "k-pop" to "K-Pop",
        "k pop" to "K-Pop",
        "jpop" to "J-Pop",
        "j-pop" to "J-Pop",
        "lofi" to "Lo-Fi",
        "lo-fi" to "Lo-Fi",
        "edm" to "Electronic",
        "electronica" to "Electronic",
        "alt rock" to "Alternative Rock",
        "alternative rock" to "Alternative Rock",
        "indie" to "Indie",
        "indie rock" to "Indie Rock",
        "reggaeton" to "Reggaeton",
        "reggaetón" to "Reggaeton",
        "afrobeat" to "Afrobeats",
        "afrobeats" to "Afrobeats",
        "dangdut" to "Dangdut",
        "drum and bass" to "Drum & Bass",
        "dnb" to "Drum & Bass",
    )

    private val junk = setOf(
        "seen live", "live", "love", "favorites", "favorite", "favourite", "awesome", "music",
        "spotify", "youtube", "official", "video", "audio", "hd", "hq", "lyrics", "new", "song",
        "songs", "album", "single", "artist", "band", "cover", "remix", "concert", "mtv", "vevo",
        "2010s", "2020s", "80s", "90s", "00s",
    )

    fun normalize(tags: List<String>): String? {
        val cleaned = tags.mapNotNull(::clean).distinct()
        val canonical = cleaned.firstOrNull { it in canonicalGenres }
        return canonical ?: cleaned.firstOrNull()
    }

    private fun clean(raw: String): String? {
        var value = raw.trim().lowercase(Locale.US)
        value = value.replace(Regex("[^a-z0-9&+# -]"), " ")
        value = value.replace(Regex("\\s+"), " ").trim()
        value = value.removeSuffix(" music").trim()
        if (value.isBlank() || value in junk) return null
        if (value.matches(Regex("^(19|20)\\d{2}s?$"))) return null
        if (value.matches(Regex("^\\d{2}s$"))) return null
        if (value.length > 30) return null

        aliases[value]?.let { return it }
        return value.split(' ', '-', '_').joinToString(" ") { word ->
            word.replaceFirstChar { char ->
                if (char.isLowerCase()) char.titlecase(Locale.US) else char.toString()
            }
        }.replace("R&b", "R&B")
    }

    private val canonicalGenres = setOf(
        "Pop", "Rock", "Hip-Hop", "R&B", "Jazz", "Classical", "Country", "Metal", "Punk",
        "Soul", "Funk", "Reggae", "Latin", "Electronic", "Dance", "Indie", "Indie Rock",
        "Alternative", "Alternative Rock", "Blues", "Folk", "K-Pop", "J-Pop", "Lo-Fi", "House",
        "Techno", "Trap", "Drill", "Afrobeats", "Amapiano", "Dangdut", "Gospel", "Disco", "Ska",
        "Grunge", "Emo", "Ambient", "Soundtrack", "Anime", "Reggaeton", "Drum & Bass",
    )
}
