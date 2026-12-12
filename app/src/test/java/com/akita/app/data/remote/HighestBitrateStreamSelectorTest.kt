package com.akita.app.data.remote

import org.junit.Assert.assertSame
import org.junit.Assert.assertNull
import org.junit.Test

class HighestBitrateStreamSelectorTest {

    @Test
    fun `selects the highest bitrate even when another format is preferred`() {
        val lowerM4a = Candidate(bitrate = 128_000, mimeType = "audio/mp4")
        val higherWebm = Candidate(bitrate = 256_000, mimeType = "audio/webm")

        val selected = selectHighestBitrateStream(
            streams = listOf(lowerM4a, higherWebm),
            bitrate = Candidate::bitrate,
            isM4a = { it.mimeType == "audio/mp4" },
            isWebm = { it.mimeType == "audio/webm" },
        )

        assertSame(higherWebm, selected)
    }

    @Test
    fun `prefers m4a when top bitrate tiers tie`() {
        val webm = Candidate(bitrate = 256_000, mimeType = "audio/webm")
        val m4a = Candidate(bitrate = 256_000, mimeType = "audio/mp4")

        val selected = selectHighestBitrateStream(
            streams = listOf(webm, m4a),
            bitrate = Candidate::bitrate,
            isM4a = { it.mimeType == "audio/mp4" },
            isWebm = { it.mimeType == "audio/webm" },
        )

        assertSame(m4a, selected)
    }

    @Test
    fun `returns null when no streams are available`() {
        val selected = selectHighestBitrateStream(
            streams = emptyList<Candidate>(),
            bitrate = Candidate::bitrate,
            isM4a = { it.mimeType == "audio/mp4" },
            isWebm = { it.mimeType == "audio/webm" },
        )

        assertNull(selected)
    }

    private data class Candidate(val bitrate: Int, val mimeType: String)
}
