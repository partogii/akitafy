package com.akita.app.data.repository

import com.akita.app.domain.model.Song
import com.akita.app.domain.util.TitleCleaner
import java.util.Locale
import kotlin.math.abs

internal fun selectMusicVideoCandidate(song: Song, candidates: List<Song>): Song? {
    if (song.durationMs <= 0L) return null

    val songTitle = normalize(TitleCleaner.cleanTitle(song.title))
    val songArtist = normalize(TitleCleaner.cleanArtist(song.artist))
    if (songTitle.isBlank() || songArtist.isBlank()) return null

    return candidates.asSequence()
        .filter { it.id.isNotBlank() && it.id != song.id && !it.isLive }
        .filterNot { it.artist.trim().endsWith(" - Topic", ignoreCase = true) }
        .mapNotNull { candidate ->
            val durationDeltaMs = candidate.durationMs - song.durationMs
            if (durationDeltaMs !in -15_000L..60_000L) return@mapNotNull null

            val (candidateTitleRaw, candidateTitleClean) =
                TitleCleaner.splitArtistTitle(candidate.title, candidate.artist)
            val candidateTitle = normalize(TitleCleaner.cleanTitle(candidateTitleClean))
            val titleArtist = normalize(TitleCleaner.cleanArtist(candidateTitleRaw))
            val channelArtist = normalize(TitleCleaner.cleanArtist(candidate.artist))
            val hasExactTitleMatch = candidateTitle == songTitle
            val hasArtistMatch = containsArtistPhrase(titleArtist, songArtist) ||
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
            val durationScore = if (abs(durationDeltaMs) <= 15_000L) 50 else 35
            val titlePenalty = titlePenalty(normalize(candidate.title))
            val score = videoTitleScore +
                durationScore +
                30 +
                15 -
                titlePenalty

            if (score < MIN_CANDIDATE_SCORE) return@mapNotNull null
            RankedCandidate(candidate, score, abs(durationDeltaMs))
        }
        .sortedWith(compareByDescending<RankedCandidate> { it.score }.thenBy { it.durationDeltaMs })
        .firstOrNull()
        ?.song
}

private fun containsArtistPhrase(candidateArtist: String, songArtist: String): Boolean =
    candidateArtist == songArtist ||
        candidateArtist.startsWith("$songArtist feat ") ||
        candidateArtist.startsWith("$songArtist featuring ") ||
        candidateArtist.startsWith("$songArtist ft ")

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
private val OFFICIAL_MUSIC_VIDEO = Regex("\\bofficial\\s+music\\s+video\\b", RegexOption.IGNORE_CASE)
private val OFFICIAL_VIDEO = Regex("\\bofficial\\s+video\\b", RegexOption.IGNORE_CASE)
private val MUSIC_VIDEO_MARKER = Regex("\\b(?:mv|m\\s*/\\s*v)\\b", RegexOption.IGNORE_CASE)

private const val MIN_CANDIDATE_SCORE = 100
