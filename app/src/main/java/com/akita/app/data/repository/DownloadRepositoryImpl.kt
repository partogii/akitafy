package com.akita.app.data.repository

import android.content.Context
import androidx.core.net.toUri
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.akita.app.core.userMessage
import com.akita.app.data.download.DownloadFiles
import com.akita.app.data.download.DownloadWorker
import com.akita.app.data.local.DownloadDao
import com.akita.app.data.local.SongDao
import com.akita.app.data.local.entity.DownloadEntity
import com.akita.app.data.local.toDomain
import com.akita.app.data.local.toEntity
import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.DownloadItem
import com.akita.app.domain.model.DownloadStatus
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.DownloadRepository
import com.akita.app.domain.repository.MusicRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadDao: DownloadDao,
    private val songDao: SongDao,
    private val musicRepository: MusicRepository,
    private val workManager: WorkManager,
) : DownloadRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeDownloads(): Flow<List<DownloadItem>> =
        downloadDao.observeAllWithSongs().map { rows -> rows.map { it.toDomain() } }

    override fun observeCompleted(): Flow<List<DownloadItem>> =
        downloadDao.observeCompleted().map { rows -> rows.map { it.toDomain() } }

    override fun observeDownload(songId: String): Flow<DownloadItem?> =
        combine(
            downloadDao.observe(songId),
            songDao.observeById(songId),
        ) { download, song ->
            download?.toDomain(song)
        }

    override fun observeTotalBytes(): Flow<Long> = downloadDao.observeTotalBytes()

    override suspend fun download(song: Song) = withContext(Dispatchers.IO) {
        val existing = downloadDao.get(song.id)
        if (existing?.status == DownloadStatus.COMPLETED &&
            DownloadFiles.audioFile(context, song.id) != null
        ) {
            return@withContext
        }
        songDao.upsert(song.toEntity())
        downloadDao.upsert(
            DownloadEntity(
                songId = song.id,
                status = DownloadStatus.QUEUED,
                progress = 0,
                quality = AudioQuality.HIGH,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                customCoverPath = existing?.customCoverPath,
            ),
        )
        enqueue(song)
    }

    override suspend fun downloadAll(songs: List<Song>) {
        songs.forEach { song -> download(song) }
    }

    override suspend fun pause(songId: String) = withContext(Dispatchers.IO) {
        workManager.cancelUniqueWork(DownloadWorker.uniqueName(songId))
        downloadDao.setStatus(songId, DownloadStatus.PAUSED, null)
    }

    override suspend fun resume(songId: String) = withContext(Dispatchers.IO) {
        val song = songDao.getById(songId)?.toDomain() ?: return@withContext
        downloadDao.setStatus(songId, DownloadStatus.QUEUED, null)
        enqueue(song)
    }

    override suspend fun retry(songId: String) = resume(songId)

    override suspend fun cancel(songId: String) = withContext(Dispatchers.IO) {
        workManager.cancelUniqueWork(DownloadWorker.uniqueName(songId))
        val entity = downloadDao.get(songId)
        listOfNotNull(
            entity?.audioPath,
            entity?.coverPath,
            entity?.customCoverPath,
            entity?.lyricsPath,
        ).forEach { path -> runCatching { File(path).delete() } }
        DownloadFiles.deleteAll(context, songId)
        downloadDao.delete(songId)
    }

    override suspend fun remove(songId: String) = cancel(songId)

    override suspend fun setCustomCover(songId: String, uri: String?) = withContext(Dispatchers.IO) {
        val entity = downloadDao.get(songId) ?: return@withContext
        val custom = uri?.let { DownloadFiles.copyUserCover(context, it.toUri(), songId) }
        if (custom == null) {
            DownloadFiles.customCoverFile(context, songId).delete()
        }
        downloadDao.upsert(entity.copy(customCoverPath = custom?.absolutePath))
    }

    override suspend fun localAudioPath(songId: String): String? = withContext(Dispatchers.IO) {
        val entity = downloadDao.get(songId) ?: return@withContext null
        if (entity.status != DownloadStatus.COMPLETED) return@withContext null
        val fromEntity = entity.audioPath?.let(::File)?.takeIf { it.isFile && it.length() > 0 }
        (fromEntity ?: DownloadFiles.audioFile(context, songId))?.absolutePath
    }

    override suspend fun defaultQuality(): AudioQuality = AudioQuality.HIGH

    private suspend fun enqueue(song: Song) {
        val stream = try {
            musicRepository.resolveDownloadStream(song.id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = error.userMessage()
            val failed = downloadDao.get(song.id)?.copy(
                status = DownloadStatus.FAILED,
                progress = 0,
                bytes = 0L,
                audioPath = null,
                error = message,
                completedAt = null,
            ) ?: DownloadEntity(
                songId = song.id,
                status = DownloadStatus.FAILED,
                quality = AudioQuality.HIGH,
                error = message,
            )
            downloadDao.upsert(failed)
            return
        }
        val data = Data.Builder()
            .putString(DownloadWorker.KEY_SONG, json.encodeToString(Song.serializer(), song))
            .putString(DownloadWorker.KEY_QUALITY, AudioQuality.HIGH.name)
            .putString(DownloadWorker.KEY_URL, stream.url)
            .putString(DownloadWorker.KEY_MIME_TYPE, stream.mimeType)
            .putLong(DownloadWorker.KEY_CONTENT_LENGTH, stream.contentLength ?: -1L)
            .build()
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(data)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag(DOWNLOAD_TAG)
            .build()
        workManager.enqueueUniqueWork(
            DownloadWorker.uniqueName(song.id),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    companion object {
        const val DOWNLOAD_TAG = "akita-downloads"
    }
}
