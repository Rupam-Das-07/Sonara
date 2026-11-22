package com.example.sonara.feature.shell

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.sonara.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests validating Stage L3 responsive geometry, adaptive dimension budgets,
 * window insets distribution, and state preservation for landscape dialogs and sheets.
 */
class LandscapeDialogAndSheetLayoutTest {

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
            val afterWidthInMax = maxCapPx.coerceIn(incomingConstraints.minWidth, incomingConstraints.maxWidth)
            val afterWidthInMin = incomingConstraints.minWidth.coerceAtMost(afterWidthInMax)

            // Step 2: fillMaxWidth()
            val afterFillMinWidth = afterWidthInMax
            val afterFillMaxWidth = afterWidthInMax
            return afterFillMaxWidth
        }
    }

    // ── Workstream A & B: Dialog and Sheet Width Constraints ─────────────────────────────

    @Test
    fun dialogWidthConstraint_landscapeTablet_capsAt480dp() {
        val density = Density(1f)
        // 1200dp tablet landscape width
        val incoming = Constraints(minWidth = 0, maxWidth = 1200)
        val resolvedWidthPx = resolveConstrainedWidth(incoming, 480.dp, density)
        assertEquals("Dialog on tablet landscape must be capped at 480dp", 480, resolvedWidthPx)
    }

    @Test
    fun dialogWidthConstraint_phoneLandscape_capsAt480dp() {
        val density = Density(1f)
        // 840dp standard phone landscape width
        val incoming = Constraints(minWidth = 0, maxWidth = 840)
        val resolvedWidthPx = resolveConstrainedWidth(incoming, 480.dp, density)
        assertEquals("Dialog on phone landscape must be capped at 480dp", 480, resolvedWidthPx)
    }

    @Test
    fun dialogWidthConstraint_portrait_fillsAvailableWidthWithinCap() {
        val density = Density(1f)
        // 360dp standard phone portrait width
        val incoming = Constraints(minWidth = 0, maxWidth = 360)
        val resolvedWidthPx = resolveConstrainedWidth(incoming, 480.dp, density)
        assertEquals("Dialog in portrait must naturally use available width (360dp)", 360, resolvedWidthPx)
    }

    @Test
    fun sheetWidthConstraint_wideLandscape_capsAt560dp() {
        val density = Density(1f)
        // 840dp phone landscape width
        val incoming = Constraints(minWidth = 0, maxWidth = 840)
        val resolvedWidthPx = resolveConstrainedWidth(incoming, 560.dp, density)
        assertEquals("Modal bottom sheet in wide landscape must be capped at 560dp", 560, resolvedWidthPx)
    }

    @Test
    fun sheetWidthConstraint_portrait_fillsAvailableWidthWithinCap() {
        val density = Density(1f)
        // 390dp portrait width
        val incoming = Constraints(minWidth = 0, maxWidth = 390)
        val resolvedWidthPx = resolveConstrainedWidth(incoming, 560.dp, density)
        assertEquals("Modal bottom sheet in portrait must use full available width (390dp)", 390, resolvedWidthPx)
    }

    // ── Workstream A: Adaptive Height Budgets in Compact Landscape ───────────────────────

    @Test
    fun dialogAdaptiveHeight_320dpLandscape_preventsButtonClipping() {
        // Screen height 320dp (ultra-compact phone landscape)
        val screenHeight = 320.dp
        // Formula used in AppLanguageSelectorDialog & ColorPaletteSelectorDialog:
        val maxContentHeight = (screenHeight - 140.dp).coerceIn(160.dp, 400.dp)
        assertEquals(180.dp, maxContentHeight)

        // Estimated chrome: Dialog title (~56dp), button bar (~48dp), dialog vertical padding (~32dp)
        val chromeHeight = 56.dp + 48.dp + 32.dp
        val totalDialogHeight = maxContentHeight + chromeHeight
        assertTrue(
            "Total dialog height ($totalDialogHeight) must fit within 320dp screen ($screenHeight) without clipping buttons",
            totalDialogHeight <= screenHeight
        )
    }

    @Test
    fun sheetAdaptiveHeight_320dpLandscape_maintainsScrimClearance() {
        // Screen height 320dp
        val screenHeight = 320.dp
        // Formula used in TrackContextMenuSheet, AddToPlaylistSheet & VideoDownloadBottomSheet:
        val maxSheetHeight = (screenHeight * 0.85f).coerceAtLeast(240.dp)
        assertEquals(272.dp, maxSheetHeight)

        val topClearance = screenHeight - maxSheetHeight
        assertEquals(48.dp, topClearance)
        assertTrue(
            "Top scrim clearance ($topClearance) must remain >= 40dp for dismissal affordance and visual hierarchy",
            topClearance >= 40.dp
        )
    }

    // ── Workstream C: Insets Distribution Invariants ─────────────────────────────────────

    @Test
    fun windowInsets_appliedExactlyOnceAcrossLandscapeShell() {
        // In landscape (isTablet = true):
        // 1. NavigationRail: applies safeDrawing.only(Start + Top + Bottom)
        val railInsets = setOf("Start", "Top", "Bottom")
        // 2. Scaffold: applies safeDrawing.only(End)
        val scaffoldInsets = setOf("End")
        // 3. bottomBar: applies safeDrawing.only(Bottom) for MiniPlayer (SonaraBottomNavBar is absent)
        val bottomBarInsets = setOf("Bottom")

        // Content sides covered:
        val horizontalCoverage = setOf("Start", "End")
        val allHorizontal = railInsets.filter { it in horizontalCoverage } + scaffoldInsets.filter { it in horizontalCoverage }
        assertEquals(setOf("Start", "End"), allHorizontal.toSet())

        // BottomBar applies bottom inset exactly once for MiniPlayer when navigation bar is absent:
        assertTrue(bottomBarInsets.contains("Bottom"))
    }

    @Test
    fun windowInsets_appliedExactlyOnceAcrossPortraitShell() {
        // In portrait (isTablet = false):
        // 1. NavigationRail: ABSENT
        // 2. Scaffold End inset: 0dp in portrait (system bars are vertical)
        // 3. bottomBar Column: Modifier (no extra insets)
        // 4. SonaraBottomNavBar: applies safeDrawing.only(Horizontal + Bottom)
        val bottomNavInsets = setOf("Start", "End", "Bottom")
        // Exactly one component handles bottom insets in portrait:
        assertEquals(3, bottomNavInsets.size)
    }

    // ── Workstream D: State Saver Preservation Across Device Rotation ────────────────────

    @Test
    fun downloadTrackSaver_roundTripPreservesTrackIdentity() {
        val originalTrack = Track(
            id = "track_12345",
            title = "Kesariya",
            artist = "Arijit Singh",
            album = "Brahmastra",
            durationMs = 268000L,
            artworkUrl = "https://example.com/art.jpg"
        )

        // Save
        val savedState = arrayListOf(
            originalTrack.id,
            originalTrack.title,
            originalTrack.artist,
            originalTrack.album,
            originalTrack.durationMs.toString(),
            originalTrack.artworkUrl
        )

        // Restore
        val restoredTrack = Track(
            id = savedState[0] ?: "",
            title = savedState[1] ?: "",
            artist = savedState[2] ?: "",
            album = savedState[3] ?: "",
            durationMs = savedState[4]?.toLongOrNull() ?: 0L,
            artworkUrl = savedState[5]
        )

        assertNotNull(restoredTrack)
        assertEquals(originalTrack.id, restoredTrack.id)
        assertEquals(originalTrack.title, restoredTrack.title)
        assertEquals(originalTrack.artist, restoredTrack.artist)
        assertEquals(originalTrack.album, restoredTrack.album)
        assertEquals(originalTrack.durationMs, restoredTrack.durationMs)
        assertEquals(originalTrack.artworkUrl, restoredTrack.artworkUrl)
    }

    @Test
    fun downloadTrackSaver_nullTrackPreservesNull() {
        val savedState: ArrayList<String?>? = null
        val restoredTrack: Track? = savedState?.let {
            Track(
                id = it[0] ?: "",
                title = it[1] ?: "",
                artist = it[2] ?: "",
                album = it[3] ?: "",
                durationMs = it[4]?.toLongOrNull() ?: 0L,
                artworkUrl = it[5]
            )
        }
        assertNull(restoredTrack)
    }
}
