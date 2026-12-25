package com.prudhviaudiofx.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.prudhviaudiofx.app.model.AppTheme

val LocalAccentPalette = staticCompositionLocalOf { accentPaletteFor(AppTheme.PURPLE) }

@Composable
fun PrudhviAudioFxTheme(
    appTheme: AppTheme = AppTheme.PURPLE,
    content: @Composable () -> Unit,
) {
    val accent = accentPaletteFor(appTheme)
    val colorScheme = darkColorScheme(
        primary = accent.primary,
        onPrimary = Color.White,
        secondary = accent.secondary,
        onSecondary = Color.White,
        primaryContainer = accent.container,
        onPrimaryContainer = StudioTextPrimary,
        background = StudioBg,
        onBackground = StudioTextPrimary,
        surface = StudioSurface,
        onSurface = StudioTextPrimary,
        surfaceVariant = StudioSurfaceElevated,
        onSurfaceVariant = StudioTextSecondary,
        outline = StudioBorderStrong,
        error = StatusError,
    )

    CompositionLocalProvider(LocalAccentPalette provides accent) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
