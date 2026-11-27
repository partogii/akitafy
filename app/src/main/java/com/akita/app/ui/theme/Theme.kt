package com.akita.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.akita.app.domain.model.ThemeMode

private fun darkScheme(background: Color, surface: Color) = darkColorScheme(
    primary = AkitaGreen,
    onPrimary = AkitaInk,
    primaryContainer = Color(0xFF0C3A22),
    onPrimaryContainer = Color(0xFFA9F7CE),
    secondary = Color(0xFFB9C6BE),
    onSecondary = Color(0xFF16201A),
    secondaryContainer = Surface3,
    onSecondaryContainer = TextPrimary,
    tertiary = AkitaGreenBright,
    onTertiary = AkitaInk,
    background = background,
    onBackground = TextPrimary,
    surface = surface,
    onSurface = TextPrimary,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = background,
    surfaceContainerLow = Surface1,
    surfaceContainer = Surface2,
    surfaceContainerHigh = Surface3,
    surfaceContainerHighest = Color(0xFF252D28),
    outline = OutlineDark,
    outlineVariant = Color(0xFF1B211D),
    error = ErrorRed,
    onError = Color(0xFF2A0505),
    errorContainer = Color(0xFF3B1010),
    onErrorContainer = Color(0xFFFFD9D9),
    inverseSurface = TextPrimary,
    inverseOnSurface = AkitaInk,
    inversePrimary = AkitaGreenDeep,
    scrim = Color.Black,
)

private val DarkColors = darkScheme(Black, Black)
private val PureBlackColors = darkScheme(Color.Black, Color.Black)

private val LightColors = lightColorScheme(
    primary = AkitaGreenDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC9F5DC),
    onPrimaryContainer = AkitaInk,
    secondary = Color(0xFF47624F),
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = Color(0xFFE2EAE5),
    onSurfaceVariant = Color(0xFF445049),
    outline = Color(0xFF73817A),
    error = Color(0xFFB3261E),
)

val AkitaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun AkitaTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.BLACK -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val colors = when {
        !useDark -> LightColors
        themeMode == ThemeMode.BLACK -> PureBlackColors
        else -> DarkColors
    }

    val view = LocalContext.current
    SideEffect {
        val activity = view as? Activity ?: return@SideEffect
        val window = activity.window
        window.statusBarColor = Color.Transparent.toArgb()
        window.navigationBarColor = Color.Transparent.toArgb()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !useDark
            isAppearanceLightNavigationBars = !useDark
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = AkitaTypography,
        shapes = AkitaShapes,
        content = content,
    )
}
