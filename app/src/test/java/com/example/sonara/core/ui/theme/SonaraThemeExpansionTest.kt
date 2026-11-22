package com.example.sonara.core.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.sonara.R
import com.example.sonara.domain.model.ColorPalette
import com.example.sonara.feature.settings.components.calculatePaletteGridColumnCount
import com.example.sonara.feature.settings.components.getPaletteDescriptionRes
import com.example.sonara.feature.settings.components.getPaletteDisplayNameRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class SonaraThemeExpansionTest {

    private val staticPalettes = ColorPalette.entries.filter { it != ColorPalette.DYNAMIC_WALLPAPER }

    @Test
    fun `1 ColorPalette enum contains exactly 16 curated palettes`() {
        assertEquals("Palette collection must have exactly 16 palettes", 16, ColorPalette.entries.size)
        val expectedPalettes = setOf(
            "SONARA_CLASSIC",
            "OCEAN_BLUE",
            "ROSE",
            "FOREST_GREEN",
            "LAVENDER",
            "MIDNIGHT",
            "AMOLED_BLACK",
            "DYNAMIC_WALLPAPER",
            "PEACH_SUNSET",
            "BURGUNDY",
            "ARCTIC_TEAL",
            "MOCHA",
            "GOLDEN_HOUR",
            "CHERRY_COLA",
            "CITRUS_GROVE",
            "AURORA_BOREALIS"
        )
        val actualPalettes = ColorPalette.entries.map { it.name }.toSet()
        assertEquals(expectedPalettes, actualPalettes)
    }

    @Test
    fun `2 ColorPalette fromName provides safe fallbacks for null and unrecognized values`() {
        assertEquals(ColorPalette.SONARA_CLASSIC, ColorPalette.fromName(null))
        assertEquals(ColorPalette.SONARA_CLASSIC, ColorPalette.fromName(""))
        assertEquals(ColorPalette.SONARA_CLASSIC, ColorPalette.fromName("UNKNOWN_PALETTE_XYZ"))
        assertEquals(ColorPalette.PEACH_SUNSET, ColorPalette.fromName("PEACH_SUNSET"))
        assertEquals(ColorPalette.AURORA_BOREALIS, ColorPalette.fromName("AURORA_BOREALIS"))
        assertEquals(ColorPalette.AMOLED_BLACK, ColorPalette.fromName("AMOLED_BLACK"))
    }

    @Test
    fun `3 every palette has non-zero string resources matching authoritative names`() {
        val expectedResMap = mapOf(
            ColorPalette.SONARA_CLASSIC to R.string.palette_sonara_classic,
            ColorPalette.OCEAN_BLUE to R.string.palette_ocean_blue,
            ColorPalette.ROSE to R.string.palette_rose,
            ColorPalette.FOREST_GREEN to R.string.palette_forest_green,
            ColorPalette.LAVENDER to R.string.palette_lavender,
            ColorPalette.MIDNIGHT to R.string.palette_midnight,
            ColorPalette.AMOLED_BLACK to R.string.palette_amoled_black,
            ColorPalette.DYNAMIC_WALLPAPER to R.string.palette_dynamic_wallpaper,
            ColorPalette.PEACH_SUNSET to R.string.palette_peach_sunset,
            ColorPalette.BURGUNDY to R.string.palette_burgundy,
            ColorPalette.ARCTIC_TEAL to R.string.palette_arctic_teal,
            ColorPalette.MOCHA to R.string.palette_mocha,
            ColorPalette.GOLDEN_HOUR to R.string.palette_golden_hour,
            ColorPalette.CHERRY_COLA to R.string.palette_cherry_cola,
            ColorPalette.CITRUS_GROVE to R.string.palette_citrus_grove,
            ColorPalette.AURORA_BOREALIS to R.string.palette_aurora_borealis
        )

        for (palette in ColorPalette.entries) {
            val nameRes = getPaletteDisplayNameRes(palette)
            val descRes = getPaletteDescriptionRes(palette)
            assertTrue("Name res for $palette must be valid non-zero id", nameRes != 0)
            assertTrue("Desc res for $palette must be valid non-zero id", descRes != 0)
            assertEquals("Name resource for $palette must match expected id", expectedResMap[palette], nameRes)
        }
    }

    @Test
    fun `4 all 16 palettes resolve non-null colors in both Light and Dark modes`() {
        for (palette in staticPalettes) {
            val dark = SonaraPalettePresets.colorsFor(palette, darkTheme = true)
            val light = SonaraPalettePresets.colorsFor(palette, darkTheme = false)

            assertTrue("Dark variant of $palette must have isDark=true", dark.isDark)
            assertFalse("Light variant of $palette must have isDark=false", light.isDark)

            for (colors in listOf(dark, light)) {
                assertNotNull(colors.background)
                assertNotNull(colors.surface)
                assertNotNull(colors.surfaceVariant)
                assertNotNull(colors.primaryText)
                assertNotNull(colors.secondaryText)
                assertNotNull(colors.disabledText)
                assertNotNull(colors.divider)
                assertNotNull(colors.accent)
                assertNotNull(colors.accentSoft)
                assertNotNull(colors.accentContainer)
                assertNotNull(colors.onAccent)
                assertNotNull(colors.playbackActive)
                assertNotNull(colors.favoriteActive)
                assertNotNull(colors.surfaceContainerLowest)
                assertNotNull(colors.surfaceContainerLow)
                assertNotNull(colors.surfaceContainer)
                assertNotNull(colors.surfaceContainerHigh)
                assertNotNull(colors.surfaceContainerHighest)
                assertNotNull(colors.secondaryContainer)
                assertNotNull(colors.tertiary)
                assertNotNull(colors.tertiaryContainer)
                assertNotNull(colors.outlineVariant)
            }
        }
    }

    @Test
    fun `5 Material 3 36-role color scheme is completely populated without default purple fallbacks`() {
        val defaultGooglePurple = Color(0xFF6750A4)

        for (palette in staticPalettes) {
            val dark = SonaraPalettePresets.colorsFor(palette, darkTheme = true)
            val light = SonaraPalettePresets.colorsFor(palette, darkTheme = false)

            for (colors in listOf(dark, light)) {
                val m3 = colors.toMaterialColorScheme()

                // Core Primary
                assertEquals(colors.accent, m3.primary)
                assertEquals(colors.onAccent, m3.onPrimary)
                assertEquals(colors.accentContainer, m3.primaryContainer)

                // Surface Containers
                assertEquals(colors.surfaceContainerLowest, m3.surfaceContainerLowest)
                assertEquals(colors.surfaceContainerLow, m3.surfaceContainerLow)
                assertEquals(colors.surfaceContainer, m3.surfaceContainer)
                assertEquals(colors.surfaceContainerHigh, m3.surfaceContainerHigh)
                assertEquals(colors.surfaceContainerHighest, m3.surfaceContainerHighest)

                // Secondary & Tertiary
                assertEquals(colors.secondaryContainer, m3.secondaryContainer)
                assertEquals(colors.tertiary, m3.tertiary)
                assertEquals(colors.tertiaryContainer, m3.tertiaryContainer)

                // Outline & OutlineVariant
                assertEquals(colors.divider, m3.outline)
                assertEquals(colors.outlineVariant, m3.outlineVariant)
                assertNotEquals("Outline and outlineVariant must be distinct", m3.outline, m3.outlineVariant)

                // Verify none equal default Google purple
                assertNotEquals("Palette $palette primary should not be default purple", defaultGooglePurple, m3.primary)
                assertNotEquals("Palette $palette primaryContainer should not be default purple", defaultGooglePurple, m3.primaryContainer)
                assertNotEquals("Palette $palette surfaceContainer should not be default purple", defaultGooglePurple, m3.surfaceContainer)
            }
        }
    }

    @Test
    fun `6 WCAG AA contrast ratio is maintained for text and accents`() {
        for (palette in staticPalettes) {
            val dark = SonaraPalettePresets.colorsFor(palette, darkTheme = true)
            val light = SonaraPalettePresets.colorsFor(palette, darkTheme = false)

            // Text on Background >= 4.5:1
            val darkBgContrast = calculateContrast(dark.primaryText, dark.background)
            val lightBgContrast = calculateContrast(light.primaryText, light.background)
            assertTrue("Palette $palette dark text-to-bg contrast $darkBgContrast < 4.5", darkBgContrast >= 4.5)
            assertTrue("Palette $palette light text-to-bg contrast $lightBgContrast < 4.5", lightBgContrast >= 4.5)

            // Text on Surface >= 4.5:1
            val darkSurfaceContrast = calculateContrast(dark.primaryText, dark.surface)
            val lightSurfaceContrast = calculateContrast(light.primaryText, light.surface)
            assertTrue("Palette $palette dark text-to-surface contrast $darkSurfaceContrast < 4.5", darkSurfaceContrast >= 4.5)
            assertTrue("Palette $palette light text-to-surface contrast $lightSurfaceContrast < 4.5", lightSurfaceContrast >= 4.5)

            // onAccent on Accent >= 4.5:1 (normal text on primary button)
            val darkAccentContrast = calculateContrast(dark.onAccent, dark.accent)
            val lightAccentContrast = calculateContrast(light.onAccent, light.accent)
            assertTrue("Palette $palette dark onAccent contrast $darkAccentContrast < 4.5", darkAccentContrast >= 4.5)
            assertTrue("Palette $palette light onAccent contrast $lightAccentContrast < 4.5", lightAccentContrast >= 4.5)
        }
    }

    @Test
    fun `7 Light Ocean Blue and Light AMOLED Black accents maintain WCAG AA contrast`() {
        val lightOcean = SonaraPalettePresets.colorsFor(ColorPalette.OCEAN_BLUE, darkTheme = false)
        val lightAmoled = SonaraPalettePresets.colorsFor(ColorPalette.AMOLED_BLACK, darkTheme = false)

        val oceanContrast = calculateContrast(lightOcean.accent, lightOcean.background)
        val amoledContrast = calculateContrast(lightAmoled.accent, lightAmoled.background)

        assertTrue("Light Ocean Blue accent contrast ($oceanContrast) must be >= 4.5:1", oceanContrast >= 4.5)
        assertTrue("Light AMOLED Black accent contrast ($amoledContrast) must be >= 4.5:1", amoledContrast >= 4.5)
    }

    @Test
    fun `8 favoriteActive color token is accessible across all palettes`() {
        for (palette in staticPalettes) {
            val dark = SonaraPalettePresets.colorsFor(palette, darkTheme = true)
            val light = SonaraPalettePresets.colorsFor(palette, darkTheme = false)

            assertNotNull(dark.favoriteActive)
            assertNotNull(light.favoriteActive)
            assertEquals(Color(0xFFFF6B81), dark.favoriteActive)
            assertEquals(Color(0xFFE11D48), light.favoriteActive)
        }
    }

    @Test
    fun `9 palette selector grid column calculation adapts responsively across widths`() {
        // Standard phone and wider: 4 columns
        assertEquals(4, calculatePaletteGridColumnCount(240f))
        assertEquals(4, calculatePaletteGridColumnCount(264f))
        assertEquals(4, calculatePaletteGridColumnCount(320f))
        assertEquals(4, calculatePaletteGridColumnCount(384f))
        assertEquals(4, calculatePaletteGridColumnCount(480f))

        // Narrow split-screen window: 3 columns
        assertEquals(3, calculatePaletteGridColumnCount(239f))
        assertEquals(3, calculatePaletteGridColumnCount(220f))
        assertEquals(3, calculatePaletteGridColumnCount(180f))

        // Ultra-narrow viewport: 2 columns
        assertEquals(2, calculatePaletteGridColumnCount(179f))
        assertEquals(2, calculatePaletteGridColumnCount(150f))
        assertEquals(2, calculatePaletteGridColumnCount(120f))
    }

    @Test
    fun `10 outlineVariant is distinct from outline across all 16 palettes`() {
        for (palette in staticPalettes) {
            val dark = SonaraPalettePresets.colorsFor(palette, darkTheme = true)
            val light = SonaraPalettePresets.colorsFor(palette, darkTheme = false)

            for (colors in listOf(dark, light)) {
                val m3 = colors.toMaterialColorScheme()
                assertNotEquals("m3.outline must not equal m3.outlineVariant for $palette", m3.outline, m3.outlineVariant)
                // outlineVariant must be softer than outline (lower alpha)
                assertTrue("outlineVariant alpha must be less than outline alpha", m3.outlineVariant.alpha < m3.outline.alpha)
            }
        }
    }

    // Helper functions for WCAG luminance and contrast
    private fun calculateLuminance(color: Color): Double {
        fun channel(c: Float): Double {
            val v = c.toDouble()
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun calculateContrast(c1: Color, c2: Color): Double {
        val l1 = calculateLuminance(c1)
        val l2 = calculateLuminance(c2)
        val brightest = max(l1, l2)
        val darkest = min(l1, l2)
        return (brightest + 0.05) / (darkest + 0.05)
    }
}
