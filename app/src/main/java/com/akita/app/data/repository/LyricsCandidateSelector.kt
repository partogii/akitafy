package com.akita.app.data.repository

import com.akita.app.domain.model.Song
import com.akita.app.domain.util.TitleCleaner

internal object LyricsCandidateSelector {
    fun score(
        song: Song,
        candidateTitle: String,
        candidateArtist: String,
        candidateDurationMs: Long?,
        hasSyncedLyrics: Boolean,
    ): Int? {
        val (artist, title) = TitleCleaner.splitArtistTitle(song.title, song.artist)
        val wantedTitle = TitleCleaner.normalized(TitleCleaner.cleanTitle(title))
        val foundTitle = TitleCleaner.normalized(TitleCleaner.cleanTitle(candidateTitle))
        if (wantedTitle.isBlank() || wantedTitle != foundTitle) return null

        val wantedArtist = TitleCleaner.normalized(TitleCleaner.cleanArtist(artist))
        val foundArtist = TitleCleaner.normalized(TitleCleaner.cleanArtist(candidateArtist))
        if (wantedArtist.isNotBlank()) {
            if (foundArtist.isBlank() || !containsArtist(foundArtist, wantedArtist)) return null
        } else if (song.durationMs <= 0L || candidateDurationMs == null ||
            kotlin.math.abs(candidateDurationMs - song.durationMs) > 3_000L
        ) {
            return null
        }

        if (candidateDurationMs != null && song.durationMs > 0L &&
            kotlin.math.abs(candidateDurationMs - song.durationMs) > 10_000L
        ) {
            return null
        }

        var score = 60
        if (wantedArtist.isNotBlank()) {
            score += if (foundArtist == wantedArtist) 25 else 15
        }
        candidateDurationMs?.let { duration ->
            if (song.durationMs > 0L) {
                val delta = kotlin.math.abs(duration - song.durationMs)
                if (delta < 3_000L) score += 20
                else if (delta < 10_000L) score += 8
            }
        }
        if (hasSyncedLyrics) score += 5
        return score
    }

    fun cleanLyrics(text: String?): String? {
        val creditLine = Regex(
            """(?i)^(?:produced by\b|producer(?:s)?(?:\s*:|\s+-|\s+).*|written by\b|writer(?:s)?(?:\s*:|\s+).*|composed by\b|composer(?:s)?(?:\s*:|\s+).*|credits?\s*:|copyright\b|[℗©]).*""",
        )
        val cleaned = text.orEmpty()
            .lineSequence()
            .filter { rawLine ->
                val content = rawLine
                    .replace(Regex("""\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?]"""), "")
                    .replace(
                        Regex("""\[(?:ar|ti|al|by|re|ve|length|offset|kana|lang):[^\]]*]""", RegexOption.IGNORE_CASE),
                        "",
                    )
                    .trim()
                content.isNotBlank() && content != "♪" &&
                    content.any(Char::isLetterOrDigit) && !creditLine.matches(content)
            }
            .joinToString("\n")
            .trim()
        return cleaned.takeIf { it.isNotBlank() }
    }

    fun hasUsableLyrics(text: String?): Boolean =
        cleanLyrics(text) != null

    fun matches(
        song: Song,
        candidateTitle: String?,
        candidateArtist: String?,
    ): Boolean {
        if (candidateTitle.isNullOrBlank() || candidateArtist.isNullOrBlank()) return false
        return score(
            song = song,
            candidateTitle = candidateTitle,
            candidateArtist = candidateArtist,
            candidateDurationMs = null,
            hasSyncedLyrics = false,
        ) != null
    }

    private fun containsArtist(found: String, wanted: String): Boolean =
        " $found ".contains(" $wanted ")
}
