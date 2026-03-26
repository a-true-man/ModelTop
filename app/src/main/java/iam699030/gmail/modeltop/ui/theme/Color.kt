package iam699030.gmail.modeltop.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

// ── Accent constants (theme-independent, used wherever a specific brand colour is needed) ──

val CyanPrimary    = Color(0xFF00E5FF)
val CyanDim        = Color(0xFF00B8D4)
val CyanDark       = Color(0xFF007A99)   // readable on white
val CyanContainer  = Color(0xFF00232B)
val CyanContainerLight = Color(0xFFB8F0FC)

val PurplePrimary  = Color(0xFF7C4DFF)
val PurpleDark     = Color(0xFF5C35C0)   // readable on white
val PurpleContainer = Color(0xFF1A0D40)
val PurpleContainerLight = Color(0xFFE8E0FF)

// ── Status colours (same in both themes, vivid enough for both backgrounds) ──

val NeonGreen  = Color(0xFF00C853)
val NeonOrange = Color(0xFFFF6B35)
val NeonRed    = Color(0xFFFF1744)
val NeonYellow = Color(0xFFFFAB00)

// ── AppColors: one data class that drives the entire UI ───────────────────────

@Immutable
data class AppColors(
    val background: Color,
    val surface: Color,
    val surface2: Color,
    val outline: Color,
    val outlineVariant: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textDisabled: Color,
    val isDark: Boolean
)

val DarkAppColors = AppColors(
    background    = Color(0xFF080B10),
    surface       = Color(0xFF0F1319),
    surface2      = Color(0xFF171D27),
    outline       = Color(0xFF252D3A),
    outlineVariant = Color(0xFF1C2432),
    textPrimary   = Color(0xFFE8EAF0),
    textSecondary = Color(0xFF8C96A6),
    textDisabled  = Color(0xFF4A5262),
    isDark        = true
)

val LightAppColors = AppColors(
    background    = Color(0xFFF0F2F8),
    surface       = Color(0xFFFFFFFF),
    surface2      = Color(0xFFE8ECF5),
    outline       = Color(0xFFC0C6D8),
    outlineVariant = Color(0xFFD4D9E8),
    textPrimary   = Color(0xFF1A1E2E),
    textSecondary = Color(0xFF505878),
    textDisabled  = Color(0xFF8E93A8),
    isDark        = false
)

/** CompositionLocal that provides the current [AppColors] to the entire tree. */
val LocalAppColors = compositionLocalOf { DarkAppColors }
