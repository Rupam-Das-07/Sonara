package com.example.sonara.core.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.example.sonara.domain.model.ColorPalette

/**
 * Centralized registry of Sonara's sixteen curated color palettes.
 *
 * Each preset defines coordinated Light and Dark [SonaraColors] and [SonaraMaterials]
 * that adhere to WCAG 2.1 AA contrast requirements and preserve semantic status tokens.
 */
object SonaraPalettePresets {

    // ─── 1. Ocean Blue (Marine & Cyan) ──────────────────────────────────────────

    val DarkOceanBlueColors = SonaraColors(
        background = Color(0xFF0A1624),
        surface = Color(0xFF102235),
        surfaceVariant = Color(0xFF183049),
        primaryText = Color(0xFFF0F6FC),
        secondaryText = Color(0xFF94A3B8),
        disabledText = Color(0xFFF0F6FC).copy(alpha = 0.38f),
        divider = Color(0xFF1E3A5F),
        accent = Color(0xFF38BDF8),
        accentSoft = Color(0xFF7DD3FC),
        accentContainer = Color(0xFF0C3B5E),
        onAccent = Color(0xFF082F49),
        playbackActive = Color(0xFF38BDF8),
        playbackBuffering = Color(0xFF38BDF8).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF07101B),
        surfaceContainerLow = Color(0xFF0D1D2E),
        surfaceContainer = Color(0xFF102235),
        surfaceContainerHigh = Color(0xFF142B43),
        surfaceContainerHighest = Color(0xFF1A3755),
        secondaryContainer = Color(0xFF0C3B5E),
        onSecondaryContainer = Color(0xFFBAE6FD)
    )

    val LightOceanBlueColors = SonaraColors(
        background = Color(0xFFF0F7FF),
        surface = Color(0xFFE0EFFE),
        surfaceVariant = Color(0xFFBAE6FD),
        primaryText = Color(0xFF0F172A),
        secondaryText = Color(0xFF475569),
        disabledText = Color(0xFF0F172A).copy(alpha = 0.38f),
        divider = Color(0xFFBFDBFE),
        accent = Color(0xFF0369A1), // Tuned for >=4.5:1 WCAG AA text contrast
        accentSoft = Color(0xFF0284C7),
        accentContainer = Color(0xFFE0F2FE),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFF0369A1),
        playbackBuffering = Color(0xFF0369A1).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFEAF4FE),
        surfaceContainer = Color(0xFFE0EFFE),
        surfaceContainerHigh = Color(0xFFD2E6FC),
        surfaceContainerHighest = Color(0xFFC3DCFA),
        secondaryContainer = Color(0xFFE0F2FE),
        onSecondaryContainer = Color(0xFF0F172A)
    )

    // ─── 2. Rose (Crimson & Coral Bloom) ────────────────────────────────────────

    val DarkRoseColors = SonaraColors(
        background = Color(0xFF1A0B12),
        surface = Color(0xFF28121D),
        surfaceVariant = Color(0xFF381928),
        primaryText = Color(0xFFFFF1F2),
        secondaryText = Color(0xFFBEA7AE),
        disabledText = Color(0xFFFFF1F2).copy(alpha = 0.38f),
        divider = Color(0xFF4A1E33),
        accent = Color(0xFFFB7185),
        accentSoft = Color(0xFFFDA4AF),
        accentContainer = Color(0xFF5C1528),
        onAccent = Color(0xFF4C0519),
        playbackActive = Color(0xFFFB7185),
        playbackBuffering = Color(0xFFFB7185).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF14080E),
        surfaceContainerLow = Color(0xFF210E17),
        surfaceContainer = Color(0xFF28121D),
        surfaceContainerHigh = Color(0xFF331725),
        surfaceContainerHighest = Color(0xFF401D2F),
        secondaryContainer = Color(0xFF5C1528),
        onSecondaryContainer = Color(0xFFFFD9E2)
    )

    val LightRoseColors = SonaraColors(
        background = Color(0xFFFFF5F6),
        surface = Color(0xFFFFE4E8),
        surfaceVariant = Color(0xFFFECDD6),
        primaryText = Color(0xFF1E0810),
        secondaryText = Color(0xFF6C4C54),
        disabledText = Color(0xFF1E0810).copy(alpha = 0.38f),
        divider = Color(0xFFFBCFE8),
        accent = Color(0xFFE11D48),
        accentSoft = Color(0xFFFB7185),
        accentContainer = Color(0xFFFFE4E6),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFFE11D48),
        playbackBuffering = Color(0xFFE11D48).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFFF0F2),
        surfaceContainer = Color(0xFFFFE4E8),
        surfaceContainerHigh = Color(0xFFFDD8DE),
        surfaceContainerHighest = Color(0xFFFACCD5),
        secondaryContainer = Color(0xFFFFE4E6),
        onSecondaryContainer = Color(0xFF1E0810)
    )

    // ─── 3. Forest Green (Pine & Sage) ──────────────────────────────────────────

    val DarkForestGreenColors = SonaraColors(
        background = Color(0xFF0A1710),
        surface = Color(0xFF11241A),
        surfaceVariant = Color(0xFF1A3326),
        primaryText = Color(0xFFF0FDF4),
        secondaryText = Color(0xFF8FA899),
        disabledText = Color(0xFFF0FDF4).copy(alpha = 0.38f),
        divider = Color(0xFF1F4733),
        accent = Color(0xFF34D399),
        accentSoft = Color(0xFF6EE7B7),
        accentContainer = Color(0xFF104429),
        onAccent = Color(0xFF022C17),
        playbackActive = Color(0xFF34D399),
        playbackBuffering = Color(0xFF34D399).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF07110B),
        surfaceContainerLow = Color(0xFF0D1E15),
        surfaceContainer = Color(0xFF11241A),
        surfaceContainerHigh = Color(0xFF162E21),
        surfaceContainerHighest = Color(0xFF1D3B2B),
        secondaryContainer = Color(0xFF104429),
        onSecondaryContainer = Color(0xFFA7F3D0)
    )

    val LightForestGreenColors = SonaraColors(
        background = Color(0xFFF4FAF5),
        surface = Color(0xFFE5F5E8),
        surfaceVariant = Color(0xFFD0EAD5),
        primaryText = Color(0xFF062312),
        secondaryText = Color(0xFF486351),
        disabledText = Color(0xFF062312).copy(alpha = 0.38f),
        divider = Color(0xFFBEE3C5),
        accent = Color(0xFF047857), // Tuned for >=4.5:1 WCAG AA text contrast
        accentSoft = Color(0xFF059669),
        accentContainer = Color(0xFFD1FAE5),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFF047857),
        playbackBuffering = Color(0xFF047857).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFEDF8EE),
        surfaceContainer = Color(0xFFE5F5E8),
        surfaceContainerHigh = Color(0xFFD9EEDD),
        surfaceContainerHighest = Color(0xFFCBE5D0),
        secondaryContainer = Color(0xFFD1FAE5),
        onSecondaryContainer = Color(0xFF062312)
    )

    // ─── 4. Lavender (Amethyst & Lilac) ─────────────────────────────────────────

    val DarkLavenderColors = SonaraColors(
        background = Color(0xFF120E1E),
        surface = Color(0xFF1C162E),
        surfaceVariant = Color(0xFF282040),
        primaryText = Color(0xFFF5F3FF),
        secondaryText = Color(0xFFA19BAF),
        disabledText = Color(0xFFF5F3FF).copy(alpha = 0.38f),
        divider = Color(0xFF3B2F5C),
        accent = Color(0xFFA78BFA),
        accentSoft = Color(0xFFC4B5FD),
        accentContainer = Color(0xFF3B246B),
        onAccent = Color(0xFF2E1065),
        playbackActive = Color(0xFFA78BFA),
        playbackBuffering = Color(0xFFA78BFA).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF0D0A16),
        surfaceContainerLow = Color(0xFF171226),
        surfaceContainer = Color(0xFF1C162E),
        surfaceContainerHigh = Color(0xFF241C3A),
        surfaceContainerHighest = Color(0xFF2E244B),
        secondaryContainer = Color(0xFF3B246B),
        onSecondaryContainer = Color(0xFFDDD6FE)
    )

    val LightLavenderColors = SonaraColors(
        background = Color(0xFFF8F6FF),
        surface = Color(0xFFEFEBFD),
        surfaceVariant = Color(0xFFE0D8FC),
        primaryText = Color(0xFF160B29),
        secondaryText = Color(0xFF594F6E),
        disabledText = Color(0xFF160B29).copy(alpha = 0.38f),
        divider = Color(0xFFDDD6FE),
        accent = Color(0xFF7C3AED),
        accentSoft = Color(0xFFA78BFA),
        accentContainer = Color(0xFFEDE9FE),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFF7C3AED),
        playbackBuffering = Color(0xFF7C3AED).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF4F0FE),
        surfaceContainer = Color(0xFFEFEBFD),
        surfaceContainerHigh = Color(0xFFE6E0FA),
        surfaceContainerHighest = Color(0xFFDCD4F7),
        secondaryContainer = Color(0xFFEDE9FE),
        onSecondaryContainer = Color(0xFF160B29)
    )

    // ─── 5. Midnight (Indigo & Obsidian) ────────────────────────────────────────

    val DarkMidnightColors = SonaraColors(
        background = Color(0xFF0B0F19),
        surface = Color(0xFF13192B),
        surfaceVariant = Color(0xFF1C253E),
        primaryText = Color(0xFFEEF2FF),
        secondaryText = Color(0xFF8E98B4),
        disabledText = Color(0xFFEEF2FF).copy(alpha = 0.38f),
        divider = Color(0xFF232E4E),
        accent = Color(0xFF818CF8),
        accentSoft = Color(0xFFA5B4FC),
        accentContainer = Color(0xFF1E2559),
        onAccent = Color(0xFF1E1B4B),
        playbackActive = Color(0xFF818CF8),
        playbackBuffering = Color(0xFF818CF8).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF070B13),
        surfaceContainerLow = Color(0xFF0F1423),
        surfaceContainer = Color(0xFF13192B),
        surfaceContainerHigh = Color(0xFF1A223A),
        surfaceContainerHighest = Color(0xFF222C4A),
        secondaryContainer = Color(0xFF1E2559),
        onSecondaryContainer = Color(0xFFC7D2FE)
    )

    val LightMidnightColors = SonaraColors(
        background = Color(0xFFF5F7FF),
        surface = Color(0xFFE8ECFD),
        surfaceVariant = Color(0xFFD8E0FA),
        primaryText = Color(0xFF0A0D1B),
        secondaryText = Color(0xFF4A526E),
        disabledText = Color(0xFF0A0D1B).copy(alpha = 0.38f),
        divider = Color(0xFFC7D2FE),
        accent = Color(0xFF4338CA),
        accentSoft = Color(0xFF6366F1),
        accentContainer = Color(0xFFE0E7FF),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFF4338CA),
        playbackBuffering = Color(0xFF4338CA).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFEFF2FE),
        surfaceContainer = Color(0xFFE8ECFD),
        surfaceContainerHigh = Color(0xFFDFE4FA),
        surfaceContainerHighest = Color(0xFFD4DCF7),
        secondaryContainer = Color(0xFFE0E7FF),
        onSecondaryContainer = Color(0xFF0A0D1B)
    )

    // ─── 6. AMOLED Black (True OLED Black Canvas) ───────────────────────────────

    val DarkAmoledBlackColors = SonaraColors(
        background = Color(0xFF000000), // True 100% black
        surface = Color(0xFF0D0D0D),
        surfaceVariant = Color(0xFF171717),
        primaryText = Color(0xFFF5F5F5),
        secondaryText = Color(0xFFA0A0A0),
        disabledText = Color(0xFFF5F5F5).copy(alpha = 0.38f),
        divider = Color(0xFF262626),
        accent = Color(0xFF38BDF8),
        accentSoft = Color(0xFF7DD3FC),
        accentContainer = Color(0xFF1A1A1A),
        onAccent = Color(0xFF000000),
        playbackActive = Color(0xFF38BDF8),
        playbackBuffering = Color(0xFF38BDF8).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF000000),
        surfaceContainerLow = Color(0xFF080808),
        surfaceContainer = Color(0xFF0D0D0D),
        surfaceContainerHigh = Color(0xFF141414),
        surfaceContainerHighest = Color(0xFF1E1E1E),
        secondaryContainer = Color(0xFF1A1A1A),
        onSecondaryContainer = Color(0xFFBAE6FD)
    )

    val LightAmoledBlackColors = SonaraColors(
        background = Color(0xFFFFFFFF),
        surface = Color(0xFFF5F5F5),
        surfaceVariant = Color(0xFFE5E5E5),
        primaryText = Color(0xFF171717),
        secondaryText = Color(0xFF525252),
        disabledText = Color(0xFF171717).copy(alpha = 0.38f),
        divider = Color(0xFFD4D4D4),
        accent = Color(0xFF0369A1), // Tuned for >=4.5:1 WCAG AA text contrast
        accentSoft = Color(0xFF0284C7),
        accentContainer = Color(0xFFE0F2FE),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFF0369A1),
        playbackBuffering = Color(0xFF0369A1).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFAFAFA),
        surfaceContainer = Color(0xFFF5F5F5),
        surfaceContainerHigh = Color(0xFFEEEEEE),
        surfaceContainerHighest = Color(0xFFE0E0E0),
        secondaryContainer = Color(0xFFE0F2FE),
        onSecondaryContainer = Color(0xFF171717)
    )

    // ─── 9. Peach Sunset (Peach, Coral & Warm Cream) ───────────────────────────

    val DarkPeachSunsetColors = SonaraColors(
        background = Color(0xFF1A100C),
        surface = Color(0xFF271813),
        surfaceVariant = Color(0xFF38231C),
        primaryText = Color(0xFFFFF4EE),
        secondaryText = Color(0xFFB89E94),
        disabledText = Color(0xFFFFF4EE).copy(alpha = 0.38f),
        divider = Color(0xFF4D3127),
        accent = Color(0xFFFF8A65),
        accentSoft = Color(0xFFFFAB91),
        accentContainer = Color(0xFF542516),
        onAccent = Color(0xFF3E1408),
        playbackActive = Color(0xFFFF8A65),
        playbackBuffering = Color(0xFFFF8A65).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF140B08),
        surfaceContainerLow = Color(0xFF20130E),
        surfaceContainer = Color(0xFF271813),
        surfaceContainerHigh = Color(0xFF321F19),
        surfaceContainerHighest = Color(0xFF3E2720),
        secondaryContainer = Color(0xFF542516),
        onSecondaryContainer = Color(0xFFFFDBCF)
    )

    val LightPeachSunsetColors = SonaraColors(
        background = Color(0xFFFFF7F2),
        surface = Color(0xFFFCEAE1),
        surfaceVariant = Color(0xFFF8D8CB),
        primaryText = Color(0xFF2D160E),
        secondaryText = Color(0xFF7A5243),
        disabledText = Color(0xFF2D160E).copy(alpha = 0.38f),
        divider = Color(0xFFF0C4B2),
        accent = Color(0xFFC2410C), // Tuned for >=4.5:1 WCAG AA text contrast
        accentSoft = Color(0xFFEA580C),
        accentContainer = Color(0xFFFFDBCF),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFFC2410C),
        playbackBuffering = Color(0xFFC2410C).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFFF1EB),
        surfaceContainer = Color(0xFFFCEAE1),
        surfaceContainerHigh = Color(0xFFF6DFD4),
        surfaceContainerHighest = Color(0xFFF0D4C7),
        secondaryContainer = Color(0xFFFFDBCF),
        onSecondaryContainer = Color(0xFF2D160E)
    )

    // ─── 10. Burgundy (Wine, Plum & Muted Gold) ─────────────────────────────────

    val DarkBurgundyColors = SonaraColors(
        background = Color(0xFF160A0F),
        surface = Color(0xFF231018),
        surfaceVariant = Color(0xFF341824),
        primaryText = Color(0xFFFDEEF4),
        secondaryText = Color(0xFFB294A0),
        disabledText = Color(0xFFFDEEF4).copy(alpha = 0.38f),
        divider = Color(0xFF4A2234),
        accent = Color(0xFFE59866),
        accentSoft = Color(0xFFF0B27A),
        accentContainer = Color(0xFF521A30),
        onAccent = Color(0xFF3B1A00),
        playbackActive = Color(0xFFE59866),
        playbackBuffering = Color(0xFFE59866).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF10070B),
        surfaceContainerLow = Color(0xFF1C0D13),
        surfaceContainer = Color(0xFF231018),
        surfaceContainerHigh = Color(0xFF2D141F),
        surfaceContainerHighest = Color(0xFF3A1B28),
        secondaryContainer = Color(0xFF521A30),
        onSecondaryContainer = Color(0xFFFFD9E4)
    )

    val LightBurgundyColors = SonaraColors(
        background = Color(0xFFFDF4F7),
        surface = Color(0xFFF8E4EB),
        surfaceVariant = Color(0xFFEFCDDB),
        primaryText = Color(0xFF250914),
        secondaryText = Color(0xFF6E4353),
        disabledText = Color(0xFF250914).copy(alpha = 0.38f),
        divider = Color(0xFFE2B3C6),
        accent = Color(0xFF8A1C44),
        accentSoft = Color(0xFFB8325E),
        accentContainer = Color(0xFFFFD9E4),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFF8A1C44),
        playbackBuffering = Color(0xFF8A1C44).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFCEDF2),
        surfaceContainer = Color(0xFFF8E4EB),
        surfaceContainerHigh = Color(0xFFF2D9E2),
        surfaceContainerHighest = Color(0xFFEBCFD9),
        secondaryContainer = Color(0xFFFFD9E4),
        onSecondaryContainer = Color(0xFF250914)
    )

    // ─── 11. Arctic Teal (Teal, Aqua & Mint) ────────────────────────────────────

    val DarkArcticTealColors = SonaraColors(
        background = Color(0xFF071718),
        surface = Color(0xFF0D2224),
        surfaceVariant = Color(0xFF143134),
        primaryText = Color(0xFFECFEFF),
        secondaryText = Color(0xFF86A5A8),
        disabledText = Color(0xFFECFEFF).copy(alpha = 0.38f),
        divider = Color(0xFF1E474B),
        accent = Color(0xFF2DD4BF),
        accentSoft = Color(0xFF5EEAD4),
        accentContainer = Color(0xFF0E3D3F),
        onAccent = Color(0xFF042F2E),
        playbackActive = Color(0xFF2DD4BF),
        playbackBuffering = Color(0xFF2DD4BF).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF051112),
        surfaceContainerLow = Color(0xFF0A1C1D),
        surfaceContainer = Color(0xFF0D2224),
        surfaceContainerHigh = Color(0xFF122C2E),
        surfaceContainerHighest = Color(0xFF18383B),
        secondaryContainer = Color(0xFF0E3D3F),
        onSecondaryContainer = Color(0xFF99F6E4)
    )

    val LightArcticTealColors = SonaraColors(
        background = Color(0xFFF0FDFA),
        surface = Color(0xFFCCFBF1),
        surfaceVariant = Color(0xFF99F6E4),
        primaryText = Color(0xFF0A2322),
        secondaryText = Color(0xFF376664),
        disabledText = Color(0xFF0A2322).copy(alpha = 0.38f),
        divider = Color(0xFF5EEAD4),
        accent = Color(0xFF0F766E), // Tuned for >=4.5:1 WCAG AA text contrast
        accentSoft = Color(0xFF0D9488),
        accentContainer = Color(0xFFCCFBF1),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFF0F766E),
        playbackBuffering = Color(0xFF0F766E).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFE6FAF6),
        surfaceContainer = Color(0xFFCCFBF1),
        surfaceContainerHigh = Color(0xFFB5F3E7),
        surfaceContainerHighest = Color(0xFFA2EBDD),
        secondaryContainer = Color(0xFFCCFBF1),
        onSecondaryContainer = Color(0xFF0A2322)
    )

    // ─── 12. Mocha (Coffee, Sand & Chocolate) ───────────────────────────────────

    val DarkMochaColors = SonaraColors(
        background = Color(0xFF14100D),
        surface = Color(0xFF201A16),
        surfaceVariant = Color(0xFF2E2520),
        primaryText = Color(0xFFF7F2EE),
        secondaryText = Color(0xFFA89B92),
        disabledText = Color(0xFFF7F2EE).copy(alpha = 0.38f),
        divider = Color(0xFF42362F),
        accent = Color(0xFFD4A373),
        accentSoft = Color(0xFFE6CCB2),
        accentContainer = Color(0xFF4A3528),
        onAccent = Color(0xFF2B170B),
        playbackActive = Color(0xFFD4A373),
        playbackBuffering = Color(0xFFD4A373).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF0F0C0A),
        surfaceContainerLow = Color(0xFF1A1512),
        surfaceContainer = Color(0xFF201A16),
        surfaceContainerHigh = Color(0xFF28211C),
        surfaceContainerHighest = Color(0xFF332B25),
        secondaryContainer = Color(0xFF4A3528),
        onSecondaryContainer = Color(0xFFE6CCB2)
    )

    val LightMochaColors = SonaraColors(
        background = Color(0xFFFAF6F0),
        surface = Color(0xFFEFE7DC),
        surfaceVariant = Color(0xFFDFD3C3),
        primaryText = Color(0xFF231A14),
        secondaryText = Color(0xFF68564B),
        disabledText = Color(0xFF231A14).copy(alpha = 0.38f),
        divider = Color(0xFFCFBFA9),
        accent = Color(0xFF7F5539),
        accentSoft = Color(0xFF9C6644),
        accentContainer = Color(0xFFE6CCB2),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFF7F5539),
        playbackBuffering = Color(0xFF7F5539).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF6EFE6),
        surfaceContainer = Color(0xFFEFE7DC),
        surfaceContainerHigh = Color(0xFFE7DCCE),
        surfaceContainerHighest = Color(0xFFDDD0C1),
        secondaryContainer = Color(0xFFE6CCB2),
        onSecondaryContainer = Color(0xFF231A14)
    )

    // ─── 13. Golden Hour (Gold, Amber & Honey) ──────────────────────────────────

    val DarkGoldenHourColors = SonaraColors(
        background = Color(0xFF171207),
        surface = Color(0xFF241C0C),
        surfaceVariant = Color(0xFF342913),
        primaryText = Color(0xFFFFFBEB),
        secondaryText = Color(0xFFB8A682),
        disabledText = Color(0xFFFFFBEB).copy(alpha = 0.38f),
        divider = Color(0xFF4D3C1D),
        accent = Color(0xFFFBBF24),
        accentSoft = Color(0xFFFCD34D),
        accentContainer = Color(0xFF543E08),
        onAccent = Color(0xFF382302),
        playbackActive = Color(0xFFFBBF24),
        playbackBuffering = Color(0xFFFBBF24).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF120E05),
        surfaceContainerLow = Color(0xFF1C1609),
        surfaceContainer = Color(0xFF241C0C),
        surfaceContainerHigh = Color(0xFF2E2410),
        surfaceContainerHighest = Color(0xFF3B2E15),
        secondaryContainer = Color(0xFF543E08),
        onSecondaryContainer = Color(0xFFFEF3C7)
    )

    val LightGoldenHourColors = SonaraColors(
        background = Color(0xFFFEFCE8),
        surface = Color(0xFFFEF3C7),
        surfaceVariant = Color(0xFFFDE68A),
        primaryText = Color(0xFF271C04),
        secondaryText = Color(0xFF6E561C),
        disabledText = Color(0xFF271C04).copy(alpha = 0.38f),
        divider = Color(0xFFFCD34D),
        accent = Color(0xFFB45309),
        accentSoft = Color(0xFFD97706),
        accentContainer = Color(0xFFFEF3C7),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFFB45309),
        playbackBuffering = Color(0xFFB45309).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFFF9DB),
        surfaceContainer = Color(0xFFFEF3C7),
        surfaceContainerHigh = Color(0xFFFCE9B1),
        surfaceContainerHighest = Color(0xFFF9DF9C),
        secondaryContainer = Color(0xFFFEF3C7),
        onSecondaryContainer = Color(0xFF271C04)
    )

    // ─── 14. Cherry Cola (Cherry Red, Cola Brown & Cream) ───────────────────────

    val DarkCherryColaColors = SonaraColors(
        background = Color(0xFF180B0D),
        surface = Color(0xFF261215),
        surfaceVariant = Color(0xFF371B20),
        primaryText = Color(0xFFFFF0F2),
        secondaryText = Color(0xFFBA9AA0),
        disabledText = Color(0xFFFFF0F2).copy(alpha = 0.38f),
        divider = Color(0xFF4E262E),
        accent = Color(0xFFFF4D6D),
        accentSoft = Color(0xFFFF758F),
        accentContainer = Color(0xFF591322),
        onAccent = Color(0xFF3B030E),
        playbackActive = Color(0xFFFF4D6D),
        playbackBuffering = Color(0xFFFF4D6D).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF12080A),
        surfaceContainerLow = Color(0xFF1E0E10),
        surfaceContainer = Color(0xFF261215),
        surfaceContainerHigh = Color(0xFF31171B),
        surfaceContainerHighest = Color(0xFF3E1E23),
        secondaryContainer = Color(0xFF591322),
        onSecondaryContainer = Color(0xFFFFCCD5)
    )

    val LightCherryColaColors = SonaraColors(
        background = Color(0xFFFFF5F5),
        surface = Color(0xFFFFE3E3),
        surfaceVariant = Color(0xFFFFC9C9),
        primaryText = Color(0xFF2B0A10),
        secondaryText = Color(0xFF733F47),
        disabledText = Color(0xFF2B0A10).copy(alpha = 0.38f),
        divider = Color(0xFFFFA8A8),
        accent = Color(0xFFC9184A),
        accentSoft = Color(0xFFFF4D6D),
        accentContainer = Color(0xFFFFCCD5),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFFC9184A),
        playbackBuffering = Color(0xFFC9184A).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFFEDED),
        surfaceContainer = Color(0xFFFFE3E3),
        surfaceContainerHigh = Color(0xFFFFD5D5),
        surfaceContainerHighest = Color(0xFFFFC5C5),
        secondaryContainer = Color(0xFFFFCCD5),
        onSecondaryContainer = Color(0xFF2B0A10)
    )

    // ─── 15. Citrus Grove (Lime, Chartreuse & Olive) ────────────────────────────

    val DarkCitrusGroveColors = SonaraColors(
        background = Color(0xFF111608),
        surface = Color(0xFF1B230E),
        surfaceVariant = Color(0xFF273315),
        primaryText = Color(0xFFF7FEE7),
        secondaryText = Color(0xFF9EAC83),
        disabledText = Color(0xFFF7FEE7).copy(alpha = 0.38f),
        divider = Color(0xFF394C1F),
        accent = Color(0xFFA3E635),
        accentSoft = Color(0xFFBEF264),
        accentContainer = Color(0xFF2D420A),
        onAccent = Color(0xFF1A2E05),
        playbackActive = Color(0xFFA3E635),
        playbackBuffering = Color(0xFFA3E635).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF0C1005),
        surfaceContainerLow = Color(0xFF151C0A),
        surfaceContainer = Color(0xFF1B230E),
        surfaceContainerHigh = Color(0xFF222C12),
        surfaceContainerHighest = Color(0xFF2C3917),
        secondaryContainer = Color(0xFF2D420A),
        onSecondaryContainer = Color(0xFFD9F99D)
    )

    val LightCitrusGroveColors = SonaraColors(
        background = Color(0xFFF7FEE7),
        surface = Color(0xFFECFCCB),
        surfaceVariant = Color(0xFFD9F99D),
        primaryText = Color(0xFF142205),
        secondaryText = Color(0xFF465B20),
        disabledText = Color(0xFF142205).copy(alpha = 0.38f),
        divider = Color(0xFFBEF264),
        accent = Color(0xFF4D7C0F),
        accentSoft = Color(0xFF65A30D),
        accentContainer = Color(0xFFD9F99D),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFF4D7C0F),
        playbackBuffering = Color(0xFF4D7C0F).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF2FDE0),
        surfaceContainer = Color(0xFFECFCCB),
        surfaceContainerHigh = Color(0xFFE2F9B8),
        surfaceContainerHighest = Color(0xFFD5F4A3),
        secondaryContainer = Color(0xFFD9F99D),
        onSecondaryContainer = Color(0xFF142205)
    )

    // ─── 16. Aurora Borealis (Emerald, Teal & Violet) ───────────────────────────

    val DarkAuroraBorealisColors = SonaraColors(
        background = Color(0xFF08131A),
        surface = Color(0xFF0F1E28),
        surfaceVariant = Color(0xFF172A38),
        primaryText = Color(0xFFF0FDFA),
        secondaryText = Color(0xFF8FA8B4),
        disabledText = Color(0xFFF0FDFA).copy(alpha = 0.38f),
        divider = Color(0xFF223E52),
        accent = Color(0xFF2DD4BF),
        accentSoft = Color(0xFFA78BFA),
        accentContainer = Color(0xFF103B42),
        onAccent = Color(0xFF042F2E),
        playbackActive = Color(0xFF2DD4BF),
        playbackBuffering = Color(0xFF2DD4BF).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorDark,
        success = SonaraPalette.SuccessDark,
        warning = SonaraPalette.WarningDark,
        error = SonaraPalette.ErrorDark,
        isDark = true,
        surfaceContainerLowest = Color(0xFF050E13),
        surfaceContainerLow = Color(0xFF0B171F),
        surfaceContainer = Color(0xFF0F1E28),
        surfaceContainerHigh = Color(0xFF142632),
        surfaceContainerHighest = Color(0xFF1B3140),
        secondaryContainer = Color(0xFF103B42),
        onSecondaryContainer = Color(0xFF99F6E4)
    )

    val LightAuroraBorealisColors = SonaraColors(
        background = Color(0xFFF0FDF4),
        surface = Color(0xFFDCFCE7),
        surfaceVariant = Color(0xFFBBF7D0),
        primaryText = Color(0xFF06231A),
        secondaryText = Color(0xFF3F6456),
        disabledText = Color(0xFF06231A).copy(alpha = 0.38f),
        divider = Color(0xFF86EFAC),
        accent = Color(0xFF0F766E),
        accentSoft = Color(0xFF7C3AED),
        accentContainer = Color(0xFFCCFBF1),
        onAccent = Color(0xFFFFFFFF),
        playbackActive = Color(0xFF0F766E),
        playbackBuffering = Color(0xFF0F766E).copy(alpha = 0.65f),
        playbackUnavailable = SonaraPalette.ErrorLight,
        success = SonaraPalette.SuccessLight,
        warning = SonaraPalette.WarningLight,
        error = SonaraPalette.ErrorLight,
        isDark = false,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFE6FAF0),
        surfaceContainer = Color(0xFFDCFCE7),
        surfaceContainerHigh = Color(0xFFCEF8DC),
        surfaceContainerHighest = Color(0xFFBEF2CF),
        secondaryContainer = Color(0xFFCCFBF1),
        onSecondaryContainer = Color(0xFF06231A)
    )

    // ─── Resolvers ─────────────────────────────────────────────────────────────

    /**
     * Resolves the authoritative [SonaraColors] for all 16 palettes across light/dark mode.
     */
    fun colorsFor(
        palette: ColorPalette,
        darkTheme: Boolean,
        context: Context? = null
    ): SonaraColors {
        return when (palette) {
            ColorPalette.SONARA_CLASSIC -> if (darkTheme) DarkSonaraColors else LightSonaraColors
            ColorPalette.OCEAN_BLUE -> if (darkTheme) DarkOceanBlueColors else LightOceanBlueColors
            ColorPalette.ROSE -> if (darkTheme) DarkRoseColors else LightRoseColors
            ColorPalette.FOREST_GREEN -> if (darkTheme) DarkForestGreenColors else LightForestGreenColors
            ColorPalette.LAVENDER -> if (darkTheme) DarkLavenderColors else LightLavenderColors
            ColorPalette.MIDNIGHT -> if (darkTheme) DarkMidnightColors else LightMidnightColors
            ColorPalette.AMOLED_BLACK -> if (darkTheme) DarkAmoledBlackColors else LightAmoledBlackColors
            ColorPalette.DYNAMIC_WALLPAPER -> DynamicColorProvider.resolveDynamicColors(context, darkTheme)
            ColorPalette.PEACH_SUNSET -> if (darkTheme) DarkPeachSunsetColors else LightPeachSunsetColors
            ColorPalette.BURGUNDY -> if (darkTheme) DarkBurgundyColors else LightBurgundyColors
            ColorPalette.ARCTIC_TEAL -> if (darkTheme) DarkArcticTealColors else LightArcticTealColors
            ColorPalette.MOCHA -> if (darkTheme) DarkMochaColors else LightMochaColors
            ColorPalette.GOLDEN_HOUR -> if (darkTheme) DarkGoldenHourColors else LightGoldenHourColors
            ColorPalette.CHERRY_COLA -> if (darkTheme) DarkCherryColaColors else LightCherryColaColors
            ColorPalette.CITRUS_GROVE -> if (darkTheme) DarkCitrusGroveColors else LightCitrusGroveColors
            ColorPalette.AURORA_BOREALIS -> if (darkTheme) DarkAuroraBorealisColors else LightAuroraBorealisColors
        }
    }

    /**
     * Resolves the authoritative [SonaraMaterials] for persistent chrome surfaces.
     * Preserves strict restrained alphas and tonal foundation rules.
     */
    fun materialsFor(palette: ColorPalette, colors: SonaraColors): SonaraMaterials {
        return when {
            palette == ColorPalette.SONARA_CLASSIC && colors.isDark -> DarkSonaraMaterials
            palette == ColorPalette.SONARA_CLASSIC && !colors.isDark -> LightSonaraMaterials
            palette == ColorPalette.AMOLED_BLACK && colors.isDark -> SonaraMaterials(
                topBar = Color(0xFF000000).copy(alpha = SonaraMaterialTokens.DarkTopBarAlpha),
                player = Color(0xFF0A0A0A).copy(alpha = SonaraMaterialTokens.DarkPlayerAlpha),
                navigation = Color(0xFF0A0A0A).copy(alpha = SonaraMaterialTokens.DarkNavigationAlpha),
                base = Color(0xFF000000),
                topBarAlpha = SonaraMaterialTokens.DarkTopBarAlpha,
                playerAlpha = SonaraMaterialTokens.DarkPlayerAlpha,
                navigationAlpha = SonaraMaterialTokens.DarkNavigationAlpha,
                baseAlpha = SonaraMaterialTokens.DarkBaseAlpha
            )
            colors.isDark -> SonaraMaterials(
                topBar = colors.background.copy(alpha = SonaraMaterialTokens.DarkTopBarAlpha),
                player = colors.surface.copy(alpha = SonaraMaterialTokens.DarkPlayerAlpha),
                navigation = colors.surface.copy(alpha = SonaraMaterialTokens.DarkNavigationAlpha),
                base = colors.background,
                topBarAlpha = SonaraMaterialTokens.DarkTopBarAlpha,
                playerAlpha = SonaraMaterialTokens.DarkPlayerAlpha,
                navigationAlpha = SonaraMaterialTokens.DarkNavigationAlpha,
                baseAlpha = SonaraMaterialTokens.DarkBaseAlpha
            )
            else -> SonaraMaterials(
                topBar = colors.background.copy(alpha = SonaraMaterialTokens.LightTopBarAlpha),
                player = colors.surface.copy(alpha = SonaraMaterialTokens.LightPlayerAlpha),
                navigation = colors.surface.copy(alpha = SonaraMaterialTokens.LightNavigationAlpha),
                base = colors.background,
                topBarAlpha = SonaraMaterialTokens.LightTopBarAlpha,
                playerAlpha = SonaraMaterialTokens.LightPlayerAlpha,
                navigationAlpha = SonaraMaterialTokens.LightNavigationAlpha,
                baseAlpha = SonaraMaterialTokens.LightBaseAlpha
            )
        }
    }
}
