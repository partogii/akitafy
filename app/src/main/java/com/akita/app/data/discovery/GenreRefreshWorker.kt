package com.akita.app.data.discovery

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.akita.app.domain.repository.GenreRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class GenreRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val genreRepository: GenreRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return runCatching { genreRepository.refreshIfStale() }
            .fold(
                onSuccess = { Result.success() },
                onFailure = { if (runAttemptCount < 3) Result.retry() else Result.failure() },
            )
    }

    companion object {
        const val UNIQUE_NAME = "akita-genre-refresh"
    }
}
