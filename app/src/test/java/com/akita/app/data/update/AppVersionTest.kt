package com.akita.app.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    @Test
    fun parsesReleaseTagsAndDebugVersionNames() {
        assertEquals(AppVersion(1, 0, 1), AppVersion.parse("v1.0.1"))
        assertEquals(AppVersion(1, 0, 0), AppVersion.parse("1.0.0-debug"))
        assertEquals(AppVersion(1, 1, 0), AppVersion.parse("1.1"))
    }

    @Test
    fun prefersVersionInReleaseNameWhenTagIsInconsistent() {
        assertEquals("1.0.0", releaseVersionLabel("Akitafy v1.0.0", "1.1"))
        assertEquals("2.0.1", releaseVersionLabel("", "v2.0.1"))
    }

    @Test
    fun comparesVersionsNumerically() {
        val latest = AppVersion.parse("1.10.0")!!
        val current = AppVersion.parse("1.9.9")!!

        assertTrue(latest > current)
    }

    @Test
    fun rejectsMalformedVersion() {
        assertNull(AppVersion.parse("latest"))
    }
}
