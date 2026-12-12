package com.akita.app.data.repository

import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.BackupRepository
import com.akita.app.domain.repository.BackupSummary
import com.akita.app.domain.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class BackupPayload(
    val format: String = "akita-backup",
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val likedSongs: List<Song> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
)

@Serializable
private data class BackupPlaylist(
    val name: String,
    val coverUri: String? = null,
    val songs: List<Song> = emptyList(),
)

@Singleton
class BackupRepositoryImpl @Inject constructor(
    private val libraryRepository: LibraryRepository,
) : BackupRepository {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val liked = libraryRepository.observeLikedSongs().first()
        val playlists = libraryRepository.observePlaylists().first()
        val payload = BackupPayload(
            likedSongs = liked,
            playlists = playlists.map { playlist ->
                BackupPlaylist(
                    name = playlist.name,
                    coverUri = playlist.coverUri,
                    songs = libraryRepository.getPlaylistSongs(playlist.id),
                )
            },
        )
        json.encodeToString(BackupPayload.serializer(), payload)
    }

    override suspend fun importJson(json: String): BackupSummary = withContext(Dispatchers.IO) {
        val payload = this@BackupRepositoryImpl.json.decodeFromString(
            BackupPayload.serializer(),
            json,
        )
        require(payload.format == "akita-backup") { "This file is not an Akitafy backup." }

        payload.likedSongs.forEach { song ->
            libraryRepository.setLiked(song, true)
        }
        payload.playlists.forEach { playlist ->
            val id = libraryRepository.createPlaylist(playlist.name, playlist.coverUri)
            libraryRepository.addSongsToPlaylist(id, playlist.songs)
        }
        BackupSummary(playlists = payload.playlists.size, likedSongs = payload.likedSongs.size)
    }
}
