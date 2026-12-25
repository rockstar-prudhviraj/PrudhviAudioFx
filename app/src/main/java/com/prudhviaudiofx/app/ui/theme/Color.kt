package com.prudhviaudiofx.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.prudhviaudiofx.app.model.AppTheme

val StudioBg = Color(0xFF06070D)
val StudioBgDeep = Color(0xFF0B0D18)
val StudioSurface = Color(0xFF111424)
val StudioSurfaceElevated = Color(0xFF191D33)
val StudioBorder = Color(0x1AFFFFFF)
val StudioBorderStrong = Color(0x2EFFFFFF)
val StudioTextPrimary = Color(0xFFF5F7FF)
val StudioTextSecondary = Color(0xFFB0B8D4)

val StatusLive = Color(0xFF4ADE80)
val StatusWarn = Color(0xFFFBBF24)
val StatusError = Color(0xFFF87171)

@Immutable
data class AccentPalette(
    val primary: Color,
    val secondary: Color,
    val onDarkText: Color,
    val container: Color,
)

fun accentPaletteFor(theme: AppTheme): AccentPalette = when (theme) {
    AppTheme.PURPLE -> AccentPalette(
        primary = Color(0xFF7C3AED),
        secondary = Color(0xFFDB2777),
        onDarkText = Color(0xFFC4B5FD),
        container = Color(0xFF24153D),
    )
    AppTheme.BLUE -> AccentPalette(
        primary = Color(0xFF0284C7),
        secondary = Color(0xFF4F46E5),
        onDarkText = Color(0xFF7DD3FC),
        container = Color(0xFF10243C),
    )
    AppTheme.GREEN -> AccentPalette(
        primary = Color(0xFF059669),
        secondary = Color(0xFF0891B2),
        onDarkText = Color(0xFF6EE7B7),
        container = Color(0xFF0D2B27),
    )
    AppTheme.SUNSET -> AccentPalette(
        primary = Color(0xFFEA580C),
        secondary = Color(0xFFDC2626),
        onDarkText = Color(0xFFFDBA74),
        container = Color(0xFF321712),
    )
    AppTheme.SLATE -> AccentPalette(
        primary = Color(0xFF475569),
        secondary = Color(0xFF334155),
        onDarkText = Color(0xFFE2E8F0),
        container = Color(0xFF1E2433),
    )
}
