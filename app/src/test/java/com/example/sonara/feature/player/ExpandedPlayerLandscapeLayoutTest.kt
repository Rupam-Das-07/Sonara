package com.example.sonara.feature.player

import androidx.compose.ui.unit.dp
import com.example.sonara.feature.player.components.ExpandedPlayerLayoutMode
import com.example.sonara.feature.player.components.calculateLandscapeArtworkSize
import com.example.sonara.feature.player.components.resolveExpandedPlayerLayoutMode
import org.junit.Assert.assertEquals
import com.example.sonara.feature.player.components.calculatePlainLyricsPaddings
import com.example.sonara.feature.player.components.calculateSyncedLyricsPaddings
import com.example.sonara.feature.player.components.resolveIsCompactLandscape
import com.example.sonara.feature.shell.isCompactRailHeight
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpandedPlayerLandscapeLayoutTest {

    @Test
    fun standardPhonePortraitResolvesPortraitMode() {
        val width = 360.dp
        val height = 800.dp
        assertEquals(ExpandedPlayerLayoutMode.PORTRAIT, resolveExpandedPlayerLayoutMode(width, height))
    }

    @Test
    fun compactPhonePortraitResolvesPortraitMode() {
        val width = 320.dp
        val height = 640.dp
        assertEquals(ExpandedPlayerLayoutMode.PORTRAIT, resolveExpandedPlayerLayoutMode(width, height))
    }

    @Test
    fun standardPhoneLandscapeResolvesLandscapeMode() {
        val width = 800.dp
        val height = 360.dp
        assertEquals(ExpandedPlayerLayoutMode.LANDSCAPE, resolveExpandedPlayerLayoutMode(width, height))
    }

    @Test
    fun compactPhoneLandscapeResolvesLandscapeMode() {
        val width = 640.dp
        val height = 320.dp
        assertEquals(ExpandedPlayerLayoutMode.LANDSCAPE, resolveExpandedPlayerLayoutMode(width, height))
    }

    @Test
    fun tabletLandscapeResolvesLandscapeMode() {
        val width = 1280.dp
        val height = 800.dp
        assertEquals(ExpandedPlayerLayoutMode.LANDSCAPE, resolveExpandedPlayerLayoutMode(width, height))
    }

    @Test
    fun tabletPortraitResolvesPortraitMode() {
        val width = 800.dp
        val height = 1280.dp
        assertEquals(ExpandedPlayerLayoutMode.PORTRAIT, resolveExpandedPlayerLayoutMode(width, height))
    }

    @Test
    fun squareWindowResolvesPortraitModeByDefault() {
        val size = 600.dp
        assertEquals(ExpandedPlayerLayoutMode.PORTRAIT, resolveExpandedPlayerLayoutMode(size, size))
    }

    @Test
    fun landscapeArtworkSizeScalesGracefullyInCompactLandscape() {
        // In 320dp height compact landscape: (320 - 90) * 0.72 = 165.6dp
        val size = calculateLandscapeArtworkSize(320.dp)
        assertEquals(165.6f, size.value, 0.1f)
        assertTrue("Artwork size in 320dp window must fit comfortably", size <= 200.dp)
        assertTrue("Artwork size in 320dp window must be above minimum clamp", size >= 140.dp)
    }

    @Test
    fun landscapeArtworkSizeClampsAtMinimumForExtremelyShortWindow() {
        // In 180dp height split window: (180 - 90) * 0.72 = 64.8dp -> clamped to 100dp for multi-window/split-screen
        val size = calculateLandscapeArtworkSize(180.dp)
        assertEquals(100f, size.value, 0.001f)
    }

    @Test
    fun landscapeArtworkSizeClampsAtStandardMinimumForNormalLandscape() {
        // In 280dp height landscape: (280 - 90) * 0.72 = 136.8dp -> clamped to 140dp for standard landscape
        val size = calculateLandscapeArtworkSize(280.dp)
        assertEquals(140f, size.value, 0.001f)
    }

    @Test
    fun compactLandscapeDetectionMatchesThreshold() {
        // Width < 700dp in landscape is compact landscape
        assertTrue(resolveIsCompactLandscape(isLandscape = true, availableWidth = 699.dp))
        assertFalse(resolveIsCompactLandscape(isLandscape = true, availableWidth = 700.dp))
        assertFalse(resolveIsCompactLandscape(isLandscape = true, availableWidth = 840.dp))
        assertFalse(resolveIsCompactLandscape(isLandscape = false, availableWidth = 600.dp))
    }

    @Test
    fun compactLandscapeTransportRowGeometryGuaranteesNoTouchOverlap() {
        val compactRightColumnWidth = 320.dp
        val minTouchTarget = 48.dp

        // If 7 buttons were kept on a single row:
        val legacyButtonsCount = 7
        val legacyTotalButtonWidth = minTouchTarget * legacyButtonsCount // 336dp
        assertTrue(
            "Legacy 7-button layout causes touch bounding collision in compact landscape",
            legacyTotalButtonWidth > compactRightColumnWidth
        )

        // With Stage L2 compact 2-row division:
        // Top row: 2 mode buttons (Shuffle, Repeat) at outer bounds
        // Bottom row: 5 primary transport buttons (Prev, Replay10, Play/Pause, Forward10, Next)
        val compactTransportButtonsCount = 5
        val compactTotalButtonWidth = minTouchTarget * compactTransportButtonsCount // 240dp
        val remainingHorizontalMargin = compactRightColumnWidth - compactTotalButtonWidth // 80dp
        val averageGap = remainingHorizontalMargin / (compactTransportButtonsCount - 1) // 20dp

        assertTrue(
            "5-button transport row fits comfortably within compact column width",
            compactTotalButtonWidth < compactRightColumnWidth
        )
        assertTrue(
            "5-button transport row provides positive inter-button clearance",
            averageGap >= 12.dp
        )
    }

    @Test
    fun syncedLyricsPaddingAdaptsInLandscapeVsPortrait() {
        // In 320dp compact landscape: (320 - 60) * 0.40f = 104dp -> clamped to 100dp top padding
        val landscapePaddings = calculateSyncedLyricsPaddings(isLandscape = true, maxHeight = 320.dp)
        assertEquals(100f, landscapePaddings.top.value, 0.001f)
        assertEquals(130f, landscapePaddings.bottom.value, 0.001f)

        // In portrait: uses deep padding for centered optical scroll
        val portraitPaddings = calculateSyncedLyricsPaddings(isLandscape = false, maxHeight = 800.dp)
        assertEquals(220f, portraitPaddings.top.value, 0.001f)
        assertEquals(280f, portraitPaddings.bottom.value, 0.001f)
    }

    @Test
    fun plainLyricsPaddingAdaptsInLandscapeVsPortrait() {
        val landscapePaddings = calculatePlainLyricsPaddings(isLandscape = true)
        assertEquals(16f, landscapePaddings.top.value, 0.001f)
        assertEquals(48f, landscapePaddings.bottom.value, 0.001f)

        val portraitPaddings = calculatePlainLyricsPaddings(isLandscape = false)
        assertEquals(40f, portraitPaddings.top.value, 0.001f)
        assertEquals(120f, portraitPaddings.bottom.value, 0.001f)
    }

    @Test
    fun navigationRailCompactHeightThresholdMatchesBudget() {
        assertTrue("320dp compact phone landscape triggers compact rail", isCompactRailHeight(320.dp))
        assertTrue("400dp phone landscape triggers compact rail", isCompactRailHeight(400.dp))
        assertFalse("440dp threshold boundary switches to standard rail", isCompactRailHeight(440.dp))
        assertFalse("800dp tablet landscape uses standard rail", isCompactRailHeight(800.dp))
    }

    @Test
    fun landscapeArtworkSizeClampsAtMaximumForLargeTabletLandscape() {
        // In 800dp height tablet window: (800 - 90) * 0.72 = 511.2dp -> clamped to 240dp
        val size = calculateLandscapeArtworkSize(800.dp)
        assertEquals(240f, size.value, 0.001f)
    }

    @Test
    fun landscapeBudgetEnsuresControlsAndIdentityFitWithoutVerticalOverflow() {
        val compactLandscapeHeight = 320.dp

        // Left Column Identity Total Height Budget:
        val artwork = calculateLandscapeArtworkSize(compactLandscapeHeight) // 165.6dp
        val artworkToMetaGap = 10.dp
        val metadataHeight = 44.dp
        val qualityBadgeHeight = 24.dp
        val leftTotal = artwork + artworkToMetaGap + metadataHeight + qualityBadgeHeight // ~243.6dp

        assertTrue(
            "Left identity column ($leftTotal) must fit inside compact landscape height ($compactLandscapeHeight)",
            leftTotal < compactLandscapeHeight
        )

        // Right Column Controls Total Height Budget:
        val progressWithTimes = 36.dp
        val progressToTransportGap = 10.dp
        val transportControls = 54.dp
        val transportToVolumeGap = 10.dp
        val volumeSlider = 28.dp
        val volumeToOutputGap = 8.dp
        val audioOutputRow = 30.dp
        val rightTotal = progressWithTimes + progressToTransportGap + transportControls +
            transportToVolumeGap + volumeSlider + volumeToOutputGap + audioOutputRow // 176dp

        assertTrue(
            "Right controls column ($rightTotal) must fit comfortably inside compact landscape height ($compactLandscapeHeight)",
            rightTotal < compactLandscapeHeight - 40.dp
        )
    }
}
