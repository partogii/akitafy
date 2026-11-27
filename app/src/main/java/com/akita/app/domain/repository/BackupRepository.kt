package com.akita.app.domain.repository

data class BackupSummary(
    val playlists: Int,
    val likedSongs: Int,
)

/**
 * Library backup as a plain JSON document, suitable for SAF "save as" / "open" flows.
 * Audio files and downloads are not included.
 */
interface BackupRepository {
    suspend fun exportJson(): String
    suspend fun importJson(json: String): BackupSummary
}
