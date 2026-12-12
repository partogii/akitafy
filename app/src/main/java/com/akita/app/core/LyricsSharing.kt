package com.akita.app.core

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.akita.app.domain.model.LyricLine
import com.akita.app.domain.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

private const val SHARE_WIDTH = 1080
private const val SHARE_HEIGHT = 1350

/**
 * Renders a share card locally. A downscaled cover is enlarged behind the text to create a
 * lightweight blurred backdrop without sending artwork or lyrics to another service.
 */
suspend fun Context.createLyricsShareImage(song: Song, lines: List<LyricLine>) =
    withContext(Dispatchers.IO) {
        val image = Bitmap.createBitmap(SHARE_WIDTH, SHARE_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        loadCover(song.thumbnailUrl)?.let { cover ->
            val tiny = Bitmap.createScaledBitmap(cover, 54, 68, true)
            canvas.drawBitmap(
                tiny,
                null,
                android.graphics.Rect(0, 0, SHARE_WIDTH, SHARE_HEIGHT),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
        } ?: canvas.drawColor(Color.rgb(7, 17, 12))
        canvas.drawColor(Color.argb(222, 7, 17, 12))

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(169, 247, 206)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 30f
        }
        canvas.drawText("AKITA", 74f, 96f, brandPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 46f
        }
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(185, 198, 190)
            textSize = 30f
        }
        var y = drawWrappedText(canvas, song.title, titlePaint, 74f, 170f, SHARE_WIDTH - 148f, 2)
        y = drawWrappedText(canvas, song.displayArtist, artistPaint, 74f, y + 18f, SHARE_WIDTH - 148f, 1)
        y += 76f

        val lyricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 40f
        }
        val translationPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(185, 198, 190)
            textSize = 27f
        }
        for (line in lines) {
            if (y > SHARE_HEIGHT - 120f) break
            y = drawWrappedText(
                canvas,
                line.text.ifBlank { "♪" },
                lyricPaint,
                74f,
                y,
                SHARE_WIDTH - 148f,
                3,
            )
            line.translation?.takeIf { it.isNotBlank() }?.let { translation ->
                y = drawWrappedText(
                    canvas,
                    translation,
                    translationPaint,
                    74f,
                    y + 10f,
                    SHARE_WIDTH - 148f,
                    2,
                )
            }
            y += 34f
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(169, 247, 206)
            textSize = 26f
        }
        canvas.drawText("Shared from Akitafy", 74f, SHARE_HEIGHT - 62f, footerPaint)

        val directory = File(cacheDir, "shared-lyrics").apply { mkdirs() }
        val output = File(directory, "akita-lyrics-${System.currentTimeMillis()}.png")
        FileOutputStream(output).use { stream -> image.compress(Bitmap.CompressFormat.PNG, 100, stream) }
        FileProvider.getUriForFile(this@createLyricsShareImage, "$packageName.fileprovider", output)
    }

fun Context.shareLyricsImage(imageUri: android.net.Uri, song: Song) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, imageUri)
        putExtra(Intent.EXTRA_TITLE, "${song.title} lyrics")
        clipData = ClipData.newRawUri("Akitafy lyrics", imageUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(intent, "Share lyrics"))
}

fun Context.copyLyricsSnippet(song: Song, lines: List<LyricLine>) {
    val text = buildString {
        append(song.title)
        if (song.artist.isNotBlank()) append(" - ").append(song.artist)
        append("\n\n")
        lines.forEach { line ->
            append(line.text)
            line.translation?.takeIf { it.isNotBlank() }?.let { append("\n").append(it) }
            append("\n")
        }
    }.trim()
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("${song.title} lyrics", text))
}

private suspend fun Context.loadCover(url: String?): Bitmap? {
    if (url.isNullOrBlank()) return null
    val result = ImageLoader(this).execute(
        ImageRequest.Builder(this)
            .data(url)
            .allowHardware(false)
            .build(),
    ) as? SuccessResult ?: return null
    return (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
}

private fun drawWrappedText(
    canvas: Canvas,
    text: String,
    paint: Paint,
    x: Float,
    initialY: Float,
    width: Float,
    maxLines: Int,
): Float {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return initialY + paint.textSize
    val lineHeight = paint.textSize * 1.26f
    val line = StringBuilder()
    var y = initialY
    var drawn = 0
    words.forEachIndexed { index, word ->
        val candidate = if (line.isEmpty()) word else "$line $word"
        if (paint.measureText(candidate) > width && line.isNotEmpty()) {
            canvas.drawText(line.toString(), x, y, paint)
            y += lineHeight
            drawn++
            line.clear()
            if (drawn == maxLines) return y
        }
        line.append(if (line.isEmpty()) word else " $word")
        if (index == words.lastIndex && drawn < maxLines) {
            canvas.drawText(line.toString(), x, y, paint)
            y += lineHeight
        }
    }
    return max(y, initialY + lineHeight)
}
