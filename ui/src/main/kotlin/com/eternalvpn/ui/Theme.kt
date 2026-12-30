package com.eternalvpn.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.LayoutDirection
import com.eternalvpn.data.AppLanguage
import com.eternalvpn.data.ThemeMode
import com.eternalvpn.ui.R

/** Exact design tokens from the product specification. */
data class EternalColorTokens(
    val background: Color,
    val surface: Color,
    val outline: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val info: Color,
    val warn: Color,
    val error: Color,
)

val DarkTokens = EternalColorTokens(
    background = Color(0xFF0A0E14),
    surface = Color(0xFF121823),
    outline = Color(0xFF232C3B),
    text = Color(0xFFE8EEF6),
    textMuted = Color(0xFF8A96A8),
    accent = Color(0xFF2EE6A6),
    info = Color(0xFF4DA3FF),
    warn = Color(0xFFFFB547),
    error = Color(0xFFFF5C6C),
)

val LightTokens = EternalColorTokens(
    background = Color(0xFFF5F7FA),
    surface = Color(0xFFFFFFFF),
    outline = Color(0xFFDCE2EA),
    text = Color(0xFF111723),
    textMuted = Color(0xFF5B6675),
    accent = Color(0xFF0A9E6E),
    info = Color(0xFF1F6FD1),
    warn = Color(0xFFB87400),
    error = Color(0xFFC92A3B),
)

object EternalSpacing {
    val unit = 8.dp
    val small = 8.dp
    val medium = 16.dp
    val large = 24.dp
}

val Vazirmatn: FontFamily = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
)

private fun numberStyle(size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = Vazirmatn,
    fontSize = size.sp,
    lineHeight = (size + 6).sp,
    fontWeight = weight,
    fontFeatureSettings = "tnum",
)

val EternalTypography = Typography(
    displayLarge = numberStyle(57),
    displayMedium = numberStyle(45),
    displaySmall = numberStyle(36),
    headlineLarge = numberStyle(32, FontWeight.Medium),
    headlineMedium = numberStyle(28, FontWeight.Medium),
    headlineSmall = numberStyle(24, FontWeight.Medium),
    titleLarge = numberStyle(22, FontWeight.Medium),
    titleMedium = numberStyle(16, FontWeight.Medium),
    titleSmall = numberStyle(14, FontWeight.Medium),
    bodyLarge = numberStyle(16),
    bodyMedium = numberStyle(14),
    bodySmall = numberStyle(12),
    labelLarge = numberStyle(14, FontWeight.Medium),
    labelMedium = numberStyle(12, FontWeight.Medium),
    labelSmall = numberStyle(11, FontWeight.Medium),
)

val EternalShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val LocalAppLanguage = compositionLocalOf { AppLanguage.PERSIAN }

@Composable
fun tr(persian: String, english: String): String =
    if (LocalAppLanguage.current == AppLanguage.PERSIAN) persian else english

@Composable
fun EternalVPNTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    language: AppLanguage = AppLanguage.PERSIAN,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }
    val tokens = if (dark) DarkTokens else LightTokens
    val colorScheme = if (dark) darkColorScheme(
        primary = tokens.accent,
        onPrimary = tokens.background,
        primaryContainer = tokens.surface,
        onPrimaryContainer = tokens.text,
        secondary = tokens.info,
        onSecondary = tokens.background,
        tertiary = tokens.warn,
        background = tokens.background,
        onBackground = tokens.text,
        surface = tokens.surface,
        onSurface = tokens.text,
        surfaceVariant = tokens.surface,
        onSurfaceVariant = tokens.textMuted,
        outline = tokens.outline,
        error = tokens.error,
        onError = tokens.background,
    ) else lightColorScheme(
        primary = tokens.accent,
        onPrimary = tokens.background,
        primaryContainer = tokens.surface,
        onPrimaryContainer = tokens.text,
        secondary = tokens.info,
        onSecondary = tokens.background,
        tertiary = tokens.warn,
        background = tokens.background,
        onBackground = tokens.text,
        surface = tokens.surface,
        onSurface = tokens.text,
        surfaceVariant = tokens.surface,
        onSurfaceVariant = tokens.textMuted,
        outline = tokens.outline,
        error = tokens.error,
        onError = tokens.background,
    )

    CompositionLocalProvider(
        LocalAppLanguage provides language,
        LocalLayoutDirection provides if (language == AppLanguage.PERSIAN) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = EternalTypography,
            shapes = EternalShapes,
            content = content,
        )
    }
}
