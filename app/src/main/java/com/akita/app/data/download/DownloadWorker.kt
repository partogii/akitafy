package com.akita.app.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.akita.app.core.AkitaException
import com.akita.app.core.userMessage
import com.akita.app.data.local.DownloadDao
import com.akita.app.data.local.SongDao
import com.akita.app.data.local.entity.DownloadEntity
import com.akita.app.data.local.toEntity
import com.akita.app.data.remote.OkHttpDownloader
import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.DownloadStatus
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.LyricsRepository
import com.akita.app.domain.repository.MusicRepository
import com.akita.app.domain.util.LrcParser
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val downloadDao: DownloadDao,
    private val songDao: SongDao,
    private val musicRepository: MusicRepository,
    private val lyricsRepository: LyricsRepository,
    private val client: OkHttpClient,
) : CoroutineWorker(context, params) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override suspend fun doWork(): Result {
        val payload = inputData.getString(KEY_SONG) ?: return Result.failure()
        val song = runCatching { Json.decodeFromString(Song.serializer(), payload) }.getOrNull()
            ?: return Result.failure()
        val quality = AudioQuality.fromName(inputData.getString(KEY_QUALITY))

        songDao.upsert(song.toEntity())
        val existing = downloadDao.get(song.id)
        downloadDao.setStatus(song.id, DownloadStatus.DOWNLOADING, null)

        val notificationId = song.id.hashCode()
        createNotificationChannel()
        val initialNotification = buildNotification(song, 0, "Downloading... 0%")
        setForeground(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ForegroundInfo(
                    notificationId,
                    initialNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                ForegroundInfo(notificationId, initialNotification)
            },
        )

        var file: File? = null
        return try {
            // Always take the best audio-only format, preferring m4a over webm. The file is named
            // by song id so DownloadFiles and playback can find it again without a DB round trip.
            val stream = musicRepository.resolveDownloadStream(song.id)
            val extension = DownloadFiles.extensionFor(stream.mimeType)
            val target = File(DownloadFiles.downloadsDir(applicationContext), "${song.id}.$extension")
            if (target.exists()) target.delete()
            file = target

            val request = Request.Builder()
                .url(stream.url)
                .header("User-Agent", OkHttpDownloader.USER_AGENT)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw AkitaException.Http(response.code, "YouTube refused the download.")
                }
                val body = response.body ?: throw AkitaException.NoNetwork()
                val totalBytes = body.contentLength().takeIf { it > 0 } ?: stream.contentLength?.takeIf { it > 0 }
                body.byteStream().use { input ->
                    FileOutputStream(file).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = 0L
                        var lastUpdate = 0L
                        var lastNotify = 0L
                        while (true) {
                            if (isStopped) {
                                output.close()
                                file.delete()
                                withContext(NonCancellable) {
                                    downloadDao.setStatus(song.id, DownloadStatus.PAUSED, null)
                                }
                                notificationManager.notify(
                                    notificationId,
                                    buildNotification(song, 0, "Paused"),
                                )
                                return Result.failure()
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastUpdate > 250) {
                                lastUpdate = now
                                val percent = if (totalBytes != null && totalBytes > 0) {
                                    ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 99)
                                } else {
                                    0
                                }
                                downloadDao.setProgress(song.id, percent, downloaded)
                                setProgress(workDataOf(KEY_PROGRESS to percent, KEY_BYTES to downloaded))
                                if (now - lastNotify >= 1000) {
                                    lastNotify = now
                                    notificationManager.notify(
                                        notificationId,
                                        buildNotification(song, percent, "Downloading... $percent%"),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (file.length() <= 0) {
                throw AkitaException.Unavailable("Downloaded file is empty.")
            }

            val cover = song.thumbnailUrl
                ?.let { DownloadFiles.fetchCover(client, it, applicationContext, song.id) }

            val lyricsFile = try {
                val lyrics = lyricsRepository.getLyrics(song, forceRefresh = false)
                if (lyrics.hasAnyLyrics && lyrics.lines.isNotEmpty()) {
                    DownloadFiles.saveLyrics(applicationContext, song.id, LrcParser.format(lyrics.lines))
                } else if (!lyrics.plainText.isNullOrBlank()) {
                    DownloadFiles.saveLyrics(applicationContext, song.id, lyrics.plainText!!)
                } else {
                    null
                }
            } catch (_: Throwable) {
                null
            }

            val completed = DownloadEntity(
                songId = song.id,
                status = DownloadStatus.COMPLETED,
                progress = 100,
                bytes = target.length(),
                audioPath = target.absolutePath,
                coverPath = cover?.absolutePath ?: existing?.coverPath,
                customCoverPath = existing?.customCoverPath,
                lyricsPath = lyricsFile?.absolutePath,
                quality = quality,
                error = null,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                completedAt = System.currentTimeMillis(),
            )
            downloadDao.upsert(completed)
            notificationManager.notify(
                notificationId,
                buildNotification(song, 100, "Download complete ✓"),
            )
            Result.success()
        } catch (cancelled: CancellationException) {
            file?.delete()
            throw cancelled
        } catch (error: Throwable) {
            file?.delete()
            val message = error.userMessage()
            withContext(NonCancellable) {
                if (isStopped) {
                    downloadDao.setStatus(song.id, DownloadStatus.PAUSED, null)
                } else {
                    downloadDao.setStatus(song.id, DownloadStatus.FAILED, message)
                }
            }
            notificationManager.notify(
                notificationId,
                buildNotification(song, 0, "Failed. Tap to retry"),
            )
            Result.failure(workDataOf(KEY_ERROR to message))
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Downloads",
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "Akita download progress" }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(song: Song, progress: Int, text: String): android.app.Notification {
        val downloading = text.startsWith("Downloading")
        val failed = text.startsWith("Failed")
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("${song.title} — $text")
            .setSmallIcon(
                when {
                    failed -> android.R.drawable.stat_notify_error
                    progress == 100 -> android.R.drawable.stat_sys_download_done
                    else -> android.R.drawable.stat_sys_download
                },
            )
            .setOngoing(downloading)
            .setOnlyAlertOnce(true)
            .setContentIntent(if (failed) retryIntent(song.id) else openAppIntent())
        if (progress in 1..99) {
            builder.setProgress(100, progress, false)
        } else if (progress == 100) {
            builder.setProgress(0, 0, false)
        }
        return builder.build()
    }

    /** Tapping a finished or failed download opens the app, where retry is available. */
    private fun openAppIntent(): PendingIntent {
        val intent = Intent(applicationContext, com.akita.app.MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            applicationContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Tapping the failure notification re-enqueues the same song. */
    private fun retryIntent(songId: String): PendingIntent {
        val intent = Intent(applicationContext, com.akita.app.MainActivity::class.java)
            .putExtra(EXTRA_RETRY_SONG_ID, songId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            applicationContext,
            songId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val KEY_SONG = "song"
        const val KEY_QUALITY = "quality"
        const val KEY_PROGRESS = "progress"
        const val KEY_BYTES = "bytes"
        const val KEY_ERROR = "error"
        const val EXTRA_RETRY_SONG_ID = "com.akita.extra.RETRY_SONG_ID"
        const val CHANNEL_ID = "akita_downloads"

        fun uniqueName(songId: String) = "akita-download-$songId"
    }
}
