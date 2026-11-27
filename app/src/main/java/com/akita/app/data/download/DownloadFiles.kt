package com.akita.app.data.download

import android.content.Context
import android.net.Uri
import com.akita.app.data.remote.OkHttpDownloader
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/** All on-disk layout for offline songs lives here so the worker and playback agree. */
object DownloadFiles {

    private val audioExtensions = listOf("m4a", "webm", "opus", "mp3", "aac", "ogg")

    fun downloadsDir(context: Context): File =
        File(context.filesDir, "downloads").apply { mkdirs() }

    fun audioFile(context: Context, songId: String): File? {
        val dir = downloadsDir(context)
        return audioExtensions
            .map { File(dir, "$songId.$it") }
            .firstOrNull { it.isFile && it.length() > 0 }
    }

    fun customCoverFile(context: Context, songId: String): File =
        File(downloadsDir(context), "$songId-custom.jpg")

    fun coverFile(context: Context, songId: String): File =
        File(downloadsDir(context), "$songId.jpg")

    fun extensionFor(mimeType: String?): String = when {
        mimeType == null -> "m4a"
        mimeType.contains("webm", ignoreCase = true) -> "webm"
        mimeType.contains("ogg", ignoreCase = true) -> "ogg"
        mimeType.contains("mpeg", ignoreCase = true) -> "mp3"
        mimeType.contains("mp4", ignoreCase = true) || mimeType.contains("aac", ignoreCase = true) -> "m4a"
        else -> "m4a"
    }

    fun fetchCover(client: OkHttpClient, url: String, context: Context, songId: String): File? =
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", OkHttpDownloader.USER_AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                val target = coverFile(context, songId)
                body.byteStream().use { input ->
                    target.outputStream().use { output -> input.copyTo(output, DEFAULT_BUFFER_SIZE) }
                }
                target.takeIf { it.length() > 0 }
            }
        }.getOrNull()

    fun copyUserCover(context: Context, uri: Uri, songId: String): File? =
        runCatching {
            val target = customCoverFile(context, songId)
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output, DEFAULT_BUFFER_SIZE) }
            }
            target.takeIf { it.length() > 0 }
        }.getOrNull()

    fun deleteAll(context: Context, songId: String) {
        val dir = downloadsDir(context)
        dir.listFiles()?.forEach { file ->
            if (file.name.startsWith("$songId.") || file.name.startsWith("$songId-")) {
                file.delete()
            }
        }
        customCoverFile(context, songId).delete()
    }

    /** Saves synced or plain lyrics to a sidecar file next to the audio. */
    fun saveLyrics(context: Context, songId: String, lrcText: String): File {
        val target = File(downloadsDir(context), "$songId.lrc")
        target.outputStream().use { output -> output.write(lrcText.toByteArray()) }
        return target.takeIf { it.length() > 0 } ?: throw IllegalStateException("Lyrics file was not written.")
    }

    fun lyricsFile(context: Context, songId: String): File? {
        val target = File(downloadsDir(context), "$songId.lrc")
        return target.takeIf { it.isFile && it.length() > 0 }
    }
}
