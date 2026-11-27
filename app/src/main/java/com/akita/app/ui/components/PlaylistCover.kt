package com.akita.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.io.File

private val mosaicColors = listOf(
    Color(0xFF1E6B45),
    Color(0xFF2BE08A),
    Color(0xFF123B2A),
    Color(0xFF4FBF8B),
    Color(0xFF0E8A52),
    Color(0xFF1B4D36),
)

/**
 * Album-style mosaic used when a playlist has no cover image. Deterministic per playlist id.
 */
@Composable
fun PlaylistMosaic(
    seed: Long,
    size: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
) {
    val offset = ((seed % mosaicColors.size) + mosaicColors.size).toInt() % mosaicColors.size
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(Color(0xFF101815)),
    ) {
        Column(Modifier.size(size)) {
            Row(Modifier.weight(1f)) {
                Box(
                    Modifier
                        .weight(1f)
                        .size(size / 2)
                        .background(mosaicColors[offset]),
                )
                Box(
                    Modifier
                        .weight(1f)
                        .size(size / 2)
                        .background(mosaicColors[(offset + 1) % mosaicColors.size]),
                )
            }
            Row(Modifier.weight(1f)) {
                Box(
                    Modifier
                        .weight(1f)
                        .size(size / 2)
                        .background(mosaicColors[(offset + 3) % mosaicColors.size]),
                )
                Box(
                    Modifier
                        .weight(1f)
                        .size(size / 2)
                        .background(mosaicColors[(offset + 4) % mosaicColors.size]),
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(size * 0.38f)
                .clip(RoundedCornerShape(percent = 50))
                .background(Color.Black.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(size * 0.22f),
            )
        }
    }
}

@Composable
fun PlaylistCover(
    coverUri: String?,
    seed: Long,
    size: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
) {
    if (coverUri.isNullOrBlank()) {
        PlaylistMosaic(seed = seed, size = size, modifier = modifier, corner = corner)
        return
    }
    val model: Any = if (coverUri.startsWith("file:")) File(java.net.URI.create(coverUri).path ?: coverUri) else coverUri
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(listOf(Color(0xFF17201B), Color(0xFF0D1310)))),
    ) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size),
        )
    }
}
