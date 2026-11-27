package com.akita.app.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import java.io.File

object CoverStore {

    fun copy(context: Context, uri: Uri, name: String): String? = runCatching {
        val dir = File(context.filesDir, "covers").apply { mkdirs() }
        val target = File(dir, "$name.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output, DEFAULT_BUFFER_SIZE) }
        }
        target.takeIf { it.length() > 0 }?.toURI()?.toString()
    }.getOrNull()

    fun cropAndSave(context: Context, uri: Uri, name: String, circular: Boolean): String? =
        runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            val bitmap = BitmapFactory.decodeStream(input)
            input.close()
            if (bitmap == null) return null
            val size = minOf(bitmap.width, bitmap.height)
            val x = (bitmap.width - size) / 2
            val y = (bitmap.height - size) / 2
            val squared = Bitmap.createBitmap(bitmap, x, y, size, size)
            val result = if (circular) {
                val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val path = Path().apply {
                    addOval(RectF(0f, 0f, size.toFloat(), size.toFloat()), Path.Direction.CW)
                }
                canvas.clipPath(path)
                canvas.drawBitmap(squared, 0f, 0f, null)
                out
            } else {
                squared
            }
            val dir = File(context.filesDir, "profiles").apply { mkdirs() }
            val target = File(dir, "$name.jpg")
            target.outputStream().use { output ->
                result.compress(Bitmap.CompressFormat.JPEG, 90, output)
            }
            target.takeIf { it.length() > 0 }?.absolutePath
        }.getOrNull()

    fun delete(name: String, context: Context) {
        File(File(context.filesDir, "covers"), "$name.jpg").delete()
    }
}
