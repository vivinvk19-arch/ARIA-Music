
package com.devxrohan.smusic.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

/**
 * ARIA minimal theme configuration.
 * Obsidian background, graphite surfaces, ivory text and sage accents.
 */
data class ThemePreset(
    val id: String,
    val displayName: String,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceElevated2: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val secondaryAccent: Color = accent
)

object ThemePresets {

    private fun dark(
        id: String,
        name: String,
        bg: Long,
        surf: Long,
        elev: Long,
        elev2: Long,
        accent: Long
    ) = ThemePreset(
        id = id,
        displayName = name,
        isDark = true,
        background = Color(bg),
        surface = Color(surf),
        surfaceElevated = Color(elev),
        surfaceElevated2 = Color(elev2),
        textPrimary = Color(0xFFF2F2F0),
        textSecondary = Color(0xFFB4B5B0),
        textTertiary = Color(0xFF858780),
        accent = Color(accent)
    )

    /** ARIA's default minimal dark theme. */
    val SMUSIC_DEFAULT = dark(
        id = "smusic_default",
        name = "ARIA",
        bg = 0xFF101114,
        surf = 0xFF22242A,
        elev = 0xFF2B2D34,
        elev2 = 0xFF343740,
        accent = 0xFFA6B8A0
    ).copy(
        secondaryAccent = Color(0xFFA6B8A0)
    )

    val AMOLED = dark("aria_amoled", "AMOLED", 0xFF000000, 0xFF000000, 0xFF121212, 0xFF202020, 0xFFB9A5FF)
    val OCEAN = dark("aria_ocean", "Ocean", 0xFF071521, 0xFF102535, 0xFF193548, 0xFF24495D, 0xFF76D7FF)
    val DARK = listOf(SMUSIC_DEFAULT, AMOLED, OCEAN)

    val LIGHT = emptyList<ThemePreset>()

    val ALL = DARK + LIGHT

    fun fromId(id: String?): ThemePreset =
        ALL.firstOrNull { it.id == id } ?: SMUSIC_DEFAULT
}

/**
 * Maps ARIA's theme colors to Material 3 ColorScheme.
 */
fun ThemePreset.toColorScheme(): androidx.compose.material3.ColorScheme {
    val onAccent =
        if (accent.luminance() > 0.5f) Color.Black else Color.White

    val onSecondaryAccent =
        if (secondaryAccent.luminance() > 0.5f) Color.Black else Color.White

    return androidx.compose.material3.ColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accent.copy(alpha = 0.24f).compositeOver(surface),
        onPrimaryContainer = textPrimary,
        inversePrimary = accent,

        secondary = secondaryAccent,
        onSecondary = onSecondaryAccent,
        secondaryContainer = surfaceElevated,
        onSecondaryContainer = textPrimary,

        tertiary = secondaryAccent,
        onTertiary = onSecondaryAccent,
        tertiaryContainer = surfaceElevated2,
        onTertiaryContainer = textPrimary,

        background = background,
        onBackground = textPrimary,

        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = textSecondary,
        surfaceTint = accent,

        inverseSurface = textPrimary,
        inverseOnSurface = surface,

        error = Color(0xFFCF6679),
        onError = Color.White,
        errorContainer = Color(0xFF4A0E16),
        onErrorContainer = Color(0xFFFFDAD9),

        outline = textTertiary,
        outlineVariant = textTertiary.copy(alpha = 0.4f),
        scrim = Color.Black,

        surfaceBright = surfaceElevated2,
        surfaceDim = background,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceElevated,
        surfaceContainerHighest = surfaceElevated2,
        surfaceContainerLow = background,
        surfaceContainerLowest = background
    )
}
