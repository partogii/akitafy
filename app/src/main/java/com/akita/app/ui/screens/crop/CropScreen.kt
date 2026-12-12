package com.akita.app.ui.screens.crop

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun CropScreen(
    imageUri: Uri,
    circular: Boolean,
    onCropped: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var loadFinished by remember(imageUri) { mutableStateOf(false) }
    var loadError by remember(imageUri) { mutableStateOf<String?>(null) }
    var scale by remember(imageUri) { mutableFloatStateOf(1f) }
    var offsetX by remember(imageUri) { mutableFloatStateOf(0f) }
    var offsetY by remember(imageUri) { mutableFloatStateOf(0f) }
    var canvasWidth by remember(imageUri) { mutableIntStateOf(0) }
    var canvasHeight by remember(imageUri) { mutableIntStateOf(0) }
    var isSaving by remember(imageUri) { mutableStateOf(false) }
    var saveError by remember(imageUri) { mutableStateOf<String?>(null) }

    LaunchedEffect(imageUri) {
        try {
            bitmap = withContext(Dispatchers.IO) { decodeBitmap(context, imageUri) }
            if (bitmap == null) loadError = "This image could not be opened."
        } catch (error: IOException) {
            loadError = error.localizedMessage ?: "This image could not be opened."
        } finally {
            loadFinished = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val sourceBitmap = bitmap
        if (sourceBitmap != null) {
            val imageBitmap = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged {
                        canvasWidth = it.width
                        canvasHeight = it.height
                    }
                    .pointerInput(sourceBitmap, canvasWidth, canvasHeight) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val side = minOf(canvasWidth * 0.84f, canvasHeight * 0.84f)
                            if (side <= 0f || scale <= 0f) return@detectTransformGestures

                            val nextScale = (scale * zoom).coerceIn(1f, 5f)
                            val ratio = nextScale / scale
                            val centerX = canvasWidth / 2f
                            val centerY = canvasHeight / 2f
                            val nextOffsetX =
                                (centroid.x - centerX) -
                                    (centroid.x - centerX - offsetX) * ratio + pan.x
                            val nextOffsetY =
                                (centroid.y - centerY) -
                                    (centroid.y - centerY - offsetY) * ratio + pan.y
                            val baseScale = max(
                                side / sourceBitmap.width,
                                side / sourceBitmap.height,
                            )
                            val maxOffsetX =
                                (sourceBitmap.width * baseScale * nextScale - side).coerceAtLeast(0f) / 2f
                            val maxOffsetY =
                                (sourceBitmap.height * baseScale * nextScale - side).coerceAtLeast(0f) / 2f

                            scale = nextScale
                            offsetX = nextOffsetX.coerceIn(-maxOffsetX, maxOffsetX)
                            offsetY = nextOffsetY.coerceIn(-maxOffsetY, maxOffsetY)
                        }
                    },
            ) {
                if (size.width <= 0f || size.height <= 0f) return@Canvas

                val side = minOf(size.width * 0.84f, size.height * 0.84f)
                val baseScale = max(side / sourceBitmap.width, side / sourceBitmap.height)
                val totalScale = baseScale * scale
                val drawnWidth = sourceBitmap.width * totalScale
                val drawnHeight = sourceBitmap.height * totalScale
                val maxOffsetX = (drawnWidth - side).coerceAtLeast(0f) / 2f
                val maxOffsetY = (drawnHeight - side).coerceAtLeast(0f) / 2f
                val displayedOffsetX = offsetX.coerceIn(-maxOffsetX, maxOffsetX)
                val displayedOffsetY = offsetY.coerceIn(-maxOffsetY, maxOffsetY)
                val left = (size.width - drawnWidth) / 2f + displayedOffsetX
                val top = (size.height - drawnHeight) / 2f + displayedOffsetY
                val cropLeft = (size.width - side) / 2f
                val cropTop = (size.height - side) / 2f
                val cropRect = Rect(cropLeft, cropTop, cropLeft + side, cropTop + side)
                val cropPath = Path().apply {
                    if (circular) addOval(cropRect) else addRect(cropRect)
                }

                drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(drawnWidth.roundToInt(), drawnHeight.roundToInt()),
                )
                drawContext.canvas.save()
                drawContext.canvas.clipPath(cropPath, ClipOp.Difference)
                drawRect(Color.Black.copy(alpha = 0.68f))
                drawContext.canvas.restore()
                if (circular) {
                    drawCircle(
                        color = Color.White,
                        radius = side / 2f,
                        center = Offset(size.width / 2f, size.height / 2f),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                } else {
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(cropLeft, cropTop),
                        size = androidx.compose.ui.geometry.Size(side, side),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
            Text(
                text = "Pinch to zoom and drag to adjust",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (!loadFinished) {
                    CircularProgressIndicator()
                } else {
                    Text(loadError ?: "Unable to load image.", color = Color.White)
                }
            }
        }

        saveError?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = onCancel, enabled = !isSaving) {
                Text("Cancel")
            }
            Button(
                enabled = bitmap != null && canvasWidth > 0 && canvasHeight > 0 && !isSaving,
                onClick = {
                    val image = bitmap ?: return@Button
                    val viewportSide = minOf(canvasWidth * 0.84f, canvasHeight * 0.84f)
                    val baseScale = max(
                        viewportSide / image.width,
                        viewportSide / image.height,
                    )
                    val totalScale = baseScale * scale
                    val maxOffsetX =
                        (image.width * totalScale - viewportSide).coerceAtLeast(0f) / 2f
                    val maxOffsetY =
                        (image.height * totalScale - viewportSide).coerceAtLeast(0f) / 2f
                    val cropOffsetX = offsetX.coerceIn(-maxOffsetX, maxOffsetX)
                    val cropOffsetY = offsetY.coerceIn(-maxOffsetY, maxOffsetY)

                    isSaving = true
                    saveError = null
                    scope.launch {
                        try {
                            val savedPath = withContext(Dispatchers.IO) {
                                val cropped = cropBitmap(
                                    source = image,
                                    viewportSide = viewportSide,
                                    scale = scale,
                                    offsetX = cropOffsetX,
                                    offsetY = cropOffsetY,
                                )
                                try {
                                    val directory = File(context.filesDir, "profiles")
                                    if (!directory.exists() && !directory.mkdirs()) {
                                        throw IOException("Could not save the profile picture.")
                                    }
                                    val output = File(
                                        directory,
                                        "profile_${System.currentTimeMillis()}.jpg",
                                    )
                                    FileOutputStream(output).use {
                                        if (!cropped.compress(Bitmap.CompressFormat.JPEG, 90, it)) {
                                            throw IOException("Could not encode the profile picture.")
                                        }
                                    }
                                    output.absolutePath
                                } finally {
                                    cropped.recycle()
                                }
                            }
                            onCropped(savedPath)
                        } catch (error: IOException) {
                            saveError = error.localizedMessage ?: "Could not save the profile picture."
                        } finally {
                            isSaving = false
                        }
                    }
                },
            ) {
                Text(if (isSaving) "Saving..." else "Use photo")
            }
        }
    }
}

private fun decodeBitmap(context: Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val boundsStream = context.contentResolver.openInputStream(uri) ?: return null
    boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (max(bounds.outWidth, bounds.outHeight) / sampleSize > 2048) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    }
}

private fun cropBitmap(
    source: Bitmap,
    viewportSide: Float,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
): Bitmap {
    val baseScale = max(viewportSide / source.width, viewportSide / source.height)
    val totalScale = baseScale * scale
    val sourceSide =
        (viewportSide / totalScale).coerceAtMost(minOf(source.width, source.height).toFloat())
    val left = (source.width - sourceSide) / 2f - offsetX / totalScale
    val top = (source.height - sourceSide) / 2f - offsetY / totalScale
    val side = sourceSide.roundToInt().coerceIn(1, minOf(source.width, source.height))
    val x = left.roundToInt().coerceIn(0, source.width - side)
    val y = top.roundToInt().coerceIn(0, source.height - side)
    return Bitmap.createBitmap(source, x, y, side, side)
}
