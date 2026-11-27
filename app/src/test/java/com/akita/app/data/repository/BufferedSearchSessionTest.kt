package com.akita.app.data.repository

import com.akita.app.domain.model.SearchPage
import com.akita.app.domain.source.SearchSession
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BufferedSearchSessionTest {

    @Test
    fun `serves the buffered first page before the delegate`() = runTest {
        val delegate = FakeSession(listOf(page("second"), page("third")))
        val session = BufferedSearchSession(page("first", hasMore = true), delegate)

        assertEquals("first", session.loadMore().continuation)
        assertEquals("second", session.loadMore().continuation)
        assertEquals("third", session.loadMore().continuation)
    }

    @Test
    fun `reports more while either source still has pages`() = runTest {
        val delegate = FakeSession(listOf(page("second")))
        val session = BufferedSearchSession(page("first", hasMore = true), delegate)
        assertTrue(session.hasMore)

        session.loadMore()
        assertTrue(session.hasMore)

        session.loadMore()
        assertFalse(session.hasMore)
    }

    @Test
    fun `stays empty when the buffered page is the last one`() = runTest {
        val session = BufferedSearchSession(page("only", hasMore = false), FakeSession(emptyList()))
        assertFalse(session.hasMore)
        assertEquals("only", session.loadMore().continuation)
        assertFalse(session.hasMore)
    }

    private fun page(label: String, hasMore: Boolean = true) = SearchPage(
        hasMore = hasMore,
        continuation = label,
    )

    private class FakeSession(private val pages: List<SearchPage>) : SearchSession {
        private var next = 0

        override val hasMore: Boolean
            get() = next < pages.size

        override suspend fun loadMore(): SearchPage {
            if (next >= pages.size) return SearchPage()
            return pages[next++]
        }
    }
}
