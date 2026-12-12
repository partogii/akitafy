package com.akita.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySearchPatternTest {

    @Test
    fun wrapsPlainQueryInWildcards() {
        assertEquals("%burns%", likePattern("burns"))
    }

    @Test
    fun trimsOuterWhitespace() {
        assertEquals("%burns%", likePattern("  burns  "))
    }

    @Test
    fun escapesPercentAndUnderscore() {
        assertEquals("%100\\% pure\\_mix%", likePattern("100% pure_mix"))
    }

    @Test
    fun escapesBackslashes() {
        assertEquals("%a\\\\b%", likePattern("a\\b"))
    }
}
