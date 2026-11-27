package com.akita.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.ImageRequest
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AlbumColors(
    val background: Color = Color(0xFF0B1510),
    val accent: Color = Color(0xFF2BE08A),
    val secondary: Color = Color(0xFF123322),
)

@Composable
fun rememberAlbumColors(imageUrl: String?): AlbumColors {
    val context = LocalContext.current
    var colors by remember(imageUrl) { mutableStateOf(AlbumColors()) }

    LaunchedEffect(imageUrl) {
        if (imageUrl.isNullOrBlank()) return@LaunchedEffect
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                context.imageLoader.execute(
                    ImageRequest.Builder(context)
                        .data(imageUrl)
                        .size(160)
                        .allowHardware(false)
                        .build(),
                ).drawable?.toBitmap()
            }.getOrNull()
        } ?: return@LaunchedEffect

        val palette = withContext(Dispatchers.Default) {
            runCatching { Palette.from(bitmap).generate() }.getOrNull()
        } ?: return@LaunchedEffect

        val accent = palette.getVibrantColor(palette.getDominantColor(0xFF2BE08A.toInt()))
        val dark = palette.getDarkMutedColor(palette.getDarkVibrantColor(0xFF0B1510.toInt()))
        val muted = palette.getMutedColor(0xFF123322.toInt())
        colors = AlbumColors(
            background = Color(dark).let { base ->
                Color(
                    red = base.red * 0.45f + 0.02f,
                    green = base.green * 0.45f + 0.03f,
                    blue = base.blue * 0.45f + 0.02f,
                    alpha = 1f,
                )
            },
            accent = Color(accent),
            secondary = Color(muted),
        )
    }

    return colors
}
