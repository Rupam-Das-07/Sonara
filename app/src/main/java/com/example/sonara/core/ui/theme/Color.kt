package com.example.sonara.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.sonara.domain.model.TrackSource

/**
 * Raw Sonara brand color palette as frozen in DESIGN_SYSTEM_ANDROID.md §2.1.
 */
object SonaraPalette {
    // Dark Theme (Petrol Foundation)
    val PetrolCanvas = Color(0xFF071A1C)
    val PetrolElevatedSurface = Color(0xFF0F2426)
    val PetrolSecondarySurface = Color(0xFF152F31)
    val BonePrimaryText = Color(0xFFE7E1D6)
    val BoneSecondaryText = Color(0xFFA8A297)
    val PetrolBorder = Color(0xFF264043)
    val OxideAccent = Color(0xFFA25A3A)
    val OxideAccentSoft = Color(0xFF7C4A2F)
    val OxideAccentContainerDark = Color(0xFF2E1C15)

    // Light Theme (Bone Foundation)
    val BoneCanvas = Color(0xFFF6F2EA)
    val BoneElevatedSurface = Color(0xFFECE6DA)
    val BoneSecondarySurface = Color(0xFFE2D8CF)
    val DarkPrimaryText = Color(0xFF1B1F1E)
    val DarkSecondaryText = Color(0xFF5B5A53)
    val BoneBorder = Color(0xFFD2CCC1)
    val OxideAccentLight = Color(0xFFA25A3A)
    val AccentSoftLight = Color(0xFF7C8862)
    val OxideAccentContainerLight = Color(0xFFEBD8CF)

    // Shared Contrast-Safe Foreground Tokens on Oxide (#A25A3A)
    val OnAccentBone = Color(0xFFF6F2EA)
    val OnAccentWhite = Color(0xFFFFFFFF)

    // Semantic Status Colors (DESIGN_SYSTEM_ANDROID.md §2.2)
    val SuccessDark = Color(0xFF3D7A5A)
    val SuccessLight = Color(0xFF2E6B4B)
    val WarningDark = Color(0xFFC4842E)
    val WarningLight = Color(0xFF9C6318)
    val ErrorDark = Color(0xFFC04D44)
    val ErrorLight = Color(0xFFA63A32)

    // Source Attribution Badge Colors (YouTube Music & SoundCloud)
    val YoutubeBadgeContainerDark = Color(0xFF142E22)
    val YoutubeBadgeTextDark = Color(0xFF76C99B)
    val YoutubeBadgeContainerLight = Color(0xFFE2EFE7)
    val YoutubeBadgeTextLight = Color(0xFF1E5B3A)

    val SoundcloudBadgeContainerDark = Color(0xFF361E12)
    val SoundcloudBadgeTextDark = Color(0xFFFFA366)
    val SoundcloudBadgeContainerLight = Color(0xFFFBEADB)
    val SoundcloudBadgeTextLight = Color(0xFFA64612)
}

/**
 * Semantic color contract for Sonara Android.
 * Single source of truth for all UI theming.
 */
