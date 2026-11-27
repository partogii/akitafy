package com.akita.app.domain.util

import com.akita.app.domain.model.LyricLine

/**
 * Parser for LRC lyrics. Deliberately dependency-free so it can be unit-tested.
 *
 * Supports `[mm:ss]`, `[mm:ss.xx]`, `[mm:ss.xxx]`, multiple timestamps per line,
 * `[offset:...]` metadata and ignores other metadata tags. Text with no timing tags is
 * returned as an empty list (the caller treats it as plain lyrics).
 */
object LrcParser {

    private val timeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val offsetTag = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)

    fun parse(lrc: String?): List<LyricLine> {
        if (lrc.isNullOrBlank()) return emptyList()
        val parsed = ArrayList<LyricLine>()
        lrc.lineSequence().forEach { rawLine ->
            val matches = timeTag.findAll(rawLine).toList()
            if (matches.isEmpty()) return@forEach
            val text = rawLine.substring(matches.last().range.last + 1).trim()
            val lineTime = parseTimestamp(matches)
            // A line may have several timestamps (repeated chorus). Keep each occurrence.
            matches.forEachIndexed { index, _ ->
                val time = parseSingle(matches, index)
                parsed += LyricLine(timeMs = time ?: lineTime ?: 0L, text = text)
            }
        }
        return parsed
            .filter { it.timeMs >= 0L }
            .sortedBy { it.timeMs }
    }

    fun parseOffset(lrc: String?): Long {
        if (lrc.isNullOrBlank()) return 0L
        val value = offsetTag.find(lrc)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return 0L
        return value.coerceIn(-60_000L, 60_000L)
    }

    /** Applies a user offset (positive = lyrics appear later). */
    fun applyOffset(lines: List<LyricLine>, offsetMs: Long): List<LyricLine> {
        if (offsetMs == 0L) return lines
        return lines
            .map { it.copy(timeMs = (it.timeMs + offsetMs).coerceAtLeast(0L)) }
            .sortedBy { it.timeMs }
    }

    /** Serialises timings back to LRC so cached lyrics survive in the same format LRCLIB sends. */
    fun format(lines: List<LyricLine>): String = lines.joinToString("\n") { line ->
        val totalSeconds = line.timeMs / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val centis = (line.timeMs % 1000) / 10
        "[%02d:%02d.%02d]%s".format(minutes, seconds, centis, line.text)
    }

    /** Index of the line active at [positionMs], or -1 before the first line. */
    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) / 2
            if (lines[mid].timeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    private fun parseTimestamp(matches: List<MatchResult>): Long? = parseSingle(matches, 0)

    private fun parseSingle(matches: List<MatchResult>, index: Int): Long? {
        val match = matches.getOrNull(index) ?: return null
        val (min, sec, fraction) = match.destructured
        val minutes = min.toLongOrNull() ?: return null
        val seconds = sec.toLongOrNull() ?: return null
        val millis = when {
            fraction.isNullOrEmpty() -> 0L
            else -> fraction.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        }
        return (minutes * 60 + seconds) * 1000 + millis
    }
}
