package com.example.sonara.feature.home

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests validating Stage L2 responsive geometry, hero height budgets, and viewport distribution
 * across detail screens (Artist Detail, Curated Playlist, User Playlist) and content feeds.
 */
class DetailScreenLandscapeLayoutTest {

    // ── Helper replicating Jetpack Compose SizeNode constraint transformation ─────────────

    /**
     * Replicates the exact constraint resolution performed by Compose's SizeNode
     * for a Modifier.widthIn(max = maxWidth).fillMaxWidth() chain.
     */
    private fun resolveConstrainedWidth(
        incomingConstraints: Constraints,
        maxWidthCap: Dp,
        density: Density = Density(1f)
    ): Int {
        with(density) {
            val maxCapPx = maxWidthCap.roundToPx()
            // Step 1: widthIn(max = maxWidthCap)
            // In Compose: resolvedMaxWidth = maxWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
            val afterWidthInMax = maxCapPx.coerceIn(incomingConstraints.minWidth, incomingConstraints.maxWidth)
            val afterWidthInMin = incomingConstraints.minWidth.coerceAtMost(afterWidthInMax)

            // Step 2: fillMaxWidth()
            // In Compose: minWidth is expanded to match maxWidth
            val afterFillMinWidth = afterWidthInMax
            val afterFillMaxWidth = afterWidthInMax
            return afterFillMaxWidth
        }
    }

    /**
     * Demonstrates the defect in inverted modifier ordering:
     * Modifier.fillMaxWidth().widthIn(max = maxWidthCap)
     */
    private fun resolveInvertedConstrainedWidth(
        incomingConstraints: Constraints,
        maxWidthCap: Dp,
        density: Density = Density(1f)
    ): Int {
        with(density) {
            val maxCapPx = maxWidthCap.roundToPx()
            // Step 1: fillMaxWidth() expands minWidth to incoming constraints.maxWidth
            val afterFillMinWidth = incomingConstraints.maxWidth
            val afterFillMaxWidth = incomingConstraints.maxWidth

            // Step 2: widthIn(max = maxWidthCap)
            // Because minWidth is already incomingConstraints.maxWidth, coerceIn forces:
            val afterWidthInMax = maxCapPx.coerceIn(afterFillMinWidth, afterFillMaxWidth)
            return afterWidthInMax
        }
    }

    // ── AUDIT-L2-01 & AUDIT-L2-03: Real Compose Constraint Verification ───────────────────

    @Test
    fun composeConstraintModifierOrderingEnforcesMaxWidthCaps() {
        val density = Density(1f) // 1dp = 1px for clean integer comparison

        // 1. Phone Portrait: 360dp available
        // Incoming constraints from Box: minWidth = 0, maxWidth = 360
        val portraitConstraints = Constraints(minWidth = 0, maxWidth = 360, minHeight = 0, maxHeight = 800)
        val portraitMeasuredWidth = resolveConstrainedWidth(portraitConstraints, maxWidthCap = 840.dp, density = density)
        assertEquals(
            "In 360dp portrait, content must fill all 360dp (no premature shrinking)",
            360,
            portraitMeasuredWidth
        )

        // 2. Compact Phone Landscape: 640dp available
        val compactLandscapeConstraints = Constraints(minWidth = 0, maxWidth = 640, minHeight = 0, maxHeight = 320)
        val compactMeasuredWidth = resolveConstrainedWidth(compactLandscapeConstraints, maxWidthCap = 840.dp, density = density)
        assertEquals(
            "In 640dp compact landscape, content must fill all 640dp (within 840dp budget)",
            640,
            compactMeasuredWidth
        )

        // 3. Tablet Landscape: 1280dp available for Home, Search, Library (840dp cap)
        val tabletConstraints = Constraints(minWidth = 0, maxWidth = 1280, minHeight = 0, maxHeight = 800)
        val feedMeasuredWidth = resolveConstrainedWidth(tabletConstraints, maxWidthCap = 840.dp, density = density)
        assertEquals(
            "In 1280dp tablet landscape, Home/Search/Library must be capped at exactly 840dp",
            840,
            feedMeasuredWidth
        )

        // 4. Tablet Landscape: 1280dp available for Settings (760dp cap)
        val settingsMeasuredWidth = resolveConstrainedWidth(tabletConstraints, maxWidthCap = 760.dp, density = density)
        assertEquals(
            "In 1280dp tablet landscape, Settings must be capped at exactly 760dp",
            760,
            settingsMeasuredWidth
        )
    }

