package iam699030.gmail.modeltop.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

// ── Dark colour scheme ────────────────────────────────────────────────────────

private val DarkColorScheme = darkColorScheme(
    primary              = CyanPrimary,
    onPrimary            = Color(0xFF001A20),
    primaryContainer     = CyanContainer,
    onPrimaryContainer   = CyanPrimary,

    secondary            = PurplePrimary,
    onSecondary          = Color(0xFF0D0020),
    secondaryContainer   = PurpleContainer,
    onSecondaryContainer = PurplePrimary,

    tertiary             = NeonGreen,
    onTertiary           = Color(0xFF00210E),

    background           = DarkAppColors.background,
    onBackground         = DarkAppColors.textPrimary,

    surface              = DarkAppColors.surface,
    onSurface            = DarkAppColors.textPrimary,
    surfaceVariant       = DarkAppColors.surface2,
    onSurfaceVariant     = DarkAppColors.textSecondary,

    outline              = DarkAppColors.outline,
    outlineVariant       = DarkAppColors.outlineVariant,

    error                = NeonRed,
    onError              = Color(0xFF2D0010),
    errorContainer       = Color(0xFF3A0015),
    onErrorContainer     = NeonRed,

    inverseSurface       = DarkAppColors.textPrimary,
    inverseOnSurface     = DarkAppColors.background,
    inversePrimary       = CyanDim,
    scrim                = Color(0xCC000000)
)

// ── Light colour scheme ───────────────────────────────────────────────────────

private val LightColorScheme = lightColorScheme(
    primary              = CyanDark,
    onPrimary            = Color(0xFFFFFFFF),
    primaryContainer     = CyanContainerLight,
    onPrimaryContainer   = CyanDark,

    secondary            = PurpleDark,
    onSecondary          = Color(0xFFFFFFFF),
    secondaryContainer   = PurpleContainerLight,
    onSecondaryContainer = PurpleDark,

    tertiary             = NeonGreen,
    onTertiary           = Color(0xFFFFFFFF),

    background           = LightAppColors.background,
    onBackground         = LightAppColors.textPrimary,

    surface              = LightAppColors.surface,
    onSurface            = LightAppColors.textPrimary,
    surfaceVariant       = LightAppColors.surface2,
    onSurfaceVariant     = LightAppColors.textSecondary,

    outline              = LightAppColors.outline,
    outlineVariant       = LightAppColors.outlineVariant,

    error                = Color(0xFFB3001B),
    onError              = Color(0xFFFFFFFF),
    errorContainer       = Color(0xFFFFDAD6),
    onErrorContainer     = Color(0xFF7C0015),

    inverseSurface       = LightAppColors.textPrimary,
    inverseOnSurface     = LightAppColors.background,
    inversePrimary       = CyanPrimary,
    scrim                = Color(0x80000000)
)

// ── ModelTopTheme ─────────────────────────────────────────────────────────────

@Composable
fun ModelTopTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val appColors    = if (darkTheme) DarkAppColors else LightAppColors
    val colorScheme  = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography  = AppTypography,
            content     = content
        )
    }
}
