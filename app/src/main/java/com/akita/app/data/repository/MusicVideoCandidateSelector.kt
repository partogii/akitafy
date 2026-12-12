package com.akita.app.data.repository

import com.akita.app.domain.model.Song
import com.akita.app.domain.util.TitleCleaner
import java.util.Locale
import kotlin.math.abs

internal fun selectMusicVideoCandidate(song: Song, candidates: List<Song>): Song? {
    val songTitle = normalize(TitleCleaner.cleanTitle(song.title))
    val songArtist = TitleCleaner.cleanArtist(song.artist)
    if (songTitle.isBlank()) return null
    val artistIsUnknown = normalize(songArtist) in UNKNOWN_ARTIST_NAMES

    return candidates.asSequence()
        .filter { it.id.isNotBlank() && it.id != song.id && !it.isLive }
        .filterNot { it.artist.trim().endsWith(" - Topic", ignoreCase = true) }
        .mapNotNull { candidate ->
            val durationDeltaMs = if (song.durationMs > 0L && candidate.durationMs > 0L) {
                candidate.durationMs - song.durationMs
            } else {
                null
            }
            if (durationDeltaMs != null && durationDeltaMs !in -15_000L..90_000L) {
                return@mapNotNull null
            }

            val cleanedVideoTitle = stripTrailingVideoMarker(candidate.title)
            val (candidateTitleRaw, candidateTitleClean) =
                TitleCleaner.splitArtistTitle(cleanedVideoTitle, candidate.artist)
            val candidateTitle = normalize(TitleCleaner.cleanTitle(candidateTitleClean))
            val fullTitleWithoutArtist = stripSongArtist(
                normalize(TitleCleaner.cleanTitle(cleanedVideoTitle)),
                songArtist,
            )
            val titleArtist = TitleCleaner.cleanArtist(candidateTitleRaw)
            val channelArtist = TitleCleaner.cleanArtist(candidate.artist)
            val hasExactTitleMatch = songTitle == candidateTitle || songTitle == fullTitleWithoutArtist
            val hasArtistMatch = artistIsUnknown ||
                containsArtistPhrase(titleArtist, songArtist) ||
                containsArtistPhrase(channelArtist, songArtist)
            if (!hasExactTitleMatch || !hasArtistMatch) return@mapNotNull null

            val officialMusicVideo = OFFICIAL_MUSIC_VIDEO.containsMatchIn(candidate.title)
            val officialVideo = OFFICIAL_VIDEO.containsMatchIn(candidate.title)
            val hasMvMarker = MUSIC_VIDEO_MARKER.containsMatchIn(candidate.title)
            val videoTitleScore = when {
                officialMusicVideo -> 120
                officialVideo -> 100
                hasMvMarker -> 80
                else -> 0
            }
            val durationScore = when {
                durationDeltaMs == null -> 25
                abs(durationDeltaMs) <= 15_000L -> 50
                else -> 35
            }
            val titlePenalty = titlePenalty(normalize(candidate.title))
            val score = videoTitleScore +
                durationScore +
                30 +
                15 -
                titlePenalty

            if (score < MIN_CANDIDATE_SCORE) return@mapNotNull null
            RankedCandidate(candidate, score, durationDeltaMs?.let { abs(it) } ?: Long.MAX_VALUE)
        }
        .sortedWith(compareByDescending<RankedCandidate> { it.score }.thenBy { it.durationDeltaMs })
        .firstOrNull()
        ?.song
}

private fun containsArtistPhrase(candidateArtist: String, songArtist: String): Boolean {
    val candidateCredits = artistCredits(candidateArtist)
    val songCredits = artistCredits(songArtist)
    return songCredits.any { songCredit ->
        candidateCredits.any { candidateCredit ->
            candidateCredit == songCredit ||
                candidateCredit.startsWith("$songCredit ") ||
                songCredit.startsWith("$candidateCredit ")
        }
    }
}

private fun artistCredits(value: String): List<String> = value
    .split(ARTIST_CREDIT_SEPARATOR)
    .map { normalize(TitleCleaner.cleanArtist(it)) }
    .filter { it.length >= MIN_ARTIST_CREDIT_LENGTH }

private fun titlePenalty(title: String): Int {
    val penalties = listOf(
        "official audio" to 110,
        "lyric video" to 110,
        "lyrics" to 100,
        "visualizer" to 110,
        "audio" to 90,
        "topic" to 100,
    )
    return penalties.sumOf { (term, penalty) ->
        if (" $title ".contains(" $term ")) penalty else 0
    }.coerceAtMost(140)
}

private fun stripTrailingVideoMarker(value: String): String {
    var title = value.trim()
    while (true) {
        val withoutQuality = TRAILING_VIDEO_QUALITY.replace(title, "").trimEnd()
        val withoutMarker = TRAILING_VIDEO_MARKER.replace(withoutQuality, "").trimEnd(' ', '-', '|', ':', '–', '—')
        if (withoutMarker == title) return title
        title = withoutMarker
    }
}

private fun stripSongArtist(title: String, songArtist: String): String {
    val credits = artistCredits(songArtist).sortedByDescending(String::length)
    return credits.firstNotNullOfOrNull { artist ->
        when {
            title.startsWith("$artist ") -> title.removePrefix("$artist ").trim()
            title.endsWith(" $artist") -> title.removeSuffix(" $artist").trim()
            else -> null
        }
    } ?: title
}

private fun normalize(value: String): String =
    value.lowercase(Locale.ROOT)
        .replace(Regex("['’]"), "")
        .replace(NON_WORD, " ")
        .replace(Regex("\\s+"), " ")
        .trim()

private data class RankedCandidate(
    val song: Song,
    val score: Int,
    val durationDeltaMs: Long,
)

private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")
private val ARTIST_CREDIT_SEPARATOR = Regex(
    """\s*(?:,|&|\+|\s+x\s+|\s+(?:feat(?:uring)?\.?|ft\.?|with)\s+)\s*""",
    RegexOption.IGNORE_CASE,
)
private val OFFICIAL_MUSIC_VIDEO = Regex("\\bofficial\\s+music\\s+video\\b", RegexOption.IGNORE_CASE)
private val OFFICIAL_VIDEO = Regex("\\bofficial\\s+video\\b", RegexOption.IGNORE_CASE)
private val MUSIC_VIDEO_MARKER = Regex("\\b(?:mv|m\\s*/\\s*v)\\b", RegexOption.IGNORE_CASE)
private val TRAILING_VIDEO_QUALITY = Regex(
    """\s*(?:\(\s*)?(?:hd|4k|8k|1080p|720p)(?:\s*\))?\s*$""",
    RegexOption.IGNORE_CASE,
)
private val TRAILING_VIDEO_MARKER = Regex(
    """[\s\-|:–—]*[\(\[\{]?\s*(?:official\s+)?(?:(?:music\s+)?video|mv|m\s*/\s*v)\s*[\)\]\}]*\s*$""",
    RegexOption.IGNORE_CASE,
)

private const val MIN_CANDIDATE_SCORE = 100
private const val MIN_ARTIST_CREDIT_LENGTH = 2
private val UNKNOWN_ARTIST_NAMES = setOf("", "unknown", "unknown artist", "various artists")
