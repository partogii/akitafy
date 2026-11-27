package com.akita.app.domain.util

/**
 * YouTube titles are full of promo noise. Lyrics databases want "Song Name" + "Artist".
 * These helpers keep that translation in one testable place.
 */
object TitleCleaner {

    private val bracketed = Regex("""[\(\[\{]([^\)\]\}]*)[\)\]\}]""")

    private val noiseKeywords = listOf(
        "official", "video", "audio", "lyric", "lyrics", "letra", "hd", "hq", "4k", "8k",
        "mv", "m/v", "music video", "visualizer", "visualiser", "remaster", "remastered",
        "explicit", "clean version", "color coded", "colour coded", "sub español", "subtitulado",
        "clip officiel", "videoclip", "full song", "full video", "performance video",
        "live performance", "official audio", "official video", "official music video",
    )

    private val trailingFeat = Regex(
        """\s*[\(\[]?\s*(?:feat\.?|ft\.?|featuring)\s+[^\)\]\}]+[\)\]\}]?\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val separators = Regex("""\s*[-–—|]+\s*$""")

    private val qualitySuffix = Regex(
        """\s*[\(\[]?(?:\d{3,4}\s*[pP]|[Hh][Dd]|[Hh][Qq]|4[Kk]|8[Kk])[\)\]]?\s*$""",
    )

    /** Removes promo brackets, quality tags and trailing separators. */
    fun cleanTitle(raw: String, keepFeatured: Boolean = false): String {
        if (raw.isBlank()) return raw
        var title = raw
        title = bracketed.replace(title) { match ->
            val inner = match.groupValues[1]
            if (isNoise(inner)) "" else match.value
        }
        if (!keepFeatured) title = trailingFeat.replace(title, "")
        title = qualitySuffix.replace(title, "")
        title = title.replace(separators, "")
        title = title.replace(Regex("""\s{2,}"""), " ")
        return title.trim().trim('"', '\'', '.', ',', ';', ':')
            .ifBlank { raw.trim() }
    }

    /** Strips a trailing "(ft. ...)" / "[feat. ...]" credit from a title. */
    fun stripFeatured(raw: String): String = trailingFeat.replace(raw, "").trim().ifBlank { raw.trim() }

    /** Extracts the featured artist credit from a title, if present. */
    fun extractFeatured(raw: String): String? {
        val match = Regex(
            """(?:feat\.?|ft\.?|featuring)\s+([^\)\]\}]+)""",
            RegexOption.IGNORE_CASE,
        ).find(raw) ?: return null
        return match.groupValues[1].trim().trim(')', ']', '}')
            .ifBlank { null }
    }

    /** Removes "(feat. X)" style artist credits from a channel name. */
    fun cleanArtist(raw: String): String {
        var artist = raw
        artist = artist.replace(Regex("""\s*[-–—]\s*Topic$""", RegexOption.IGNORE_CASE), "")
        artist = artist.replace(Regex("""\s*VEVO$""", RegexOption.IGNORE_CASE), "")
        artist = trailingFeat.replace(artist, "")
        artist = artist.replace(Regex("""\s+Official$""", RegexOption.IGNORE_CASE), "")
        return artist.trim().ifBlank { raw.trim() }
    }

    /**
     * Splits "Artist - Song" uploads (very common on YouTube) into a better artist/title pair.
     * Falls back to the raw values when the pattern is absent.
     */
    fun splitArtistTitle(title: String, channelName: String): Pair<String, String> {
        val candidates = listOf(" - ", " – ", " — ", " | ")
        for (separator in candidates) {
            val index = title.indexOf(separator)
            if (index <= 0) continue
            val left = title.substring(0, index).trim()
            val right = title.substring(index + separator.length).trim()
            if (left.length < 2 || right.length < 2) continue
            if (left.length > 60 || right.length > 120) continue
            val channel = cleanArtist(channelName)
            // Only trust the split when the left side plausibly names the channel.
            val leftLooksLikeArtist = channel.isBlank() ||
                normalized(left).contains(normalized(channel).take(8)) ||
                normalized(channel).contains(normalized(left).take(8)) ||
                looksLikeArtistName(left)
            if (leftLooksLikeArtist) {
                return cleanArtist(left) to cleanTitle(right)
            }
        }
        return cleanArtist(channelName) to cleanTitle(title)
    }

    fun normalized(value: String): String = value
        .lowercase()
        .replace(Regex("['’]"), "")
        .replace(Regex("""[^\p{L}\p{N} ]"""), " ")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()

    private fun looksLikeArtistName(value: String): Boolean {
        val words = value.trim().split(Regex("""\s+"""))
        if (words.size > 5) return false
        val promoWords = listOf("official", "video", "audio", "lyrics", "remix", "cover", "live")
        return words.none { word -> promoWords.any { it.equals(word, ignoreCase = true) } }
    }

    private fun isNoise(inner: String): Boolean {
        val lower = inner.lowercase().trim()
        if (lower.isBlank()) return true
        if (noiseKeywords.any { lower.contains(it) }) return true
        if (lower.matches(Regex("""\d{3,4}\s*[pP]"""))) return true
        return false
    }
}
