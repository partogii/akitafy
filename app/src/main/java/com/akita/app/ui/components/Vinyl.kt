package com.akita.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Rotating vinyl. The rotation Animatable outlives pause/resume, so the record keeps its
 * angle instead of restarting from zero. At 33⅓ RPM a full turn takes ~1.8s, but 16s reads
 * better on screen and is intentionally slower than reality.
 */
@Composable
fun Vinyl(
    coverUrl: String?,
    isPlaying: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val rotation = remember { Animatable(0f) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            rotation.animateTo(
                targetValue = rotation.value + 360f,
                animationSpec = tween(durationMillis = 16_000, easing = LinearEasing),
            )
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .shadow(elevation = 28.dp, shape = CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .background(Color(0xFF08090A), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = rotation.value },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = this.size.minDimension / 2f
                drawCircle(Color(0xFF0B0C0C), radius)
                drawArc(
                    brush = Brush.sweepGradient(
                        0f to Color.Transparent,
                        0.25f to Color.White.copy(alpha = 0.10f),
                        0.5f to Color.Transparent,
                        0.75f to Color.White.copy(alpha = 0.05f),
                        1f to Color.Transparent,
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = true,
                    size = Size(radius * 2, radius * 2),
                    topLeft = Offset(0f, 0f),
                )
                var groove = radius * 0.955f
                while (groove > radius * 0.40f) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.045f),
                        radius = groove,
                        style = Stroke(width = 0.8.dp.toPx()),
                    )
                    groove -= 5.5.dp.toPx()
                }
                drawCircle(
                    color = Color(0xFF050606),
                    radius = radius * 0.355f,
                )
            }

            CoverArt(
                url = coverUrl,
                size = size * 0.52f,
                corner = size * 0.26f,
            )

            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF080909)),
            )
        }
    }
}