@Immutable
data class SonaraColors(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val disabledText: Color,
    val divider: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentContainer: Color,
    val onAccent: Color,
    val playbackActive: Color,
    val playbackBuffering: Color,
    val playbackUnavailable: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val isDark: Boolean,
    val favoriteActive: Color = if (isDark) Color(0xFFFF6B81) else Color(0xFFE11D48),
    // Material 3 Surface Container Hierarchy
    val surfaceContainerLowest: Color = background,
    val surfaceContainerLow: Color = surface,
    val surfaceContainer: Color = surface,
    val surfaceContainerHigh: Color = surfaceVariant,
    val surfaceContainerHighest: Color = surfaceVariant,
    val surfaceDim: Color = background,
    val surfaceBright: Color = surface,
    // Material 3 Secondary & Tertiary Roles
    val secondaryContainer: Color = accentContainer,
    val onSecondaryContainer: Color = onAccent,
    val tertiary: Color = accentSoft,
    val onTertiary: Color = onAccent,
    val tertiaryContainer: Color = accentContainer,
    val onTertiaryContainer: Color = onAccent,
    // Material 3 Error Roles
    val errorContainer: Color = if (isDark) Color(0xFF491815) else Color(0xFFF9DEDC),
    val onErrorContainer: Color = if (isDark) Color(0xFFFFDAD6) else Color(0xFF410E0B),
    // Material 3 Inverse & Scrim Roles
    val inverseSurface: Color = primaryText,
    val inverseOnSurface: Color = background,
    val inversePrimary: Color = if (isDark) accentSoft else accent,
    val scrim: Color = Color(0xFF000000),
    val outlineVariant: Color = divider.copy(alpha = if (isDark) 0.55f else 0.45f)
) {
    /**
     * Derives complete, authoritative Material 3 ColorScheme directly from SonaraColors,
     * ensuring all 36 M3 roles are explicitly mapped without fallback to baseline purple.
     */
    fun toMaterialColorScheme(): ColorScheme {
        return if (isDark) {
            darkColorScheme(
                primary = accent,
                onPrimary = onAccent,
                primaryContainer = accentContainer,
                onPrimaryContainer = onAccent,
                inversePrimary = inversePrimary,
                secondary = accentSoft,
                onSecondary = onAccent,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                tertiary = tertiary,
                onTertiary = onTertiary,
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = onTertiaryContainer,
                background = background,
                onBackground = primaryText,
                surface = surface,
                onSurface = primaryText,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = secondaryText,
                surfaceTint = accent,
                inverseSurface = inverseSurface,
                inverseOnSurface = inverseOnSurface,
                error = error,
                onError = SonaraPalette.OnAccentBone,
                errorContainer = errorContainer,
                onErrorContainer = onErrorContainer,
                outline = divider,
                outlineVariant = outlineVariant,
                scrim = scrim,
                surfaceBright = surfaceBright,
                surfaceDim = surfaceDim,
                surfaceContainer = surfaceContainer,
                surfaceContainerHigh = surfaceContainerHigh,
                surfaceContainerHighest = surfaceContainerHighest,
                surfaceContainerLow = surfaceContainerLow,
                surfaceContainerLowest = surfaceContainerLowest
            )
        } else {
            lightColorScheme(
                primary = accent,
                onPrimary = onAccent,
                primaryContainer = accentContainer,
                onPrimaryContainer = SonaraPalette.DarkPrimaryText,
                inversePrimary = inversePrimary,
                secondary = accentSoft,
                onSecondary = onAccent,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                tertiary = tertiary,
                onTertiary = onTertiary,
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = onTertiaryContainer,
                background = background,
                onBackground = primaryText,
                surface = surface,
                onSurface = primaryText,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = secondaryText,
                surfaceTint = accent,
                inverseSurface = inverseSurface,
                inverseOnSurface = inverseOnSurface,
                error = error,
                onError = SonaraPalette.OnAccentWhite,
                errorContainer = errorContainer,
                onErrorContainer = onErrorContainer,
                outline = divider,
                outlineVariant = outlineVariant,
                scrim = scrim,
                surfaceBright = surfaceBright,
                surfaceDim = surfaceDim,
                surfaceContainer = surfaceContainer,
                surfaceContainerHigh = surfaceContainerHigh,
                surfaceContainerHighest = surfaceContainerHighest,
                surfaceContainerLow = surfaceContainerLow,
                surfaceContainerLowest = surfaceContainerLowest
            )
        }
    }
}

val DarkSonaraColors = SonaraColors(
    background = SonaraPalette.PetrolCanvas,
    surface = SonaraPalette.PetrolElevatedSurface,
    surfaceVariant = SonaraPalette.PetrolSecondarySurface,
    primaryText = SonaraPalette.BonePrimaryText,
    secondaryText = SonaraPalette.BoneSecondaryText,
    disabledText = SonaraPalette.BonePrimaryText.copy(alpha = 0.38f),
    divider = SonaraPalette.PetrolBorder,
    accent = SonaraPalette.OxideAccent,
    accentSoft = SonaraPalette.OxideAccentSoft,
    accentContainer = SonaraPalette.OxideAccentContainerDark,
    onAccent = SonaraPalette.OnAccentBone,
    playbackActive = SonaraPalette.OxideAccent,
    playbackBuffering = SonaraPalette.OxideAccent.copy(alpha = 0.65f),
    playbackUnavailable = SonaraPalette.ErrorDark,
    success = SonaraPalette.SuccessDark,
    warning = SonaraPalette.WarningDark,
    error = SonaraPalette.ErrorDark,
    isDark = true,
    favoriteActive = Color(0xFFFF6B81),
    surfaceContainerLowest = SonaraPalette.PetrolCanvas,
    surfaceContainerLow = SonaraPalette.PetrolElevatedSurface,
    surfaceContainer = SonaraPalette.PetrolElevatedSurface,
    surfaceContainerHigh = SonaraPalette.PetrolSecondarySurface,
    surfaceContainerHighest = Color(0xFF1D3B3E),
    surfaceDim = SonaraPalette.PetrolCanvas,
    surfaceBright = SonaraPalette.PetrolSecondarySurface,
    secondaryContainer = SonaraPalette.OxideAccentContainerDark,
    onSecondaryContainer = SonaraPalette.OnAccentBone,
    tertiary = SonaraPalette.OxideAccentSoft,
    onTertiary = SonaraPalette.OnAccentBone,
    tertiaryContainer = SonaraPalette.OxideAccentContainerDark,
    onTertiaryContainer = SonaraPalette.OnAccentBone
)

