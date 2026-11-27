package com.akita.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeLinkTest {

    @Test
    fun `parses watch links`() {
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubeLink.parseVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
        )
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubeLink.parseVideoId("https://youtube.com/watch?v=dQw4w9WgXcQ&t=30s"),
        )
    }

    @Test
    fun `parses short and music links`() {
        assertEquals("dQw4w9WgXcQ", YouTubeLink.parseVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubeLink.parseVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ"),
        )
    }

    @Test
    fun `parses shorts and live links`() {
        assertEquals("dQw4w9WgXcQ", YouTubeLink.parseVideoId("https://youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTubeLink.parseVideoId("https://youtube.com/live/dQw4w9WgXcQ"))
    }

    @Test
    fun `accepts bare ids`() {
        assertEquals("dQw4w9WgXcQ", YouTubeLink.parseVideoId("dQw4w9WgXcQ"))
    }

    @Test
    fun `rejects garbage`() {
        assertNull(YouTubeLink.parseVideoId(null))
        assertNull(YouTubeLink.parseVideoId(""))
        assertNull(YouTubeLink.parseVideoId("https://example.com/watch?v=short"))
    }
}