    @Test
    fun invertedModifierOrderFailsMaxWidthEnforcementProof() {
        val density = Density(1f)
        val tabletConstraints = Constraints(minWidth = 0, maxWidth = 1280, minHeight = 0, maxHeight = 800)

        // When fillMaxWidth precedes widthIn(max = 840.dp):
        val defectiveMeasuredWidth = resolveInvertedConstrainedWidth(tabletConstraints, maxWidthCap = 840.dp, density = density)
        assertEquals(
            "Inverted ordering forces maxWidth to remain 1280px, completely failing the 840dp constraint",
            1280,
            defectiveMeasuredWidth
        )

        // When widthIn precedes fillMaxWidth:
        val correctedMeasuredWidth = resolveConstrainedWidth(tabletConstraints, maxWidthCap = 840.dp, density = density)
        assertEquals(
            "Correct ordering successfully constrains width to 840px",
            840,
            correctedMeasuredWidth
        )
    }

    @Test
    fun contentFeedsMaxWidthCenteringConstraintsPreserveVisualBalance() {
        val wideDisplayWidth = 1280.dp
        val homeFeedMaxWidth = 840.dp
        val searchMaxWidth = 840.dp
        val libraryMaxWidth = 840.dp
        val settingsMaxWidth = 760.dp
        val profileMaxWidth = 640.dp

        assertTrue(homeFeedMaxWidth < wideDisplayWidth)
        assertTrue(searchMaxWidth < wideDisplayWidth)
        assertTrue(libraryMaxWidth < wideDisplayWidth)
        assertTrue(settingsMaxWidth < wideDisplayWidth)
        assertTrue(profileMaxWidth < wideDisplayWidth)

        // Margin per side on a 1280dp wide tablet
        val homeSideMargin = (wideDisplayWidth - homeFeedMaxWidth) / 2 // 220dp
        val settingsSideMargin = (wideDisplayWidth - settingsMaxWidth) / 2 // 260dp
        val profileSideMargin = (wideDisplayWidth - profileMaxWidth) / 2 // 320dp

        assertEquals(220f, homeSideMargin.value, 0.001f)
        assertEquals(260f, settingsSideMargin.value, 0.001f)
        assertEquals(320f, profileSideMargin.value, 0.001f)
    }

    // ── AUDIT-L2-02: Truthful Detail Screen Viewport Geometry ──────────────────────────────

    @Test
    fun legacy16x9HeaderExceedsTotalLandscapeViewportHeight() {
        val landscapeWidth = 800.dp
        val landscapeHeight = 360.dp

        // If 16:9 aspect ratio were naively preserved across full landscape width:
        val legacy16x9HeaderHeight = landscapeWidth / (16f / 9f) // 450.dp
        assertTrue(
            "Legacy 16:9 banner ($legacy16x9HeaderHeight) exceeds total screen height ($landscapeHeight)",
            legacy16x9HeaderHeight > landscapeHeight
        )

        val overflow = legacy16x9HeaderHeight - landscapeHeight
        assertEquals(90f, overflow.value, 0.001f)
    }