val LightSonaraColors = SonaraColors(
    background = SonaraPalette.BoneCanvas,
    surface = SonaraPalette.BoneElevatedSurface,
    surfaceVariant = SonaraPalette.BoneSecondarySurface,
    primaryText = SonaraPalette.DarkPrimaryText,
    secondaryText = SonaraPalette.DarkSecondaryText,
    disabledText = SonaraPalette.DarkPrimaryText.copy(alpha = 0.38f),
    divider = SonaraPalette.BoneBorder,
    accent = SonaraPalette.OxideAccentLight,
    accentSoft = SonaraPalette.AccentSoftLight,
    accentContainer = SonaraPalette.OxideAccentContainerLight,
    onAccent = SonaraPalette.OnAccentWhite,
    playbackActive = SonaraPalette.OxideAccentLight,
    playbackBuffering = SonaraPalette.OxideAccentLight.copy(alpha = 0.65f),
    playbackUnavailable = SonaraPalette.ErrorLight,
    success = SonaraPalette.SuccessLight,
    warning = SonaraPalette.WarningLight,
    error = SonaraPalette.ErrorLight,
    isDark = false,
    favoriteActive = Color(0xFFE11D48),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = SonaraPalette.BoneCanvas,
    surfaceContainer = SonaraPalette.BoneElevatedSurface,
    surfaceContainerHigh = SonaraPalette.BoneSecondarySurface,
    surfaceContainerHighest = Color(0xFFD8CEBF),
    surfaceDim = SonaraPalette.BoneElevatedSurface,
    surfaceBright = Color(0xFFFFFFFF),
    secondaryContainer = SonaraPalette.OxideAccentContainerLight,
    onSecondaryContainer = SonaraPalette.DarkPrimaryText,
    tertiary = SonaraPalette.AccentSoftLight,
    onTertiary = SonaraPalette.OnAccentWhite,
    tertiaryContainer = SonaraPalette.OxideAccentContainerLight,
    onTertiaryContainer = SonaraPalette.DarkPrimaryText
)

val LocalSonaraColors = compositionLocalOf { DarkSonaraColors }

/**
 * Theme-aware colors for song source attribution badges.
 * Ensures consistent, contrast-safe styling across dark and light themes.
 */
@Immutable
data class SourceBadgeColors(
    val container: Color,
    val text: Color
)

object SourceBadgeTheme {
    fun colorsFor(source: TrackSource, isDark: Boolean): SourceBadgeColors = when (source) {
        TrackSource.YOUTUBE_MUSIC -> if (isDark) {
            SourceBadgeColors(
                container = SonaraPalette.YoutubeBadgeContainerDark,
                text = SonaraPalette.YoutubeBadgeTextDark
            )
        } else {
            SourceBadgeColors(
                container = SonaraPalette.YoutubeBadgeContainerLight,
                text = SonaraPalette.YoutubeBadgeTextLight
            )
        }
        TrackSource.SOUNDCLOUD -> if (isDark) {
            SourceBadgeColors(
                container = SonaraPalette.SoundcloudBadgeContainerDark,
                text = SonaraPalette.SoundcloudBadgeTextDark
            )
        } else {
            SourceBadgeColors(
                container = SonaraPalette.SoundcloudBadgeContainerLight,
                text = SonaraPalette.SoundcloudBadgeTextLight
            )
        }
    }
}
