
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
    val MIDNIGHT = dark("aria_midnight", "Midnight", 0xFF100D1C, 0xFF211B35, 0xFF2C2545, 0xFF3A3059, 0xFFC2ADFF)
    val FOREST = dark("aria_forest", "Forest", 0xFF0C1711, 0xFF182A20, 0xFF243C2D, 0xFF31513B, 0xFFA9E4AA)
    val SUNSET = dark("aria_sunset", "Sunset", 0xFF1B100E, 0xFF30211C, 0xFF40302A, 0xFF563D32, 0xFFFFBB8D)
    val ROSE = dark("aria_rose", "Rose", 0xFF190F18, 0xFF30202F, 0xFF402D40, 0xFF513B51, 0xFFFFB7D5)
    val GOLD = dark("aria_gold", "Gold", 0xFF17140D, 0xFF292417, 0xFF393123, 0xFF4A3F2C, 0xFFF5D17E)
    val ICE = dark("aria_ice", "Ice", 0xFF11181D, 0xFF202E37, 0xFF2A3B46, 0xFF354C5A, 0xFFB9DCEB)
    val CRIMSON = dark("aria_crimson", "Crimson", 0xFF180B10, 0xFF2C1821, 0xFF42232E, 0xFF54313C, 0xFFFFA5AB)

    val DARK = listOf(SMUSIC_DEFAULT, AMOLED, OCEAN, MIDNIGHT, FOREST, SUNSET, ROSE, GOLD, ICE, CRIMSON)

    private fun light(id: String, name: String, bg: Long, surf: Long, elev: Long, elev2: Long, accent: Long) =
        ThemePreset(id, name, false, Color(bg), Color(surf), Color(elev), Color(elev2),
            Color(0xFF191B20), Color(0xFF414750), Color(0xFF666B74), Color(accent))

    val PEARL = light("aria_pearl", "Pearl", 0xFFF8F8F5, 0xFFFFFFFF, 0xFFECEDE8, 0xFFE0E2DC, 0xFF35674F)
    val LAVENDER = light("aria_lavender", "Lavender", 0xFFF8F5FF, 0xFFFFFFFF, 0xFFECE6FA, 0xFFE1D8F5, 0xFF6546A4)
    val SAND = light("aria_sand", "Sand", 0xFFFFF8E9, 0xFFFFFCF5, 0xFFF3E7D4, 0xFFE9D9C0, 0xFF865319)
    val LIGHT = listOf(PEARL, LAVENDER, SAND)

    val ALL = DARK + LIGHT

    fun fromId(id: String?): ThemePreset =
        ALL.firstOrNull { it.id == id } ?: SMUSIC_DEFAULT
}

/**
 * Maps ARIA's theme colors to Material 3 ColorScheme.
 */
fun ThemePreset.toColorScheme(): androidx.compose.material3.ColorScheme {
    val onAccent =
        if (accent.luminance() > 0.179f) Color.Black else Color.White

    val onSecondaryAccent =
        if (secondaryAccent.luminance() > 0.179f) Color.Black else Color.White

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

        error = if (isDark) Color(0xFFFFB4AB) else Color(0xFFBA1A1A),
        onError = if (isDark) Color(0xFF690005) else Color.White,
        errorContainer = if (isDark) Color(0xFF4A0E16) else Color(0xFFFFDAD9),
        onErrorContainer = if (isDark) Color(0xFFFFDAD9) else Color(0xFF410002),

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