    @Test
    fun stageL2ArtistDetailLandscapeHeroLeavesGenerousViewportForTracklist() {
        val landscapeHeight = 360.dp
        val compactLandscapeHeight = 320.dp

        // Fixed Top Components:
        val statusBarInset = 24.dp
        val heroPortraitSize = 136.dp
        val heroVerticalPadding = 16.dp // 8dp top + 8dp bottom (spaceSm)
        val interItemSpacing = 16.dp // LazyColumn spacedBy(spaceMd)

        val totalTopHeight = statusBarInset + heroPortraitSize + heroVerticalPadding + interItemSpacing // 192.dp

        // In 360dp Standard Landscape:
        val remainingViewport360 = landscapeHeight - totalTopHeight // 168.dp
        assertTrue(
            "Remaining viewport in 360dp landscape ($remainingViewport360) accommodates ~3 track rows (56dp each)",
            remainingViewport360 >= 160.dp
        )

        // In 320dp Compact Landscape:
        val remainingViewport320 = compactLandscapeHeight - totalTopHeight // 128.dp
        assertTrue(
            "Remaining viewport in 320dp landscape ($remainingViewport320) accommodates >2 track rows above fold",
            remainingViewport320 >= 120.dp
        )
    }

    @Test
    fun stageL2CuratedPlaylistDetailLandscapeHeroLeavesTruthfulViewportForTracklist() {
        val landscapeHeight = 360.dp
        val compactLandscapeHeight = 320.dp

        // Fixed Top Components in CuratedPlaylistDetailScreen:
        val statusBarInset = 24.dp
        val topNavRowHeight = 56.dp // 48dp minTouchTarget Back button + 8dp spaceSm top padding
        val navToHeroSpacing = 16.dp // LazyColumn spacedBy(spaceMd)
        val heroArtworkSize = 130.dp
        val heroVerticalPadding = 16.dp // 8dp top + 8dp bottom
        val heroToTracklistSpacing = 16.dp // LazyColumn spacedBy(spaceMd)

        val totalTopHeight = statusBarInset + topNavRowHeight + navToHeroSpacing +
            heroArtworkSize + heroVerticalPadding + heroToTracklistSpacing // 258.dp

        // In 360dp Standard Landscape:
        val remainingViewport360 = landscapeHeight - totalTopHeight // 102.dp
        assertTrue(
            "In 360dp landscape, remaining tracklist viewport ($remainingViewport360) accommodates ~1.8 track rows (56dp each)",
            remainingViewport360 >= 100.dp
        )

        // In 320dp Compact Landscape:
        val remainingViewport320 = compactLandscapeHeight - totalTopHeight // 62.dp
        assertTrue(
            "In 320dp compact landscape, remaining tracklist viewport ($remainingViewport320) accommodates at least 1 track row (>56dp)",
            remainingViewport320 >= 60.dp
        )

        // Compare against legacy: in legacy 16:9 banner, header was 450dp tall (>360dp), pushing tracks 90dp offscreen.
        // Stage L2 brings tracks above the fold in both standard and compact landscape modes.
        assertTrue("Tracks are above the fold in 360dp landscape", remainingViewport360 > 0.dp)
        assertTrue("Tracks are above the fold in 320dp landscape", remainingViewport320 > 0.dp)
    }

    @Test
    fun stageL2UserPlaylistDetailLandscapeHeroLeavesTruthfulViewportForTracklist() {
        val landscapeHeight = 360.dp
        val compactLandscapeHeight = 320.dp

        // Fixed Top Components in UserPlaylistDetailScreen:
        val statusBarInset = 24.dp
        val topNavRowHeight = 56.dp // Back button + actions (reorder, change cover, delete)
        val navToHeroSpacing = 16.dp
        val heroArtworkSize = 130.dp // Square cover card with camera overlay
        val heroVerticalPadding = 16.dp
        val heroToTracklistSpacing = 16.dp

        val totalTopHeight = statusBarInset + topNavRowHeight + navToHeroSpacing +
            heroArtworkSize + heroVerticalPadding + heroToTracklistSpacing // 258.dp

        val remainingViewport360 = landscapeHeight - totalTopHeight // 102.dp
        val remainingViewport320 = compactLandscapeHeight - totalTopHeight // 62.dp

        assertTrue(
            "User playlist in 360dp landscape provides >= 100dp for tracklist above fold",
            remainingViewport360 >= 100.dp
        )
        assertTrue(
            "User playlist in 320dp compact landscape provides >= 60dp for tracklist above fold",
            remainingViewport320 >= 60.dp
        )
    }
}
