package com.ytmusic.fork.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ytmusic.fork.data.prefs.AppThemeId

data class YtmPalette(
    val themeId: AppThemeId,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceVariant: Color,
    val accent: Color,
    val accentSecondary: Color,
    val green: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color,
    val waveGradientStart: Color,
    val waveGradientMid: Color,
    val waveGradientEnd: Color,
    val isLightweight: Boolean
)

fun paletteForTheme(themeId: AppThemeId): YtmPalette = when (themeId) {
    AppThemeId.AMOLED_BLACK -> YtmPalette(
        themeId = themeId,
        background = Color(0xFF000000),
        surface = Color(0xFF090909),
        surfaceElevated = Color(0xFF141414),
        surfaceVariant = Color(0xFF1E1E1E),
        accent = Color(0xFFFFFFFF),
        accentSecondary = Color(0xFFCCCCCC),
        green = Color(0xFF2ECC71),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFF9A9A9A),
        divider = Color(0xFF1A1A1A),
        waveGradientStart = Color(0xFF101010),
        waveGradientMid = Color(0xFF0A0A0A),
        waveGradientEnd = Color(0xFF000000),
        isLightweight = true
    )

    AppThemeId.YT_CLASSIC -> YtmPalette(
        themeId = themeId,
        background = Color(0xFF030303),
        surface = Color(0xFF121212),
        surfaceElevated = Color(0xFF1D1D1D),
        surfaceVariant = Color(0xFF282828),
        accent = Color(0xFFFF0033),
        accentSecondary = Color(0xFFFF4D6D),
        green = Color(0xFF2ECC71),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFAAAAAA),
        divider = Color(0xFF232323),
        waveGradientStart = Color(0xFF4A0A1B),
        waveGradientMid = Color(0xFF240919),
        waveGradientEnd = Color(0xFF121212),
        isLightweight = false
    )

    AppThemeId.NEON_WAVE -> YtmPalette(
        themeId = themeId,
        background = Color(0xFF060714),
        surface = Color(0xFF0F1124),
        surfaceElevated = Color(0xFF181B36),
        surfaceVariant = Color(0xFF23274D),
        accent = Color(0xFFA855F7),
        accentSecondary = Color(0xFFEC4899),
        green = Color(0xFF34D399),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFFA5B4FC),
        divider = Color(0xFF212445),
        waveGradientStart = Color(0xFF4C1D95),
        waveGradientMid = Color(0xFF831843),
        waveGradientEnd = Color(0xFF13152E),
        isLightweight = false
    )

    AppThemeId.EMERALD_NIGHT -> YtmPalette(
        themeId = themeId,
        background = Color(0xFF050C09),
        surface = Color(0xFF0D1712),
        surfaceElevated = Color(0xFF15251D),
        surfaceVariant = Color(0xFF1F352A),
        accent = Color(0xFF1ED760),
        accentSecondary = Color(0xFF10B981),
        green = Color(0xFF1ED760),
        textPrimary = Color(0xFFF3FAF6),
        textSecondary = Color(0xFF94B4A2),
        divider = Color(0xFF1C2E24),
        waveGradientStart = Color(0xFF0A4728),
        waveGradientMid = Color(0xFF0D2D21),
        waveGradientEnd = Color(0xFF0D1712),
        isLightweight = false
    )

    AppThemeId.AMBER_STUDIO -> YtmPalette(
        themeId = themeId,
        background = Color(0xFF0D0906),
        surface = Color(0xFF17100B),
        surfaceElevated = Color(0xFF241A12),
        surfaceVariant = Color(0xFF33251A),
        accent = Color(0xFFFF9F1C),
        accentSecondary = Color(0xFFFF5E3A),
        green = Color(0xFF4ADE80),
        textPrimary = Color(0xFFFFF8F0),
        textSecondary = Color(0xFFC7B29E),
        divider = Color(0xFF2D2017),
        waveGradientStart = Color(0xFF5A2E06),
        waveGradientMid = Color(0xFF38190B),
        waveGradientEnd = Color(0xFF17100B),
        isLightweight = false
    )
}

val LocalYtmPalette = staticCompositionLocalOf { paletteForTheme(AppThemeId.YT_CLASSIC) }

// Dynamic theme-aware accessor for clean, consistent styling across screens
object YtmColors {
    val current: YtmPalette
        @Composable get() = LocalYtmPalette.current
}

// Legacy static defaults kept for smooth backward compatibility where non-composable
val YtmBackground = Color(0xFF030303)
val YtmSurface = Color(0xFF121212)
val YtmSurfaceElevated = Color(0xFF1D1D1D)
val YtmSurfaceVariant = Color(0xFF282828)
val YtmRed = Color(0xFFFF0033)
val YtmGreen = Color(0xFF2ECC71)
val YtmTextPrimary = Color(0xFFFFFFFF)
val YtmTextSecondary = Color(0xFFAAAAAA)
val YtmDivider = Color(0xFF232323)

private val YtmTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun YtmTheme(
    themeId: AppThemeId = AppThemeId.YT_CLASSIC,
    content: @Composable () -> Unit
) {
    val palette = paletteForTheme(themeId)
    val colorScheme = darkColorScheme(
        primary = palette.textPrimary,
        onPrimary = palette.background,
        secondary = palette.accent,
        onSecondary = if (palette.accent == Color.White) Color.Black else Color.White,
        tertiary = palette.green,
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceElevated,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.divider
    )

    CompositionLocalProvider(LocalYtmPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = YtmTypography,
            content = content
        )
    }
}
