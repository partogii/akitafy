package com.akita.app.data.repository

import com.akita.app.domain.model.SearchPage
import com.akita.app.domain.source.SearchSession

/**
 * A [SearchSession] whose first page was already loaded, either eagerly (so a failing primary
 * source can be detected and replaced by the Data API) or by a fallback source.
 */
internal class BufferedSearchSession(
    private val firstPage: SearchPage,
    private val delegate: SearchSession,
) : SearchSession {

    private var firstConsumed = false

    override val hasMore: Boolean
        get() = if (!firstConsumed) firstPage.hasMore || delegate.hasMore else delegate.hasMore

    override suspend fun loadMore(): SearchPage {
        if (!firstConsumed) {
            firstConsumed = true
            return firstPage
        }
        return delegate.loadMore()
    }
}
