package com.akita.app.domain.repository

import com.akita.app.domain.model.GenreSection
import kotlinx.coroutines.flow.Flow

interface GenreRepository {
    fun observeSections(): Flow<List<GenreSection>>
    suspend fun refresh()
    suspend fun refreshIfStale()
}
