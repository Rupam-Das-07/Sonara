package com.example.sonara.feature.player.components

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import com.example.sonara.domain.model.LyricWord
import com.example.sonara.domain.model.Track
import com.example.sonara.playback.client.PlaybackAudioFormat
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Replay10
import kotlin.math.abs
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import java.util.Locale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.sonara.core.ui.motion.LocalReduceMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import com.example.sonara.core.ui.components.AnimatedPlayPauseIcon
import com.example.sonara.core.ui.components.PhosphorIcons
import com.example.sonara.core.ui.components.PlayPauseMorph
import com.example.sonara.core.ui.components.SonaraCard
import com.example.sonara.core.ui.components.SonaraEmptyState
import com.example.sonara.core.ui.components.SonaraIconButton
import com.example.sonara.core.ui.components.SonaraIconButtonVariant
import com.example.sonara.core.ui.components.SonaraLoadingIndicator
import com.example.sonara.core.ui.theme.SonaraTheme
import com.example.sonara.feature.lyrics.LyricsUiState
import com.example.sonara.feature.player.PlayerUiState
import com.example.sonara.feature.video.VideoQualityUiState
import com.example.sonara.feature.video.VideoLayoutCalculator
import com.example.sonara.core.util.MediaTitleFormatter
import androidx.media3.common.VideoSize
import com.example.sonara.domain.model.video.VideoQuality
import com.example.sonara.domain.model.video.VideoQualityOption
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Surface
import androidx.compose.ui.res.stringResource
import com.example.sonara.R

// ── Web Transition Baseline Spec ──
// Web Entrance: translateY(60%) -> translateY(0) + opacity (0 -> 1) in 450ms (cubic-bezier(0.2, 0.8, 0.2, 1))
// Web Exit:     translateY(0) -> translateY(60%) + opacity (1 -> 0) in 400ms (cubic-bezier(0.2, 0.8, 0.2, 1))
private val WebTransitionEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1.0f)
private val WebEnterSlide = tween<androidx.compose.ui.unit.IntOffset>(durationMillis = 450, easing = WebTransitionEasing)
private val WebExitSlide  = tween<androidx.compose.ui.unit.IntOffset>(durationMillis = 400, easing = WebTransitionEasing)
private val WebEnterFade  = tween<Float>(durationMillis = 450, easing = WebTransitionEasing)
private val WebExitFade   = tween<Float>(durationMillis = 400, easing = WebTransitionEasing)

enum class ExpandedPlayerViewMode {
    PLAYER,
    LYRICS
}

private data class TrackTransitionSnapshot(
    val trackId: String?,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val formattedViewCount: String? = null
)

private fun Track.toTransitionSnapshot(
    formattedViewCount: String? = null,
    isVideo: Boolean = false
): TrackTransitionSnapshot =
    TrackTransitionSnapshot(
        trackId = id,
        title = MediaTitleFormatter.format(title, artist),
        artist = artist,
        artworkUrl = artworkUrl,
        formattedViewCount = formattedViewCount
    )

/** Outcome of a released swipe: commit forward (next), commit backward (previous), or snap back. */
private enum class SkipIntent { NEXT, PREVIOUS, CANCEL }

/**
 * Resolved graphicsLayer values for the two artwork/metadata layers at a given transition progress.
 *  - `top*`   describe the OUTGOING/resting song A (drawn on top).
 *  - `under*` describe the INCOMING song B (drawn beneath A, physically "underneath").
 */
private data class TransitionLayers(
    val topTranslationX: Float,
    val topTranslationY: Float,
    val topAlpha: Float,
    val underTranslationX: Float,
    val underTranslationY: Float,
    val underAlpha: Float
)

/**
 * "Fall Away / Opposite Diagonal Entry" — the Expanded Player's gesture-driven song-switch physics.
 *
 * This is a LOCAL player interaction, deliberately NOT part of
 * [com.example.sonara.core.ui.motion.SonaraMotion] (that navigation vocabulary is frozen to two
 * primitives and forbids adding a third). It models a single, continuously gesture-controlled
 * transition:
 *  - The outgoing song A follows the finger horizontally, sinks downward, and fades out ("falls away").
 *    Swipe left: falls toward bottom-left. Swipe right: falls toward bottom-right.
 *  - The incoming song B enters along the exact opposite diagonal toward resting position (0, 0).
 *    Swipe left: enters from bottom-right (X > 0, Y > 0) -> (0, 0).
 *    Swipe right: enters from bottom-left (X < 0, Y > 0) -> (0, 0).
 *    B is revealed and moves DURING the drag, not after A is gone.
 *
 * All functions are pure math (no Compose types) so the physics is unit-testable on the JVM, mirroring
 * the existing `SwipeGestureHelper` convention.
 */
private object FallAwayRiseUp {

    /**
     * Commit decision from displacement OR release velocity, mirrored for both directions. A fast flick
     * commits with little distance; a slow deliberate drag commits by passing the distance threshold.
     * This only classifies intent — it never produces motion, so it cannot overshoot.
     */
    fun decideCommit(
        offsetX: Float,
        velocityX: Float,
        distanceThresholdPx: Float,
        velocityThresholdPx: Float,
        minFlingDistancePx: Float = 20f
    ): SkipIntent {
        val leftByDistance = offsetX <= -distanceThresholdPx
        val leftByVelocity = offsetX < -minFlingDistancePx && velocityX <= -velocityThresholdPx
        val rightByDistance = offsetX >= distanceThresholdPx
        val rightByVelocity = offsetX > minFlingDistancePx && velocityX >= velocityThresholdPx
        return when {
            leftByDistance || leftByVelocity -> SkipIntent.NEXT
            rightByDistance || rightByVelocity -> SkipIntent.PREVIOUS
            else -> SkipIntent.CANCEL
        }
    }

    /** Normalised transition progress in [0,1] from the signed horizontal finger displacement. */
    fun progressForOffset(offsetX: Float, spanPx: Float): Float {
        if (spanPx <= 0f) return 0f
        return (kotlin.math.abs(offsetX) / spanPx).coerceIn(0f, 1f)
    }

    /** Smoothstep ease so the vertical rise/fall decelerates into rest without overshoot. */
    private fun smooth(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Resolve both layers for the current [offsetX]/[progress].
     *
     * Reduced motion collapses to an opacity-only replacement (no translation at all): A fades out and
     * B fades in over the same progress, matching the app's reduced-motion contract of "near-immediate
     * replacement, no large translations".
     */
    fun layers(
        offsetX: Float,
        progress: Float,
        maxFallPx: Float,
        maxRisePx: Float,
        maxEntryXPx: Float,
        reduceMotion: Boolean
    ): TransitionLayers {
        val p = progress.coerceIn(0f, 1f)
        if (reduceMotion) {
            return TransitionLayers(
                topTranslationX = 0f,
                topTranslationY = 0f,
                topAlpha = (1f - p).coerceIn(0f, 1f),
                underTranslationX = 0f,
                underTranslationY = 0f,
                underAlpha = p
            )
        }
        // A: fully faded slightly before commit completes, so it is gone (not lingering) at rest.
        val topAlpha = (1f - p / 0.9f).coerceIn(0f, 1f)
        val topTranslationY = p * maxFallPx

        // B: enters along the opposite diagonal toward its resting position (0, 0).
        // If offsetX < 0 (swipe left/next): B enters from bottom-right (+X, +Y) -> (0, 0).
        // If offsetX > 0 (swipe right/previous): B enters from bottom-left (-X, +Y) -> (0, 0).
        val horizontalSign = when {
            offsetX < 0f -> 1f
            offsetX > 0f -> -1f
            else -> 0f
        }
        val remaining = 1f - smooth(p)
        val underTranslationX = horizontalSign * remaining * maxEntryXPx
        val underTranslationY = remaining * maxRisePx
        val underAlpha = smooth(p / 0.75f)
        return TransitionLayers(
            topTranslationX = offsetX,
            topTranslationY = topTranslationY,
            topAlpha = topAlpha,
            underTranslationX = underTranslationX,
            underTranslationY = underTranslationY,
            underAlpha = underAlpha
        )
    }

    /**
     * Settle duration (ms) for completing the remaining travel after release. High release velocity
     * shortens it toward `distance / velocity` (physical continuity — the flick keeps its speed); a
     * slow release falls back to [baseMs]. Always clamped to [minMs]..[maxMs]; never negative, and the
     * caller animates to an exact target with a decelerating tween so there is no overshoot.
     */
    fun settleDurationMs(
        remainingPx: Float,
        velocityAbsPxPerSec: Float,
        minMs: Int,
        maxMs: Int,
        baseMs: Int
    ): Int {
        if (remainingPx <= 0f) return minMs
        val byVelocity = if (velocityAbsPxPerSec > 1f) {
            (remainingPx / velocityAbsPxPerSec * 1000f).toInt()
        } else {
            baseMs
        }
        return byVelocity.coerceIn(minMs, maxMs)
    }
}

// ── "Fall Away / Rise Up" tunables (dial these on-device; see §21/§22 verification) ──
private const val FA_SPAN_FRACTION = 0.85f            // finger travel mapped to full progress (× artwork width)
private const val FA_COMMIT_DISTANCE_FRACTION = 0.32f // slow-drag commit threshold (× artwork width)
private const val FA_VELOCITY_THRESHOLD_DP = 520f     // flick commit threshold (dp/s)
private const val FA_MAX_FALL_DP = 130f               // A downward travel at full progress
private const val FA_MAX_RISE_DP = 88f                // B upward travel from beneath toward rest
private const val FA_MAX_ENTRY_X_DP = 110f            // B opposite horizontal travel toward rest
private const val FA_METADATA_TRAVEL_FRACTION = 0.45f // metadata travels less than artwork, same identity/alpha
private const val FA_DIRECTION_DEADZONE_DP = 6f       // min displacement before a direction (and neighbour) is fixed
private const val FA_PREVIOUS_RESTART_THRESHOLD_MS = 3000L
private const val FA_COMMIT_MIN_MS = 90
private const val FA_COMMIT_MAX_MS = 260
private const val FA_COMMIT_BASE_MS = 220
private const val FA_CANCEL_MS = 200
private const val FA_BUTTON_MS = 300                  // neutral-start transition for transport buttons / a11y
const val EXPANDED_PLAYER_ENTER_DURATION_MS = 380
const val EXPANDED_PLAYER_EXIT_DURATION_MS = 320
const val EXPANDED_PLAYER_REDUCED_DURATION_MS = 150
internal const val FA_SWAP_OUT_MS = 110               // graceful fade for external / no-neighbour identity changes
internal const val FA_SWAP_IN_MS = 140
private const val FA_EDGE_FALLBACK_DP = 16f          // used when system-gesture insets report zero

/**
 * A single artwork tile at the player's resting geometry — the identical rounded card, border, shadow,
 * and fallback glyph the Expanded Player has always drawn. Rendered once per visible transition layer
 * (top = outgoing A, under = incoming B); the caller supplies a [graphicsLayer] modifier carrying that
 * layer's fall/rise. Artwork crossfade is off on purpose: the "Fall Away / Rise Up" motion — not a
 * dissolve, scale, blur, or 3-D trick — is what carries the change. Artwork is the primary anchor.
 */
@Composable
private fun ArtworkCard(
    snapshot: TrackTransitionSnapshot,
    isPlaying: Boolean,
    isDark: Boolean,
    breatheGlow: Float,
    artworkSize: Dp,
    modifier: Modifier = Modifier
) {
    val colors = SonaraTheme.colors
    val context = LocalContext.current
    Box(
        modifier = modifier
            .size(artworkSize)
            .shadow(
                elevation = if (isPlaying) 28.dp else 12.dp,
                shape = RoundedCornerShape(16.dp),
                clip = false,
                spotColor = if (isPlaying) colors.accent.copy(alpha = breatheGlow * 1.5f) else Color.Black.copy(alpha = 0.40f),
                ambientColor = if (isPlaying) colors.accent.copy(alpha = breatheGlow) else Color.Black.copy(alpha = 0.20f)
            )
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceVariant)
            .border(
                width = 1.dp,
                color = colors.divider,
                shape = RoundedCornerShape(16.dp)
            )
    ) {
        if (!snapshot.artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(snapshot.artworkUrl)
                    .crossfade(false)
                    .build(),
                contentDescription = snapshot.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "♪",
                    fontSize = 48.sp,
                    color = colors.secondaryText.copy(alpha = 0.5f)
                )
            }
        }
    }
}

internal fun formatTrackTitleWithViewCount(
    title: String,
    formattedCount: String?,
    primaryColor: Color,
    secondaryColor: Color
): AnnotatedString {
    val hasTitle = title.isNotBlank()
    val hasCount = !formattedCount.isNullOrBlank()
    return when {
        hasTitle && hasCount -> buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = primaryColor,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            ) {
                append(title)
            }
            withStyle(
                SpanStyle(
                    color = secondaryColor.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal
                )
            ) {
                append(" · ")
                append(formattedCount)
            }
        }
        hasCount -> buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = secondaryColor.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal
                )
            ) {
                append(formattedCount)
            }
        }
        else -> AnnotatedString(title)
    }
}

internal fun formatArtistWithViewCount(
    artist: String,
    formattedCount: String?
): String {
    val hasArtist = artist.isNotBlank()
    val hasCount = !formattedCount.isNullOrBlank()
    return when {
        hasArtist && hasCount -> "$artist · $formattedCount"
        hasCount -> formattedCount!!
        else -> artist
    }
}

/**
 * Title + artist for one song identity, at the Expanded Player's usual metadata typography. Rendered
 * once per visible transition layer so the metadata always belongs to the SAME song as the artwork it
 * accompanies (never A-artwork + B-title); the caller supplies the per-layer [graphicsLayer].
 */
@Composable
private fun TrackMetadata(
    snapshot: TrackTransitionSnapshot,
    modifier: Modifier = Modifier,
    isVideo: Boolean = false
) {
    val colors = SonaraTheme.colors
    val typography = SonaraTheme.typography
    val formattedCount = snapshot.formattedViewCount.takeIf { isVideo && !it.isNullOrBlank() }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = snapshot.title,
            style = typography.display.copy(
                fontSize = 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold
            ),
            color = colors.primaryText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        if (isVideo) {
            // Video Mode: Adaptive layout - display channel and views on one line if they fit,
            // or channel on line 1 and views on line 2 if they do not fit.
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val textMeasurer = rememberTextMeasurer()
                val artistStyle = typography.artistMetadata.copy(
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium
                )
                val countStyle = typography.artistMetadata.copy(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium
                )

                if (formattedCount.isNullOrBlank()) {
                    if (snapshot.artist.isNotBlank()) {
                        Text(
                            text = snapshot.artist,
                            style = artistStyle,
                            color = colors.secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    val inlineCountText = " · $formattedCount"
                    val maxAvailableWidthPx = constraints.maxWidth

                    val artistWidthPx = if (snapshot.artist.isNotBlank()) {
                        textMeasurer.measure(
                            text = AnnotatedString(snapshot.artist),
                            style = artistStyle,
                            maxLines = 1
                        ).size.width
                    } else 0

                    val countWidthPx = textMeasurer.measure(
                        text = AnnotatedString(inlineCountText),
                        style = artistStyle,
                        maxLines = 1
                    ).size.width

                    val canFitInline = (artistWidthPx + countWidthPx) <= maxAvailableWidthPx

                    if (canFitInline) {
                        // When both fit: display together on a single line with separator dot
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (snapshot.artist.isNotBlank()) {
                                Text(
                                    text = snapshot.artist,
                                    style = artistStyle,
                                    color = colors.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            Text(
                                text = inlineCountText,
                                style = artistStyle,
                                color = colors.secondaryText.copy(alpha = 0.85f),
                                maxLines = 1,
                                modifier = Modifier.wrapContentWidth()
                            )
                        }
                    } else {
                        // When they do not fit: display complete channel name on line 1, view count on line 2
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (snapshot.artist.isNotBlank()) {
                                Text(
                                    text = snapshot.artist,
                                    style = artistStyle,
                                    color = colors.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Text(
                                text = formattedCount,
                                style = countStyle,
                                color = colors.secondaryText.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        } else {
            // Audio Mode: Original inline layout
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (snapshot.artist.isNotBlank()) {
                    Text(
                        text = snapshot.artist,
                        style = typography.artistMetadata.copy(
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                    )
                }
            }
        }
    }
}

/**
 * Sonara Android Expanded Player.
 *
 * Direct native Compose implementation of the Web Expanded Player (ExpandedPlayer.jsx / ExpandedPlayer.css).
 * Source of truth: Visual hierarchy, artwork prominence, breathing glow, progress rail, transport controls,
 * dedicated smooth volume slider, synchronized lyrics with Romanization, and Petrol/Bone atmospheric backdrop.
 */
@Composable
fun ExpandedPlayerScreen(
    isExpanded: Boolean,
    playerState: PlayerUiState,
    audioFormat: PlaybackAudioFormat? = null,
    lyricsState: LyricsUiState,
    onCollapse: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    peekNextTrack: () -> Track? = { null },
    peekPreviousTrack: () -> Track? = { null },
    onSeek: (Float) -> Unit,
    onSeekBackward10: () -> Unit = {},
    onSeekForward10: () -> Unit = {},
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddPlaylist: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleRomanization: () -> Unit,
    isDownloaded: Boolean = false,
    isDownloading: Boolean = false,
    onToggleDownload: () -> Unit = {},
    audioOutputState: com.example.sonara.domain.model.AudioOutputState = com.example.sonara.domain.model.AudioOutputState(),
    onOpenAudioOutputSelector: () -> Unit = {},
    mediaContent: (@Composable (Modifier) -> Unit)? = null,
    videoQualityState: VideoQualityUiState? = null,
    onSelectVideoQuality: (VideoQuality) -> Unit = {},
    onOpenVideoQualitySelector: () -> Unit = {},
    videoSize: VideoSize = VideoSize.UNKNOWN,
    modifier: Modifier = Modifier
) {
    // Intercept system back button
    BackHandler(enabled = isExpanded) {
        onCollapse()
    }

    // Keep the content tree mounted while collapsed so a video WebView remains the same player
    // instance. The transition only changes its presentation; explicit close removes the session
    // from the caller and triggers normal WebView disposal.
    val visibilityTransition = updateTransition(
        targetState = isExpanded,
        label = "ExpandedPlayerVisibility"
    )
    val contentAlpha by visibilityTransition.animateFloat(
        transitionSpec = {
            if (targetState) WebEnterFade else WebExitFade
        },
        label = "ExpandedPlayerAlpha"
    ) { expanded -> if (expanded) 1f else 0f }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(if (isExpanded) 1f else -1f)
            .graphicsLayer {
                alpha = contentAlpha
                translationY = if (contentAlpha < 1f) size.height * 0.60f * (1f - contentAlpha) else 0f
            }
            .then(if (isExpanded) Modifier else Modifier.clearAndSetSemantics { })
    ) {
        ExpandedPlayerContent(
            playerState = playerState,
            audioFormat = audioFormat,
            lyricsState = lyricsState,
            isExpanded = isExpanded,
            onCollapse = onCollapse,
            onPlay = onPlay,
            onPause = onPause,
            onNext = onNext,
            onPrevious = onPrevious,
            peekNextTrack = peekNextTrack,
            peekPreviousTrack = peekPreviousTrack,
            onSeek = onSeek,
            onSeekBackward10 = onSeekBackward10,
            onSeekForward10 = onSeekForward10,
            onToggleShuffle = onToggleShuffle,
            onToggleRepeat = onToggleRepeat,
            onToggleFavorite = onToggleFavorite,
            onAddPlaylist = onAddPlaylist,
            onVolumeChange = onVolumeChange,
            onToggleMute = onToggleMute,
            onToggleRomanization = onToggleRomanization,
            isDownloaded = isDownloaded,
            isDownloading = isDownloading,
            onToggleDownload = onToggleDownload,
            audioOutputState = audioOutputState,
            onOpenAudioOutputSelector = onOpenAudioOutputSelector,
            mediaContent = mediaContent,
            videoQualityState = videoQualityState,
            onSelectVideoQuality = onSelectVideoQuality,
            onOpenVideoQualitySelector = onOpenVideoQualitySelector,
            videoSize = videoSize
        )
    }
}

@Composable
private fun ExpandedPlayerContent(
    playerState: PlayerUiState,
    audioFormat: PlaybackAudioFormat? = null,
    lyricsState: LyricsUiState,
    isExpanded: Boolean,
    onCollapse: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    peekNextTrack: () -> Track? = { null },
    peekPreviousTrack: () -> Track? = { null },
    onSeek: (Float) -> Unit,
    onSeekBackward10: () -> Unit = {},
    onSeekForward10: () -> Unit = {},
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddPlaylist: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleRomanization: () -> Unit,
    isDownloaded: Boolean = false,
    isDownloading: Boolean = false,
    onToggleDownload: () -> Unit = {},
    audioOutputState: com.example.sonara.domain.model.AudioOutputState = com.example.sonara.domain.model.AudioOutputState(),
    onOpenAudioOutputSelector: () -> Unit = {},
    mediaContent: (@Composable (Modifier) -> Unit)? = null,
    videoQualityState: VideoQualityUiState? = null,
    onSelectVideoQuality: (VideoQuality) -> Unit = {},
    onOpenVideoQualitySelector: () -> Unit = {},
    videoSize: VideoSize = VideoSize.UNKNOWN
) {
    val context = LocalContext.current
    val colors = SonaraTheme.colors
    val typography = SonaraTheme.typography
    val isDark = colors.isDark

    var viewMode by remember { mutableStateOf(ExpandedPlayerViewMode.PLAYER) }
    var showQualitySheet by remember { mutableStateOf(false) }
    val isVideo = mediaContent != null

    LaunchedEffect(showQualitySheet) {
        if (showQualitySheet) {
            onOpenVideoQualitySelector()
        }
    }

    // Reset to PLAYER view on track change or when video mode is active
    LaunchedEffect(playerState.trackId) {
        viewMode = ExpandedPlayerViewMode.PLAYER
    }
    LaunchedEffect(isVideo) {
        if (isVideo && viewMode == ExpandedPlayerViewMode.LYRICS) {
            viewMode = ExpandedPlayerViewMode.PLAYER
        }
    }

    // Breathing glow animation when playing
    val infiniteTransition = rememberInfiniteTransition(label = "ArtworkBreathe")
    val breatheGlow by infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "BreatheGlowAlpha"
    )

    val surfaceColor = colors.background
    val auroraColor = colors.surface

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceColor)
            .pointerInput(isExpanded) {
                if (!isExpanded) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        // ── Atmospheric Background Layer ──
        Box(modifier = Modifier.fillMaxSize()) {
            // Blurred Artwork Underlay with Native Crossfade
            if (!playerState.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(playerState.artworkUrl)
                        .crossfade(250)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(0.dp)),
                    alpha = if (isDark) 0.22f else 0.12f
                )
            }

            // Midnight Aurora Gradient Wash
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                auroraColor.copy(alpha = if (isDark) 0.85f else 0.90f),
                                auroraColor.copy(alpha = if (isDark) 0.40f else 0.50f),
                                surfaceColor.copy(alpha = if (isDark) 0.92f else 0.96f),
                                surfaceColor
                            )
                        )
                    )
            )

            // Subtle Top-Left Light Wash
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = if (isDark) 0.10f else 0.05f),
                                Color.Transparent
                            ),
                            radius = 900f
                        )
                    )
            )
        }

        val configuration = LocalConfiguration.current
        val isLandscapeOrientation = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        // ── Main UI Layout (with status bar & nav bar insets) ──
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = if (isLandscapeOrientation) 20.dp else 24.dp)
                .padding(top = if (isLandscapeOrientation) 6.dp else 12.dp, bottom = if (isLandscapeOrientation) 8.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ── TOP BAR (Minimize + NOW PLAYING + View / Romanize Actions) ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (isLandscapeOrientation) 4.dp else 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Minimize Button
                SonaraIconButton(
                    onClick = onCollapse,
                    contentDescription = "Minimize",
                    variant = SonaraIconButtonVariant.Ghost,
                    size = 42.dp
                ) {
                    Icon(
                        imageVector = PhosphorIcons.CornersIn,
                        contentDescription = "Minimize",
                        tint = colors.primaryText,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // 1. INCREASED FONT SIZE: Header Label "NOW PLAYING"
                Text(
                    text = "NOW PLAYING",
                    style = typography.caption.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    ),
                    color = colors.secondaryText.copy(alpha = 0.90f)
                )

                // Right Actions (Romanize toggle + Lyrics/Player toggle)
                if (isVideo) {
                    // Placeholder to preserve symmetrical layout and keep NOW PLAYING centered
                    Spacer(modifier = Modifier.size(42.dp))
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (viewMode == ExpandedPlayerViewMode.LYRICS) {
                            val isRomanized = when (lyricsState) {
                                is LyricsUiState.Synced -> lyricsState.isRomanized
                                is LyricsUiState.Plain -> lyricsState.isRomanized
                                else -> false
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (isRomanized) colors.accent else colors.surfaceVariant)
                                    .clickable(onClick = onToggleRomanization),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "aA",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isRomanized) colors.onAccent else colors.primaryText
                                )
                            }
                        }

                        // View Mode Switcher Button
                        SonaraIconButton(
                            onClick = {
                                viewMode = if (viewMode == ExpandedPlayerViewMode.PLAYER) {
                                    ExpandedPlayerViewMode.LYRICS
                                } else {
                                    ExpandedPlayerViewMode.PLAYER
                                }
                            },
                            contentDescription = if (viewMode == ExpandedPlayerViewMode.PLAYER) "Show Lyrics" else "Show Player",
                            variant = SonaraIconButtonVariant.Ghost,
                            size = 42.dp
                        ) {
                            Icon(
                                imageVector = if (viewMode == ExpandedPlayerViewMode.PLAYER) PhosphorIcons.TextAa else PhosphorIcons.MusicNote,
                                contentDescription = if (viewMode == ExpandedPlayerViewMode.PLAYER) "Show Lyrics" else "Show Player",
                                tint = colors.primaryText,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // ── BODY CONTENT AREA (Animated View Switching) ──
            AnimatedContent(
                targetState = viewMode,
                transitionSpec = {
                    fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(250))
                },
                label = "ExpandedPlayerViewModeSwitch",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { mode ->
                when (mode) {
                    ExpandedPlayerViewMode.PLAYER -> {
                        PlayerViewContent(
                            playerState = playerState,
                            audioFormat = audioFormat,
                            isPlaying = playerState.isPlaying,
                            isDark = isDark,
                            breatheGlow = breatheGlow,
                            onPlay = onPlay,
                            onPause = onPause,
                            onNext = onNext,
                            onPrevious = onPrevious,
                            peekNextTrack = peekNextTrack,
                            peekPreviousTrack = peekPreviousTrack,
                            onSeek = onSeek,
                            onSeekBackward10 = onSeekBackward10,
                            onSeekForward10 = onSeekForward10,
                            onToggleShuffle = onToggleShuffle,
                            onToggleRepeat = onToggleRepeat,
                            onToggleFavorite = onToggleFavorite,
                            onAddPlaylist = onAddPlaylist,
                            onVolumeChange = onVolumeChange,
                            onToggleMute = onToggleMute,
                            isDownloaded = isDownloaded,
                            isDownloading = isDownloading,
                            onToggleDownload = onToggleDownload,
                            audioOutputState = audioOutputState,
                            onOpenAudioOutputSelector = onOpenAudioOutputSelector,
                            mediaContent = mediaContent,
                            videoSize = videoSize,
                            videoQualityState = videoQualityState,
                            onOpenQualitySheet = {
                                showQualitySheet = true
                                onOpenVideoQualitySelector()
                            }
                        )
                    }
                    ExpandedPlayerViewMode.LYRICS -> {
                        LyricsViewContent(
                            state = lyricsState,
                            playerState = playerState,
                            onSeek = onSeek
                        )
                    }
                }
            }
        }

        if (showQualitySheet && videoQualityState != null) {
            VideoQualityBottomSheet(
                state = videoQualityState,
                onSelect = onSelectVideoQuality,
                onDismiss = { showQualitySheet = false }
            )
        }
    }
}

enum class ExpandedPlayerLayoutMode {
    PORTRAIT,
    LANDSCAPE
}

fun resolveExpandedPlayerLayoutMode(width: Dp, height: Dp): ExpandedPlayerLayoutMode =
    if (width > height) ExpandedPlayerLayoutMode.LANDSCAPE else ExpandedPlayerLayoutMode.PORTRAIT

fun calculateLandscapeArtworkSize(availableHeight: Dp): Dp {
    val minClamp = if (availableHeight < 240.dp) 100.dp else 140.dp
    return ((availableHeight - 90.dp) * 0.72f).coerceIn(minClamp, 240.dp)
}

fun resolveIsCompactLandscape(isLandscape: Boolean, availableWidth: Dp): Boolean {
    return isLandscape && availableWidth < 700.dp
}

data class LyricsPaddings(val top: Dp, val bottom: Dp)

fun calculateSyncedLyricsPaddings(isLandscape: Boolean, maxHeight: Dp): LyricsPaddings {
    val top = if (isLandscape) {
        ((maxHeight - 60.dp) * 0.40f).coerceIn(40.dp, 100.dp)
    } else {
        220.dp
    }
    val bottom = if (isLandscape) {
        ((maxHeight - 60.dp) * 0.50f).coerceIn(60.dp, 140.dp)
    } else {
        280.dp
    }
    return LyricsPaddings(top, bottom)
}

fun calculatePlainLyricsPaddings(isLandscape: Boolean): LyricsPaddings {
    return if (isLandscape) {
        LyricsPaddings(top = 16.dp, bottom = 48.dp)
    } else {
        LyricsPaddings(top = 40.dp, bottom = 120.dp)
    }
}


private data class ExpandedLayoutMetrics(
    val artworkSize: Dp,
    val artworkToMetaGap: Dp,
    val metaToProgressGap: Dp,
    val progressToTransportGap: Dp,
    val transportToVolumeGap: Dp
)

/**
 * Video Action Controls: Symmetrical Download & Quality pill controls placed side by side.
 */
@Composable
private fun VideoActionControlsRow(
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onToggleDownload: () -> Unit,
    qualityState: VideoQualityUiState,
    onOpenQualitySheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VideoDownloadButton(
            isDownloaded = isDownloaded,
            isDownloading = isDownloading,
            onClick = onToggleDownload,
            modifier = Modifier.weight(1f, fill = false)
        )
        VideoQualitySelectorButton(
            state = qualityState,
            onClick = onOpenQualitySheet,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun VideoDownloadButton(
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SonaraTheme.colors
    val typography = SonaraTheme.typography
    val label = when {
        isDownloading -> stringResource(R.string.action_downloading)
        isDownloaded -> stringResource(R.string.action_downloaded)
        else -> stringResource(R.string.action_download)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (isDownloaded) colors.accent.copy(alpha = 0.15f) else colors.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, if (isDownloaded) colors.accent.copy(alpha = 0.35f) else colors.surfaceVariant),
        modifier = modifier.height(36.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isDownloading) {
                SonaraLoadingIndicator(
                    size = 14.dp,
                    color = colors.accent
                )
            } else {
                Icon(
                    imageVector = if (isDownloaded) PhosphorIcons.CheckCircle else PhosphorIcons.DownloadSimple,
                    contentDescription = null,
                    tint = if (isDownloaded) colors.accent else colors.primaryText,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = typography.caption.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (isDownloaded) colors.accent else colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VideoQualitySelectorButton(
    state: VideoQualityUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SonaraTheme.colors
    val typography = SonaraTheme.typography
    val availableOptions = remember(state.availableQualityOptions, state.availableQualities, state.availableHeights) {
        if (state.availableQualityOptions.isNotEmpty()) {
            state.availableQualityOptions.map { it.quality }.filter { it != VideoQuality.AUTO }.distinct()
        } else {
            val raw = if (state.availableQualities.isNotEmpty()) {
                state.availableQualities
            } else {
                state.availableHeights.mapNotNull { height ->
                    VideoQuality.of(height, null)
                }
            }
            raw.filter { it != VideoQuality.AUTO }.distinct()
        }
    }
    val canOpen = !state.isPreparing && (availableOptions.size > 1 || state.availableHeights.size > 1)
    val label = when {
        state.isPreparing -> stringResource(R.string.video_quality_preparing)
        state.actualQuality != null -> state.actualQuality.label
        state.actualHeight != null -> "${state.actualHeight}p"
        availableOptions.size == 1 -> availableOptions.single().label
        state.availableHeights.size == 1 -> "${state.availableHeights.single()}p"
        else -> state.requestedQuality.label
    }

    Surface(
        onClick = onClick,
        enabled = canOpen,
        shape = RoundedCornerShape(10.dp),
        color = colors.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, colors.surfaceVariant),
        modifier = modifier.height(36.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = PhosphorIcons.SlidersHorizontal,
                contentDescription = null,
                tint = colors.primaryText.copy(alpha = if (canOpen) 1f else 0.5f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = typography.caption.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = colors.primaryText.copy(alpha = if (canOpen) 1f else 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoQualityBottomSheet(
    state: VideoQualityUiState,
    onSelect: (VideoQuality) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = SonaraTheme.colors
    val typography = SonaraTheme.typography
    val configuration = LocalConfiguration.current
    val isCompactHeight = configuration.screenHeightDp < 480
    val maxSheetHeight = if (isCompactHeight) {
        (configuration.screenHeightDp.dp * 0.85f).coerceAtLeast(220.dp)
    } else {
        configuration.screenHeightDp.dp * 0.55f
    }

    val availableOptions: List<VideoQualityOption> = remember(
        state.availableQualityOptions,
        state.availableQualities,
        state.availableHeights
    ) {
        if (state.availableQualityOptions.isNotEmpty()) {
            state.availableQualityOptions
                .filter { it.quality != VideoQuality.AUTO }
                .distinctBy { it.quality }
                .sortedWith(
                    compareByDescending<VideoQualityOption> { it.quality.requestedHeight ?: 0 }
                        .thenByDescending { it.quality.targetFps ?: 0 }
                )
        } else {
            val raw = if (state.availableQualities.isNotEmpty()) {
                state.availableQualities
            } else {
                state.availableHeights.mapNotNull { height ->
                    VideoQuality.of(height, null)
                }
            }
            raw.filter { it != VideoQuality.AUTO }
                .distinct()
                .sortedWith(
                    compareByDescending<VideoQuality> { it.requestedHeight ?: 0 }
                        .thenByDescending { it.targetFps ?: 0 }
                )
                .map { VideoQualityOption(it, isSupported = true) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = colors.secondaryText.copy(alpha = 0.40f)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                    )
                )
                .heightIn(max = maxSheetHeight)
                .padding(horizontal = 20.dp)
                .padding(bottom = if (isCompactHeight) 12.dp else 16.dp)
        ) {
            // Header
            Text(
                text = stringResource(R.string.video_quality_title),
                style = typography.cardTitle.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.primaryText
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.video_quality_subtitle),
                style = typography.caption.copy(
                    fontSize = 12.5.sp
                ),
                color = colors.secondaryText
            )
            Spacer(modifier = Modifier.height(14.dp))

            // Auto Selection Card
            val isAutoSelected = state.requestedQuality == VideoQuality.AUTO
            val currentStreamingText = remember(isAutoSelected, state.actualHeight, state.actualQuality) {
                if (isAutoSelected && state.actualHeight != null) {
                    val heightStr = "${state.actualHeight}p"
                    val fps = state.actualQuality?.targetFps
                    if (fps != null && fps >= 50) {
                        "Currently streaming in $heightStr · $fps FPS"
                    } else {
                        "Currently streaming in $heightStr"
                    }
                } else {
                    null
                }
            }

            AutoQualityCard(
                isSelected = isAutoSelected,
                streamingInfo = currentStreamingText,
                onClick = {
                    onSelect(VideoQuality.AUTO)
                    onDismiss()
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Scrollable Manual Resolution List
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                availableOptions.forEach { option ->
                    val quality = option.quality
                    val isSelected = !isAutoSelected && (
                        quality == state.actualQuality ||
                        (state.actualQuality == null && quality == state.requestedQuality)
                    )
                    VideoQualityOptionRow(
                        option = option,
                        isSelected = isSelected,
                        onClick = {
                            if (option.isSupported) {
                                onSelect(quality)
                                onDismiss()
                            }
                        }
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun AutoQualityCard(
    isSelected: Boolean,
    streamingInfo: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SonaraTheme.colors
    val typography = SonaraTheme.typography

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) colors.accent.copy(alpha = 0.12f) else colors.surfaceVariant.copy(alpha = 0.50f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) colors.accent.copy(alpha = 0.40f) else colors.surfaceVariant.copy(alpha = 0.60f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Auto (Recommended)",
                    style = typography.body.copy(
                        fontSize = 14.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = if (isSelected) colors.accent else colors.primaryText
                )
                Text(
                    text = stringResource(R.string.video_quality_auto_desc),
                    style = typography.caption.copy(fontSize = 12.sp),
                    color = colors.secondaryText
                )
                if (isSelected && !streamingInfo.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = streamingInfo,
                        style = typography.caption.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.accent
                    )
                }
            }

            if (isSelected) {
                Icon(
                    imageVector = PhosphorIcons.Check,
                    contentDescription = "Selected",
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun VideoQualityOptionRow(
    option: VideoQualityOption,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val quality = option.quality
    val isSupported = option.isSupported
    val colors = SonaraTheme.colors
    val typography = SonaraTheme.typography

    Surface(
        onClick = onClick,
        enabled = isSupported,
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) colors.accent.copy(alpha = 0.12f) else Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp, max = 52.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val height = quality.requestedHeight ?: 0
                val resolutionText = if (height > 0) "${height}p" else quality.label
                val textColor = when {
                    isSelected -> colors.accent
                    !isSupported -> colors.secondaryText.copy(alpha = 0.45f)
                    else -> colors.primaryText
                }

                Column(
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = resolutionText,
                            style = typography.body.copy(
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = textColor
                        )

                        // Resolution Badge: 8K for 4320p, 4K for 2160p, 2K for 1440p, FHD for 1080p, HD for 720p
                        val qualityBadgeText = when (height) {
                            4320 -> "8K"
                            2160 -> "4K"
                            1440 -> "2K"
                            1080 -> "FHD"
                            720 -> "HD"
                            else -> null
                        }
                        if (qualityBadgeText != null) {
                            val badgeColor = when {
                                isSelected -> colors.accent
                                !isSupported -> colors.secondaryText.copy(alpha = 0.45f)
                                else -> colors.secondaryText
                            }
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (isSelected) colors.accent.copy(alpha = 0.22f) else colors.surfaceVariant.copy(alpha = if (isSupported) 1f else 0.5f),
                                modifier = Modifier.padding(vertical = 1.dp)
                            ) {
                                Text(
                                    text = qualityBadgeText,
                                    style = typography.caption.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = badgeColor,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                )
                            }
                        }

                        // Distinctive frame-rate badge: only show 60 FPS (or >= 50 FPS) when genuinely available.
                        // Redundant 30 FPS badges are omitted.
                        if (quality.targetFps != null && quality.targetFps >= 50) {
                            val badgeColor = when {
                                isSelected -> colors.accent
                                !isSupported -> colors.secondaryText.copy(alpha = 0.45f)
                                else -> colors.secondaryText
                            }
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (isSelected) colors.accent.copy(alpha = 0.22f) else colors.surfaceVariant.copy(alpha = if (isSupported) 1f else 0.5f),
                                modifier = Modifier.padding(vertical = 1.dp)
                            ) {
                                Text(
                                    text = "${quality.targetFps} FPS",
                                    style = typography.caption.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = badgeColor,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                )
                            }
                        }
                    }

                    if (!isSupported) {
                        val reasonText = option.unsupportedReason ?: stringResource(R.string.video_quality_unsupported_device)
                        Text(
                            text = reasonText,
                            style = typography.caption.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            color = colors.secondaryText.copy(alpha = 0.55f)
                        )
                    }
                }
            }

            if (isSelected) {
                Icon(
                    imageVector = PhosphorIcons.Check,
                    contentDescription = "Selected",
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun VideoQualityOptionRow(
    quality: VideoQuality,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    VideoQualityOptionRow(
        option = VideoQualityOption(quality = quality, isSupported = true),
        isSelected = isSelected,
        onClick = onClick,
        modifier = modifier
    )
}

/**
 * Main Player View: Centered Composition with Dominant Artwork, Clear Controls Hierarchy & Volume Row.
 */
@Composable
private fun PlayerViewContent(
    playerState: PlayerUiState,
    audioFormat: PlaybackAudioFormat? = null,
    isPlaying: Boolean,
    isDark: Boolean,
    breatheGlow: Float,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    peekNextTrack: () -> Track? = { null },
    peekPreviousTrack: () -> Track? = { null },
    onSeek: (Float) -> Unit,
    onSeekBackward10: () -> Unit = {},
    onSeekForward10: () -> Unit = {},
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddPlaylist: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    isDownloaded: Boolean = false,
    isDownloading: Boolean = false,
    onToggleDownload: () -> Unit = {},
    audioOutputState: com.example.sonara.domain.model.AudioOutputState = com.example.sonara.domain.model.AudioOutputState(),
    onOpenAudioOutputSelector: () -> Unit = {},
    mediaContent: (@Composable (Modifier) -> Unit)? = null,
    videoSize: VideoSize = VideoSize.UNKNOWN,
    videoQualityState: VideoQualityUiState? = null,
    onOpenQualitySheet: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = SonaraTheme.colors
    val typography = SonaraTheme.typography

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val availableHeight = maxHeight
        val availableWidth = maxWidth
        val isVideo = mediaContent != null
        val layoutMode = resolveExpandedPlayerLayoutMode(availableWidth, availableHeight)
        val isLandscape = layoutMode == ExpandedPlayerLayoutMode.LANDSCAPE

        // Balanced scaling ensuring artwork is close to screen center with natural spacing
        val baseMetrics = when {
            isLandscape -> ExpandedLayoutMetrics(
                artworkSize = calculateLandscapeArtworkSize(availableHeight),
                artworkToMetaGap = 8.dp,
                metaToProgressGap = 10.dp,
                progressToTransportGap = 10.dp,
                transportToVolumeGap = 10.dp
            )
            availableHeight < 560.dp -> ExpandedLayoutMetrics(
                artworkSize = 190.dp,
                artworkToMetaGap = 14.dp,
                metaToProgressGap = 10.dp,
                progressToTransportGap = 10.dp,
                transportToVolumeGap = 10.dp
            )
            availableHeight < 680.dp -> ExpandedLayoutMetrics(
                artworkSize = 235.dp,
                artworkToMetaGap = 20.dp,
                metaToProgressGap = 14.dp,
                progressToTransportGap = 12.dp,
                transportToVolumeGap = 14.dp
            )
            else -> ExpandedLayoutMetrics(
                artworkSize = 270.dp,
                artworkToMetaGap = 24.dp,
                metaToProgressGap = 16.dp,
                progressToTransportGap = 14.dp,
                transportToVolumeGap = 18.dp
            )
        }

        val metrics = if (isVideo) {
            baseMetrics.copy(
                artworkToMetaGap = minOf(baseMetrics.artworkToMetaGap, 14.dp),
                metaToProgressGap = minOf(baseMetrics.metaToProgressGap, 10.dp)
            )
        } else {
            baseMetrics
        }

        val contentWidth = (minOf(availableWidth, 440.dp) - 8.dp).coerceAtLeast(0.dp)
        val controlsReservedHeight = 44.dp +
            metrics.artworkToMetaGap +
            38.dp +
            (if (videoQualityState != null) 46.dp else 0.dp) +
            metrics.metaToProgressGap +
            64.dp +
            metrics.progressToTransportGap +
            32.dp +
            metrics.transportToVolumeGap +
            28.dp +
            10.dp +
            16.dp

        val maxRegionHeight = (availableHeight - controlsReservedHeight).coerceAtLeast(140.dp)
        val layoutResult = VideoLayoutCalculator.calculateFittedDimensions(
            containerWidth = contentWidth.value,
            containerHeight = maxRegionHeight.value,
            videoWidth = videoSize.width,
            videoHeight = videoSize.height,
            unappliedRotationDegrees = videoSize.unappliedRotationDegrees,
            pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio
        )
        val fittedWidth = layoutResult.width.dp
        val fittedHeight = layoutResult.height.dp
        val regionHeight = if (layoutResult.isWidthConstrained) fittedHeight else maxRegionHeight

        // ── "Fall Away / Rise Up" swipe-to-skip state (Expanded-Player-local, gesture-driven) ──
        val reduceMotion = LocalReduceMotion.current
        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current

        val artworkWidthPx = with(density) { metrics.artworkSize.toPx() }
        val spanPx = artworkWidthPx * FA_SPAN_FRACTION
        val commitDistancePx = artworkWidthPx * FA_COMMIT_DISTANCE_FRACTION
        val velocityThresholdPx = with(density) { FA_VELOCITY_THRESHOLD_DP.dp.toPx() }
        val maxFallPx = with(density) { FA_MAX_FALL_DP.dp.toPx() }
        val maxRisePx = with(density) { FA_MAX_RISE_DP.dp.toPx() }
        val maxEntryXPx = with(density) { FA_MAX_ENTRY_X_DP.dp.toPx() }
        val deadzonePx = with(density) { FA_DIRECTION_DEADZONE_DP.dp.toPx() }
        val edgeFallbackPx = with(density) { FA_EDGE_FALLBACK_DP.dp.toPx() }

        // Cooperative Android system-gesture bands: never begin a skip inside the edge strips the OS
        // reserves for the Back gesture. Read live; fall back to a fixed band if they report zero.
        val systemGestureInsets = WindowInsets.systemGestures
        val leftExclusionPx = maxOf(
            systemGestureInsets.getLeft(density, layoutDirection).toFloat(),
            edgeFallbackPx
        )
        val rightExclusionPx = maxOf(
            systemGestureInsets.getRight(density, layoutDirection).toFloat(),
            edgeFallbackPx
        )

        // Signed horizontal finger displacement — the single timeline that drives BOTH layers.
        val drag = remember { Animatable(0f) }
        // Graceful-crossfade alpha for identity changes we did NOT drive with a gesture.
        val swapAlpha = remember { Animatable(1f) }
        val velocityTracker = remember { VelocityTracker() }

        // Live identity of the currently-playing track (derived from playback state).
        val livePlayerSnapshot = remember(
            playerState.trackId,
            playerState.effectiveTitle,
            playerState.artistName,
            playerState.artworkUrl,
            playerState.formattedViewCount
        ) {
            TrackTransitionSnapshot(
                trackId = playerState.trackId,
                title = playerState.effectiveTitle,
                artist = playerState.artistName,
                artworkUrl = playerState.artworkUrl,
                formattedViewCount = playerState.formattedViewCount
            )
        }

        // Two layers: `top` = resting/outgoing song A, `under` = incoming song B (physically beneath A).
        var topSnapshot by remember { mutableStateOf(livePlayerSnapshot) }
        var underSnapshot by remember { mutableStateOf<TrackTransitionSnapshot?>(null) }
        var settleJob by remember { mutableStateOf<Job?>(null) }
        // Whether the in-flight settle resolves to a committed skip (promote B) or a cancel (keep A).
        var inFlightCommit by remember { mutableStateOf(false) }

        // Keep the long-lived pointer coroutine reading the latest callbacks/state without restarting.
        val latestPlayerState by rememberUpdatedState(playerState)
        val latestPeekNext by rememberUpdatedState(peekNextTrack)
        val latestPeekPrevious by rememberUpdatedState(peekPreviousTrack)
        val latestOnNext by rememberUpdatedState(onNext)
        val latestOnPrevious by rememberUpdatedState(onPrevious)

        // Finalize any in-flight settle instantly (cancel/replace — never queue) so a new gesture starts
        // from a clean base. Promotes B only if the interrupted settle was a commit.
        fun finalizeInFlight() {
            settleJob?.cancel()
            settleJob = null
            val neighbor = underSnapshot
            if (inFlightCommit && neighbor != null) {
                topSnapshot = neighbor
            }
            inFlightCommit = false
            underSnapshot = null
            scope.launch { drag.snapTo(0f) }
        }

        // Commit a skip: fire playback, then complete the remaining travel from the finger's current
        // position (no jump-to-zero) and promote B onto the top layer once A has fully fallen away.
        fun commitSkip(forward: Boolean, releaseVelocityX: Float) {
            if (forward) latestOnNext() else latestOnPrevious()
            val neighbor = underSnapshot
            if (reduceMotion || neighbor == null) {
                // No revealed neighbour (async recommendation, or previous == restart): don't fall away.
                // Return the anchor to rest; the reconcile effect adopts the real track when it lands.
                // Under reduced motion with a known neighbour, replace immediately (no fall, no flash).
                if (reduceMotion && neighbor != null) topSnapshot = neighbor
                underSnapshot = null
                inFlightCommit = false
                settleJob?.cancel()
                settleJob = scope.launch {
                    if (reduceMotion) drag.snapTo(0f)
                    else drag.animateTo(0f, tween(FA_CANCEL_MS, easing = FastOutSlowInEasing))
                }
                return
            }
            val target = if (forward) -spanPx else spanPx
            val remaining = kotlin.math.abs(target - drag.value)
            val duration = FallAwayRiseUp.settleDurationMs(
                remainingPx = remaining,
                velocityAbsPxPerSec = kotlin.math.abs(releaseVelocityX),
                minMs = FA_COMMIT_MIN_MS,
                maxMs = FA_COMMIT_MAX_MS,
                baseMs = FA_COMMIT_BASE_MS
            )
            inFlightCommit = true
            settleJob?.cancel()
            settleJob = scope.launch {
                drag.animateTo(target, tween(duration, easing = FastOutSlowInEasing))
                topSnapshot = neighbor
                underSnapshot = null
                inFlightCommit = false
                drag.snapTo(0f)
            }
        }

        // Cancelled swipe: reverse naturally back to A. No playback change; B sinks back and fades out.
        fun settleCancel() {
            inFlightCommit = false
            settleJob?.cancel()
            settleJob = scope.launch {
                if (reduceMotion) drag.snapTo(0f)
                else drag.animateTo(0f, tween(FA_CANCEL_MS, easing = FastOutSlowInEasing))
                underSnapshot = null
            }
        }

        // Transport buttons / a11y actions: same physics with a neutral (straight-up) start.
        fun buttonSkip(forward: Boolean) {
            finalizeInFlight()
            val neighbor = if (forward) {
                latestPeekNext()?.toTransitionSnapshot(isVideo = isVideo)
            } else if (latestPlayerState.currentPositionMs <= FA_PREVIOUS_RESTART_THRESHOLD_MS) {
                latestPeekPrevious()?.toTransitionSnapshot(isVideo = isVideo)
            } else {
                null
            }
            if (forward) latestOnNext() else latestOnPrevious()
            if (reduceMotion || neighbor == null) return  // reconcile effect adopts the new track
            underSnapshot = neighbor
            inFlightCommit = true
            settleJob?.cancel()
            settleJob = scope.launch {
                drag.snapTo(0f)
                drag.animateTo(
                    if (forward) -spanPx else spanPx,
                    tween(FA_BUTTON_MS, easing = FastOutSlowInEasing)
                )
                topSnapshot = neighbor
                underSnapshot = null
                inFlightCommit = false
                drag.snapTo(0f)
            }
        }

        // Adopt track changes we did NOT drive (autoplay-next, external control, or an async
        // recommendation landing after a null-neighbour commit) — but only while idle, so an active
        // gesture/settle stays authoritative and converges via promote.
        LaunchedEffect(livePlayerSnapshot) {
            if (drag.value != 0f || settleJob?.isActive == true || underSnapshot != null) return@LaunchedEffect
            if (topSnapshot == livePlayerSnapshot) return@LaunchedEffect
            val sameTrack = topSnapshot.trackId == livePlayerSnapshot.trackId
            val fromNothing = topSnapshot.trackId.isNullOrBlank()
            if (reduceMotion || sameTrack || fromNothing) {
                topSnapshot = livePlayerSnapshot
            } else {
                swapAlpha.snapTo(1f)
                swapAlpha.animateTo(0f, tween(FA_SWAP_OUT_MS, easing = FastOutLinearInEasing))
                topSnapshot = livePlayerSnapshot
                swapAlpha.animateTo(1f, tween(FA_SWAP_IN_MS, easing = FastOutSlowInEasing))
            }
        }

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1000.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // ── LEFT COLUMN: TRACK IDENTITY (Artwork / Video + Track Info) ──
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (isVideo) {
                        val videoContainerWidth = (availableWidth * 0.44f - 16.dp).coerceAtLeast(180.dp)
                        val videoContainerHeight = (availableHeight - 80.dp).coerceAtLeast(140.dp)
                        val landscapeVideoLayout = VideoLayoutCalculator.calculateFittedDimensions(
                            containerWidth = videoContainerWidth.value,
                            containerHeight = videoContainerHeight.value,
                            videoWidth = videoSize.width,
                            videoHeight = videoSize.height,
                            unappliedRotationDegrees = videoSize.unappliedRotationDegrees,
                            pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio
                        )
                        Box(
                            modifier = Modifier
                                .width(videoContainerWidth)
                                .height(if (landscapeVideoLayout.isWidthConstrained) landscapeVideoLayout.height.dp else videoContainerHeight)
                                .background(Color.Black, shape = RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            mediaContent?.invoke(
                                Modifier.size(
                                    width = landscapeVideoLayout.width.dp,
                                    height = landscapeVideoLayout.height.dp
                                )
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(metrics.artworkSize + 12.dp)
                                .pointerInput(reduceMotion, metrics.artworkSize) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val startX = down.position.x
                                        val containerWidthPx = size.width.toFloat()

                                        if (startX < leftExclusionPx || startX > containerWidthPx - rightExclusionPx) {
                                            return@awaitEachGesture
                                        }

                                        finalizeInFlight()
                                        velocityTracker.resetTracking()
                                        velocityTracker.addPosition(down.uptimeMillis, down.position)

                                        var totalAbsX = 0f
                                        var totalAbsY = 0f
                                        var directionResolved = false

                                        val dragCompleted = drag(down.id) { change ->
                                            val dx = change.positionChange().x
                                            val dy = change.positionChange().y
                                            totalAbsX += kotlin.math.abs(dx)
                                            totalAbsY += kotlin.math.abs(dy)

                                            if (!directionResolved && totalAbsY > totalAbsX * 1.5f && totalAbsX < deadzonePx * 3f) {
                                                return@drag
                                            }

                                            change.consume()
                                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                                            val projected = drag.value + dx
                                            if (!directionResolved && kotlin.math.abs(projected) >= deadzonePx) {
                                                directionResolved = true
                                            }
                                            if (directionResolved) {
                                                val desiredUnder = when {
                                                    projected < 0f -> latestPeekNext()?.toTransitionSnapshot(isVideo = isVideo)
                                                    projected > 0f &&
                                                        latestPlayerState.currentPositionMs <= FA_PREVIOUS_RESTART_THRESHOLD_MS ->
                                                        latestPeekPrevious()?.toTransitionSnapshot(isVideo = isVideo)
                                                    else -> null
                                                }
                                                if (desiredUnder?.trackId != underSnapshot?.trackId) {
                                                    underSnapshot = desiredUnder
                                                }
                                            }

                                            scope.launch {
                                                drag.snapTo((drag.value + dx).coerceIn(-spanPx, spanPx))
                                            }
                                        }

                                        if (!dragCompleted) {
                                            settleCancel()
                                        } else {
                                            val velocityX = velocityTracker.calculateVelocity().x
                                            when (
                                                FallAwayRiseUp.decideCommit(
                                                    offsetX = drag.value,
                                                    velocityX = velocityX,
                                                    distanceThresholdPx = commitDistancePx,
                                                    velocityThresholdPx = velocityThresholdPx
                                                )
                                            ) {
                                                SkipIntent.NEXT -> commitSkip(forward = true, releaseVelocityX = velocityX)
                                                SkipIntent.PREVIOUS -> commitSkip(forward = false, releaseVelocityX = velocityX)
                                                SkipIntent.CANCEL -> settleCancel()
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val under = underSnapshot
                            if (under != null) {
                                ArtworkCard(
                                    snapshot = under,
                                    isPlaying = isPlaying,
                                    isDark = isDark,
                                    breatheGlow = breatheGlow,
                                    artworkSize = metrics.artworkSize,
                                    modifier = Modifier.graphicsLayer {
                                        val p = FallAwayRiseUp.progressForOffset(drag.value, spanPx)
                                        val l = FallAwayRiseUp.layers(drag.value, p, maxFallPx, maxRisePx, maxEntryXPx, reduceMotion)
                                        translationX = l.underTranslationX
                                        translationY = l.underTranslationY
                                        alpha = l.underAlpha
                                    }
                                )
                            }
                            ArtworkCard(
                                snapshot = topSnapshot,
                                isPlaying = isPlaying,
                                isDark = isDark,
                                breatheGlow = breatheGlow,
                                artworkSize = metrics.artworkSize,
                                modifier = Modifier
                                    .graphicsLayer {
                                        val p = FallAwayRiseUp.progressForOffset(drag.value, spanPx)
                                        val l = FallAwayRiseUp.layers(drag.value, p, maxFallPx, maxRisePx, maxEntryXPx, reduceMotion)
                                        translationX = l.topTranslationX
                                        translationY = l.topTranslationY
                                        alpha = l.topAlpha * swapAlpha.value
                                    }
                                    .semantics {
                                        customActions = listOf(
                                            CustomAccessibilityAction("Next track") {
                                                buttonSkip(forward = true)
                                                true
                                            },
                                            CustomAccessibilityAction("Previous track") {
                                                buttonSkip(forward = false)
                                                true
                                            }
                                        )
                                    }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // ── METADATA & QUICK ACTIONS ROW ──
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            val under = underSnapshot
                            if (under != null) {
                                TrackMetadata(
                                    snapshot = under,
                                    modifier = Modifier.graphicsLayer {
                                        val p = FallAwayRiseUp.progressForOffset(drag.value, spanPx)
                                        val l = FallAwayRiseUp.layers(drag.value, p, maxFallPx, maxRisePx, maxEntryXPx, reduceMotion)
                                        translationY = l.underTranslationY * FA_METADATA_TRAVEL_FRACTION
                                        alpha = l.underAlpha
                                    },
                                    isVideo = isVideo
                                )
                            }
                            TrackMetadata(
                                snapshot = topSnapshot,
                                modifier = Modifier.graphicsLayer {
                                    val p = FallAwayRiseUp.progressForOffset(drag.value, spanPx)
                                    val l = FallAwayRiseUp.layers(drag.value, p, maxFallPx, maxRisePx, maxEntryXPx, reduceMotion)
                                    translationY = l.topTranslationY * FA_METADATA_TRAVEL_FRACTION
                                    alpha = l.topAlpha * swapAlpha.value
                                },
                                isVideo = isVideo
                            )
                        }

                        // Quick Action Buttons (Favorite + Playlist + Download)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SonaraIconButton(
                                onClick = onToggleFavorite,
                                contentDescription = "Toggle Favorite",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = if (playerState.isFavorite) PhosphorIcons.HeartFilled else PhosphorIcons.Heart,
                                    contentDescription = "Toggle Favorite",
                                    tint = if (playerState.isFavorite) colors.favoriteActive else colors.secondaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            SonaraIconButton(
                                onClick = onAddPlaylist,
                                contentDescription = "Add to Playlist",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.ListPlus,
                                    contentDescription = "Add to Playlist",
                                    tint = colors.secondaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            if (videoQualityState == null) {
                                SonaraIconButton(
                                    onClick = onToggleDownload,
                                    contentDescription = if (isDownloaded) stringResource(R.string.action_downloaded) else stringResource(R.string.action_download),
                                    variant = SonaraIconButtonVariant.Ghost,
                                    size = 38.dp
                                ) {
                                    if (isDownloading) {
                                        SonaraLoadingIndicator(
                                            size = 18.dp,
                                            color = colors.accent
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isDownloaded) PhosphorIcons.CheckCircle else PhosphorIcons.DownloadSimple,
                                            contentDescription = if (isDownloaded) stringResource(R.string.action_downloaded) else stringResource(R.string.action_download),
                                            tint = if (isDownloaded) colors.accent else colors.secondaryText,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!isVideo && availableHeight >= 220.dp) {
                        Spacer(modifier = Modifier.height(4.dp))
                        ExpandedPlaybackQuality(
                            mediaId = playerState.trackId,
                            audioFormat = audioFormat,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            isVideo = false,
                            errorMessage = playerState.errorMessage
                        )
                    } else if (isVideo && videoQualityState != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        VideoActionControlsRow(
                            isDownloaded = isDownloaded,
                            isDownloading = isDownloading,
                            onToggleDownload = onToggleDownload,
                            qualityState = videoQualityState,
                            onOpenQualitySheet = onOpenQualitySheet
                        )
                    }
                }

                // ── RIGHT COLUMN: PLAYBACK INTERACTIONS & CONTROLS ──
                Column(
                    modifier = Modifier
                        .weight(1.15f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // 1. Playback Progress Rail & Timestamps
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ExpandedSegmentedProgressRail(
                            progress = if (playerState.isLive) 1f else playerState.progress,
                            onSeek = if (playerState.isLive) { {} } else onSeek,
                            isDark = isDark,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp)
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (playerState.isPositionAvailable) {
                                    formatTime(playerState.currentPositionMs / 1000L)
                                } else {
                                    "--:--"
                                },
                                style = typography.playbackTiming.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.secondaryText
                            )
                            if (playerState.isLive) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(colors.accent.copy(alpha = 0.2f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "LIVE",
                                        style = typography.playbackTiming.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = colors.accent
                                    )
                                }
                            } else if (playerState.isUpcoming) {
                                Text(
                                    text = "UPCOMING",
                                    style = typography.playbackTiming.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.secondaryText
                                )
                            } else {
                                Text(
                                    text = if (playerState.durationMs > 0L) formatTime(playerState.durationMs / 1000L) else "--:--",
                                    style = typography.playbackTiming.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.secondaryText
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 2. Transport Controls (Adaptive for Compact vs Standard Landscape)
                    val inactiveTransportTint = if (isVideo) colors.primaryText.copy(alpha = 0.75f) else colors.secondaryText.copy(alpha = 0.60f)
                    val shuffleTint = if (playerState.isShuffled) colors.accent else inactiveTransportTint
                    val repeatTint = if (playerState.repeatMode != 0) colors.accent else inactiveTransportTint
                    val repeatIcon = if (playerState.repeatMode == 2) PhosphorIcons.RepeatOnce else PhosphorIcons.Repeat
                    val isCompactLandscape = resolveIsCompactLandscape(isLandscape, availableWidth)

                    if (isCompactLandscape) {
                        // Secondary Mode Toggles Row (Shuffle far-left, Repeat far-right: generous spacing, 0 touch overlap)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SonaraIconButton(
                                onClick = onToggleShuffle,
                                contentDescription = "Toggle Shuffle",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Shuffle,
                                    contentDescription = "Toggle Shuffle",
                                    tint = shuffleTint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            SonaraIconButton(
                                onClick = onToggleRepeat,
                                contentDescription = "Toggle Repeat",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = repeatIcon,
                                    contentDescription = "Toggle Repeat",
                                    tint = repeatTint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Primary 5-Button Playback Transport (wide non-overlapping 48dp bounds)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SonaraIconButton(
                                onClick = { buttonSkip(forward = false) },
                                contentDescription = "Previous Track",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.SkipBack,
                                    contentDescription = "Previous Track",
                                    tint = colors.primaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            SonaraIconButton(
                                onClick = onSeekBackward10,
                                contentDescription = "Seek backward 10 seconds",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay10,
                                    contentDescription = "Seek backward 10 seconds",
                                    tint = colors.primaryText,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .shadow(
                                        elevation = 12.dp,
                                        shape = CircleShape,
                                        spotColor = colors.accent.copy(alpha = 0.45f),
                                        ambientColor = colors.accent.copy(alpha = 0.25f)
                                    )
                                    .clip(CircleShape)
                                    .background(colors.accent)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            if (isPlaying) onPause() else onPlay()
                                        }
                                    )
                                    .semantics {
                                        contentDescription = if (isPlaying) "Pause" else "Play"
                                        role = Role.Button
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (playerState.isBuffering) {
                                    SonaraLoadingIndicator(size = 26.dp, color = colors.onAccent)
                                } else {
                                    PlayPauseMorph(
                                        isPlaying = isPlaying,
                                        size = 26.dp,
                                        color = colors.onAccent
                                    )
                                }
                            }

                            SonaraIconButton(
                                onClick = onSeekForward10,
                                contentDescription = "Seek forward 10 seconds",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward10,
                                    contentDescription = "Seek forward 10 seconds",
                                    tint = colors.primaryText,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            SonaraIconButton(
                                onClick = { buttonSkip(forward = true) },
                                contentDescription = "Next Track",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.SkipForward,
                                    contentDescription = "Next Track",
                                    tint = colors.primaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    } else {
                        // Standard Wide Landscape: 7-Button Single Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SonaraIconButton(
                                onClick = onToggleShuffle,
                                contentDescription = "Toggle Shuffle",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Shuffle,
                                    contentDescription = "Toggle Shuffle",
                                    tint = shuffleTint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            SonaraIconButton(
                                onClick = { buttonSkip(forward = false) },
                                contentDescription = "Previous Track",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.SkipBack,
                                    contentDescription = "Previous Track",
                                    tint = colors.primaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            SonaraIconButton(
                                onClick = onSeekBackward10,
                                contentDescription = "Seek backward 10 seconds",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay10,
                                    contentDescription = "Seek backward 10 seconds",
                                    tint = colors.primaryText,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .shadow(
                                        elevation = 12.dp,
                                        shape = CircleShape,
                                        spotColor = colors.accent.copy(alpha = 0.45f),
                                        ambientColor = colors.accent.copy(alpha = 0.25f)
                                    )
                                    .clip(CircleShape)
                                    .background(colors.accent)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            if (isPlaying) onPause() else onPlay()
                                        }
                                    )
                                    .semantics {
                                        contentDescription = if (isPlaying) "Pause" else "Play"
                                        role = Role.Button
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (playerState.isBuffering) {
                                    SonaraLoadingIndicator(size = 26.dp, color = colors.onAccent)
                                } else {
                                    PlayPauseMorph(
                                        isPlaying = isPlaying,
                                        size = 26.dp,
                                        color = colors.onAccent
                                    )
                                }
                            }

                            SonaraIconButton(
                                onClick = onSeekForward10,
                                contentDescription = "Seek forward 10 seconds",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward10,
                                    contentDescription = "Seek forward 10 seconds",
                                    tint = colors.primaryText,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            SonaraIconButton(
                                onClick = { buttonSkip(forward = true) },
                                contentDescription = "Next Track",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.SkipForward,
                                    contentDescription = "Next Track",
                                    tint = colors.primaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            SonaraIconButton(
                                onClick = onToggleRepeat,
                                contentDescription = "Toggle Repeat",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = 38.dp
                            ) {
                                Icon(
                                    imageVector = repeatIcon,
                                    contentDescription = "Toggle Repeat",
                                    tint = repeatTint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 3. Smooth Volume Control Row
                    ExpandedVolumeControl(
                        volume = playerState.volume,
                        isMuted = playerState.isMuted,
                        onVolumeChange = onVolumeChange,
                        onToggleMute = onToggleMute,
                        isDark = isDark,
                        isVideo = isVideo
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // 4. Compact Audio Output Routing Row
                    ExpandedAudioOutputRow(
                        state = audioOutputState,
                        onClick = onOpenAudioOutputSelector
                    )
                }
            }
        } else {
            Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .offset(y = if (isVideo) 0.dp else (-14).dp)
                .padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (isVideo) {
                // ── 1. DEDICATED VIDEO VIEWING REGION ──
                // Black background, preserving source video aspect ratio (letterbox / pillarbox),
                // sized responsively within available bounds without covering metadata or playback controls.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(regionHeight)
                        .background(Color.Black, shape = RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    mediaContent?.invoke(
                        Modifier.size(width = fittedWidth, height = fittedHeight)
                    )
                }
            } else {
                // ── 1. ARTWORK & SWIPE ZONE CONTAINER ──
                // Sized to fillMaxWidth() with height matching the artwork plus comfortable vertical padding.
                // Catches horizontal swipe gestures starting both INSIDE and OUTSIDE the artwork,
                // while leaving the progress rail, transport controls, and volume slider completely untouched.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(metrics.artworkSize + 16.dp)
                        .pointerInput(reduceMotion, metrics.artworkSize) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startX = down.position.x
                            val containerWidthPx = size.width.toFloat()

                            // Cooperate with the OS Back gesture: never begin a skip inside the reserved
                            // system-gesture edge bands (widened intentional corridor everywhere else).
                            if (startX < leftExclusionPx || startX > containerWidthPx - rightExclusionPx) {
                                return@awaitEachGesture
                            }

                            // Take over instantly from any in-flight settle (cancel/replace, never queue).
                            finalizeInFlight()
                            velocityTracker.resetTracking()
                            velocityTracker.addPosition(down.uptimeMillis, down.position)

                            var totalAbsX = 0f
                            var totalAbsY = 0f
                            var directionResolved = false

                            val dragCompleted = drag(down.id) { change ->
                                val dx = change.positionChange().x
                                val dy = change.positionChange().y
                                totalAbsX += kotlin.math.abs(dx)
                                totalAbsY += kotlin.math.abs(dy)

                                // Let a clearly-vertical gesture through (pull-to-dismiss / scroll)
                                // until a horizontal direction has locked in.
                                if (!directionResolved && totalAbsY > totalAbsX * 1.5f && totalAbsX < deadzonePx * 3f) {
                                    return@drag
                                }

                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)

                                val projected = drag.value + dx
                                if (!directionResolved && kotlin.math.abs(projected) >= deadzonePx) {
                                    directionResolved = true
                                }
                                if (directionResolved) {
                                    // Reveal the correct neighbour BENEATH the anchor as soon as the
                                    // direction is known. Left → next, right → previous (unless the
                                    // 3000ms rule makes "previous" a restart, which has no neighbour).
                                    val desiredUnder = when {
                                        projected < 0f -> latestPeekNext()?.toTransitionSnapshot(isVideo = isVideo)
                                        projected > 0f &&
                                            latestPlayerState.currentPositionMs <= FA_PREVIOUS_RESTART_THRESHOLD_MS ->
                                            latestPeekPrevious()?.toTransitionSnapshot(isVideo = isVideo)
                                        else -> null
                                    }
                                    if (desiredUnder?.trackId != underSnapshot?.trackId) {
                                        underSnapshot = desiredUnder
                                    }
                                }

                                // Gesture progress IS the timeline — snap the anchor to the finger.
                                scope.launch {
                                    drag.snapTo((drag.value + dx).coerceIn(-spanPx, spanPx))
                                }
                            }

                            if (!dragCompleted) {
                                settleCancel()
                            } else {
                                val velocityX = velocityTracker.calculateVelocity().x
                                when (
                                    FallAwayRiseUp.decideCommit(
                                        offsetX = drag.value,
                                        velocityX = velocityX,
                                        distanceThresholdPx = commitDistancePx,
                                        velocityThresholdPx = velocityThresholdPx
                                    )
                                ) {
                                    SkipIntent.NEXT -> commitSkip(forward = true, releaseVelocityX = velocityX)
                                    SkipIntent.PREVIOUS -> commitSkip(forward = false, releaseVelocityX = velocityX)
                                    SkipIntent.CANCEL -> settleCancel()
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                // UNDER layer — incoming song B, physically beneath A. Rises up + fades in as A falls.
                val under = underSnapshot
                if (under != null) {
                    ArtworkCard(
                        snapshot = under,
                        isPlaying = isPlaying,
                        isDark = isDark,
                        breatheGlow = breatheGlow,
                        artworkSize = metrics.artworkSize,
                        modifier = Modifier.graphicsLayer {
                            val p = FallAwayRiseUp.progressForOffset(drag.value, spanPx)
                            val l = FallAwayRiseUp.layers(drag.value, p, maxFallPx, maxRisePx, maxEntryXPx, reduceMotion)
                            translationX = l.underTranslationX
                            translationY = l.underTranslationY
                            alpha = l.underAlpha
                        }
                    )
                }
                // TOP layer — resting/outgoing song A, the primary anchor. Follows the finger + falls away.
                ArtworkCard(
                    snapshot = topSnapshot,
                    isPlaying = isPlaying,
                    isDark = isDark,
                    breatheGlow = breatheGlow,
                    artworkSize = metrics.artworkSize,
                    modifier = Modifier
                        .graphicsLayer {
                            val p = FallAwayRiseUp.progressForOffset(drag.value, spanPx)
                            val l = FallAwayRiseUp.layers(drag.value, p, maxFallPx, maxRisePx, maxEntryXPx, reduceMotion)
                            translationX = l.topTranslationX
                            translationY = l.topTranslationY
                            alpha = l.topAlpha * swapAlpha.value
                        }
                        .semantics {
                            customActions = listOf(
                                CustomAccessibilityAction("Next track") {
                                    buttonSkip(forward = true)
                                    true
                                },
                                CustomAccessibilityAction("Previous track") {
                                    buttonSkip(forward = false)
                                    true
                                }
                            )
                        }
                )
            }
        }

        Spacer(modifier = Modifier.height(metrics.artworkToMetaGap))

            // ── 2. METADATA & QUICK ACTIONS ROW (Song name & Artist name increased by 1 notch) ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = if (isVideo) Alignment.Top else Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    // Title/artist travel coherently with their OWN artwork identity — the incoming
                    // metadata belongs to B, the outgoing to A (never A-artwork + B-title). Vertical
                    // travel only (a scaled echo of the fall/rise); no horizontal finger-follow, so the
                    // text never slides sideways under the quick-action buttons.
                    val under = underSnapshot
                    if (under != null) {
                        TrackMetadata(
                            snapshot = under,
                            modifier = Modifier.graphicsLayer {
                                val p = FallAwayRiseUp.progressForOffset(drag.value, spanPx)
                                val l = FallAwayRiseUp.layers(drag.value, p, maxFallPx, maxRisePx, maxEntryXPx, reduceMotion)
                                translationY = l.underTranslationY * FA_METADATA_TRAVEL_FRACTION
                                alpha = l.underAlpha
                            },
                            isVideo = isVideo
                        )
                    }
                    TrackMetadata(
                        snapshot = topSnapshot,
                        modifier = Modifier.graphicsLayer {
                            val p = FallAwayRiseUp.progressForOffset(drag.value, spanPx)
                            val l = FallAwayRiseUp.layers(drag.value, p, maxFallPx, maxRisePx, maxEntryXPx, reduceMotion)
                            translationY = l.topTranslationY * FA_METADATA_TRAVEL_FRACTION
                            alpha = l.topAlpha * swapAlpha.value
                        },
                        isVideo = isVideo
                    )
                }

                // Quick Action Buttons (Favorite + Add to Playlist)
                Row(
                    modifier = if (isVideo) Modifier.padding(top = 6.dp) else Modifier,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Favorite Heart Button
                    SonaraIconButton(
                        onClick = onToggleFavorite,
                        contentDescription = "Toggle Favorite",
                        variant = SonaraIconButtonVariant.Ghost,
                        size = 40.dp
                    ) {
                        Icon(
                            imageVector = if (playerState.isFavorite) PhosphorIcons.HeartFilled else PhosphorIcons.Heart,
                            contentDescription = "Toggle Favorite",
                            tint = if (playerState.isFavorite) colors.favoriteActive else colors.secondaryText,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Add to Playlist Button
                    SonaraIconButton(
                        onClick = onAddPlaylist,
                        contentDescription = "Add to Playlist",
                        variant = SonaraIconButtonVariant.Ghost,
                        size = 40.dp
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.ListPlus,
                            contentDescription = "Add to Playlist",
                            tint = colors.secondaryText,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Download Button (in Audio mode)
                    if (videoQualityState == null) {
                        SonaraIconButton(
                            onClick = onToggleDownload,
                            contentDescription = if (isDownloaded) stringResource(R.string.action_downloaded) else stringResource(R.string.action_download),
                            variant = SonaraIconButtonVariant.Ghost,
                            size = 40.dp
                        ) {
                            if (isDownloading) {
                                SonaraLoadingIndicator(
                                    size = 20.dp,
                                    color = colors.accent
                                )
                            } else {
                                Icon(
                                    imageVector = if (isDownloaded) PhosphorIcons.CheckCircle else PhosphorIcons.DownloadSimple,
                                    contentDescription = if (isDownloaded) stringResource(R.string.action_downloaded) else stringResource(R.string.action_download),
                                    tint = if (isDownloaded) colors.accent else colors.secondaryText,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // ── VIDEO ACTIONS ROW (Download & Quality side by side) ──
            if (videoQualityState != null) {
                Spacer(modifier = Modifier.height(10.dp))
                VideoActionControlsRow(
                    isDownloaded = isDownloaded,
                    isDownloading = isDownloading,
                    onToggleDownload = onToggleDownload,
                    qualityState = videoQualityState,
                    onOpenQualitySheet = onOpenQualitySheet
                )
            }

            Spacer(modifier = Modifier.height(metrics.metaToProgressGap))

            // ── 3. PLAYBACK PROGRESS RAIL & TIMESTAMPS AT TWO ENDS BELOW RAIL ──
            Column(modifier = Modifier.fillMaxWidth()) {
                ExpandedSegmentedProgressRail(
                    progress = if (playerState.isLive) 1f else playerState.progress,
                    onSeek = if (playerState.isLive) { {} } else onSeek,
                    isDark = isDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                )

                Spacer(modifier = Modifier.height(6.dp))

                // 3. Starting duration (left end) & Ending duration (right end)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (playerState.isPositionAvailable) {
                            formatTime(playerState.currentPositionMs / 1000L)
                        } else {
                            "--:--"
                        },
                        style = typography.playbackTiming.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.secondaryText
                    )
                    if (playerState.isLive) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.accent.copy(alpha = 0.2f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "LIVE",
                                style = typography.playbackTiming.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.accent
                            )
                        }
                    } else if (playerState.isUpcoming) {
                        Text(
                            text = "UPCOMING",
                            style = typography.playbackTiming.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = colors.secondaryText
                        )
                    } else {
                        Text(
                            text = if (playerState.durationMs > 0L) formatTime(playerState.durationMs / 1000L) else "--:--",
                            style = typography.playbackTiming.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = colors.secondaryText
                        )
                    }
                }
            }

            if (!isVideo) {
                Spacer(modifier = Modifier.height(4.dp))
                ExpandedPlaybackQuality(
                    mediaId = playerState.trackId,
                    audioFormat = audioFormat,
                    modifier = Modifier.fillMaxWidth(),
                    isVideo = false,
                    errorMessage = playerState.errorMessage
                )
            }

            Spacer(modifier = Modifier.height(metrics.progressToTransportGap))

            // ── 4. 7-BUTTON TRANSPORT CORE ──
            val inactiveTransportTint = if (isVideo) colors.primaryText.copy(alpha = 0.75f) else colors.secondaryText.copy(alpha = 0.60f)
            val shuffleTint = if (playerState.isShuffled) colors.accent else inactiveTransportTint
            val repeatTint = if (playerState.repeatMode != 0) colors.accent else inactiveTransportTint

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Shuffle Toggle
                SonaraIconButton(
                    onClick = onToggleShuffle,
                    contentDescription = "Toggle Shuffle",
                    variant = SonaraIconButtonVariant.Ghost,
                    size = 40.dp
                ) {
                    Icon(
                        imageVector = PhosphorIcons.Shuffle,
                        contentDescription = "Toggle Shuffle",
                        tint = shuffleTint,
                        modifier = Modifier.size(19.dp)
                    )
                }

                // 2. Previous Track
                SonaraIconButton(
                    onClick = { buttonSkip(forward = false) },
                    contentDescription = "Previous Track",
                    variant = SonaraIconButtonVariant.Ghost,
                    size = 40.dp
                ) {
                    Icon(
                        imageVector = PhosphorIcons.SkipBack,
                        contentDescription = "Previous Track",
                        tint = colors.primaryText,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // 3. Seek Backward 10 Seconds
                SonaraIconButton(
                    onClick = onSeekBackward10,
                    contentDescription = "Seek backward 10 seconds",
                    variant = SonaraIconButtonVariant.Ghost,
                    size = 40.dp
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay10,
                        contentDescription = "Seek backward 10 seconds",
                        tint = colors.primaryText,
                        modifier = Modifier.size(23.dp)
                    )
                }

                // 4. Dominant 60dp Play/Pause Button
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .shadow(
                            elevation = 14.dp,
                            shape = CircleShape,
                            spotColor = colors.accent.copy(alpha = 0.45f),
                            ambientColor = colors.accent.copy(alpha = 0.25f)
                        )
                        .clip(CircleShape)
                        .background(colors.accent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { if (isPlaying) onPause() else onPlay() }
                        )
                        .semantics {
                            contentDescription = if (isPlaying) "Pause" else "Play"
                            role = Role.Button
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (playerState.isBuffering) {
                        SonaraLoadingIndicator(size = 28.dp, color = colors.onAccent)
                    } else {
                        PlayPauseMorph(
                            isPlaying = isPlaying,
                            size      = 28.dp,
                            color     = colors.onAccent
                        )
                    }
                }

                // 5. Seek Forward 10 Seconds
                SonaraIconButton(
                    onClick = onSeekForward10,
                    contentDescription = "Seek forward 10 seconds",
                    variant = SonaraIconButtonVariant.Ghost,
                    size = 40.dp
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forward10,
                        contentDescription = "Seek forward 10 seconds",
                        tint = colors.primaryText,
                        modifier = Modifier.size(23.dp)
                    )
                }

                // 6. Next Track
                SonaraIconButton(
                    onClick = { buttonSkip(forward = true) },
                    contentDescription = "Next Track",
                    variant = SonaraIconButtonVariant.Ghost,
                    size = 40.dp
                ) {
                    Icon(
                        imageVector = PhosphorIcons.SkipForward,
                        contentDescription = "Next Track",
                        tint = colors.primaryText,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // 7. Repeat Mode Toggle
                val repeatIcon = if (playerState.repeatMode == 2) PhosphorIcons.RepeatOnce else PhosphorIcons.Repeat
                SonaraIconButton(
                    onClick = onToggleRepeat,
                    contentDescription = "Toggle Repeat",
                    variant = SonaraIconButtonVariant.Ghost,
                    size = 40.dp
                ) {
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = "Toggle Repeat",
                        tint = repeatTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(metrics.transportToVolumeGap))

            // ── 5. DEDICATED SMOOTH VOLUME CONTROL ROW ──
            ExpandedVolumeControl(
                volume = playerState.volume,
                isMuted = playerState.isMuted,
                onVolumeChange = onVolumeChange,
                onToggleMute = onToggleMute,
                isDark = isDark,
                isVideo = isVideo
            )

            Spacer(modifier = Modifier.height(10.dp))

            // ── 6. COMPACT AUDIO OUTPUT ROUTING ROW ──
            ExpandedAudioOutputRow(
                state = audioOutputState,
                onClick = onOpenAudioOutputSelector
            )
        }
    }
}
}

/**
 * Compact Audio Output device indicator row positioned below volume control.
 */
@Composable
private fun ExpandedAudioOutputRow(
    state: com.example.sonara.domain.model.AudioOutputState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val typography = SonaraTheme.typography
    val colors = SonaraTheme.colors
    val isDark = colors.isDark

    val activeDevice = state.activeDevice
    val deviceName = getLocalizedDeviceName(activeDevice)
    val icon = getDeviceIcon(activeDevice)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 7.dp, horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = deviceName,
            tint = colors.accent,
            modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = deviceName,
            style = typography.artistMetadata.copy(
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium
            ),
            color = if (isDark) colors.primaryText.copy(alpha = 0.92f) else colors.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Dedicated Interactive Volume Control.
 * Speaker Icon (tap to mute) + Smooth Thin Native-Style Slider + Live Percentage.
 */
@Composable
private fun ExpandedVolumeControl(
    volume: Float,
    isMuted: Boolean,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    isDark: Boolean,
    isVideo: Boolean = false,
    modifier: Modifier = Modifier
) {
    val typography = SonaraTheme.typography
    val colors = SonaraTheme.colors

    var liveDragProgress by remember { mutableStateOf<Float?>(null) }

    // In video mode, clear live drag progress once external volume catches up
    LaunchedEffect(volume) {
        if (liveDragProgress != null && abs(volume - (liveDragProgress ?: 0f)) < 0.02f) {
            liveDragProgress = null
        }
    }

    val displayVolume = if (isMuted) {
        0f
    } else {
        if (isVideo) (liveDragProgress ?: volume).coerceIn(0f, 1f) else volume.coerceIn(0f, 1f)
    }
    val percentage = (displayVolume * 100).toInt()

    val speakerIcon = when {
        isMuted || displayVolume == 0f -> PhosphorIcons.SpeakerSlash
        displayVolume < 0.5f -> PhosphorIcons.SpeakerLow
        else -> PhosphorIcons.SpeakerHigh
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isVideo) 4.dp else 10.dp)
    ) {
        // Speaker / Mute Toggle Button
        SonaraIconButton(
            onClick = onToggleMute,
            contentDescription = if (isMuted) "Unmute" else "Mute",
            variant = SonaraIconButtonVariant.Ghost,
            size = if (isVideo) 30.dp else 36.dp
        ) {
            Icon(
                imageVector = speakerIcon,
                contentDescription = if (isMuted) "Unmute" else "Mute",
                tint = if (isMuted) colors.error else colors.secondaryText,
                modifier = Modifier.size(18.dp)
            )
        }

        // Conventional Smooth, Thin Native-Style Slider (continuous track + sleek thumb)
        Box(
            modifier = Modifier
                .weight(1f)
                .height(36.dp),
            contentAlignment = Alignment.Center
        ) {
            SmoothVolumeSlider(
                progress = displayVolume,
                onSeek = onVolumeChange,
                isDark = isDark,
                isVideo = isVideo,
                onDragProgressChange = if (isVideo) { fraction -> liveDragProgress = fraction } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
            )
        }

        // Live Percentage Badge
        Text(
            text = "$percentage%",
            style = typography.playbackTiming.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = colors.secondaryText,
            textAlign = TextAlign.End,
            modifier = Modifier.width(36.dp)
        )
    }
}

/**
 * Smooth, Thin Native-Style Slider for Volume Control.
 * Clean continuous track with active fill, smooth thumb indicator, and responsive drag/seek tracking.
 */
@Composable
private fun SmoothVolumeSlider(
    progress: Float,
    onSeek: (Float) -> Unit,
    isDark: Boolean,
    isVideo: Boolean = false,
    onDragProgressChange: ((Float?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = SonaraTheme.colors
    val activeColor = colors.playbackActive
    val inactiveColor = colors.surfaceVariant

    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnDragProgressChange by rememberUpdatedState(onDragProgressChange)

    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    var lastDispatchTimeMs by remember { mutableStateOf(0L) }

    val effectiveProgress = if (isDragging) dragProgress else progress.coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat()
                    if (width > 0f) {
                        val fraction = (offset.x / width).coerceIn(0f, 1f)
                        dragProgress = fraction
                        currentOnDragProgressChange?.invoke(fraction)
                        currentOnSeek(fraction)
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val width = size.width.toFloat()
                        if (width > 0f) {
                            isDragging = true
                            val fraction = (offset.x / width).coerceIn(0f, 1f)
                            dragProgress = fraction
                            currentOnDragProgressChange?.invoke(fraction)
                            lastDispatchTimeMs = System.currentTimeMillis()
                            currentOnSeek(fraction)
                        }
                    },
                    onDragEnd = {
                        isDragging = false
                        // Always commit final selected volume on drag release
                        currentOnSeek(dragProgress)
                    },
                    onDragCancel = {
                        isDragging = false
                        currentOnDragProgressChange?.invoke(null)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val width = size.width.toFloat()
                        if (width > 0f) {
                            val fraction = (change.position.x / width).coerceIn(0f, 1f)
                            dragProgress = fraction
                            currentOnDragProgressChange?.invoke(fraction)
                            if (isVideo) {
                                // Throttle continuous video IPC volume commands to ~32ms while keeping 120Hz local UI drag
                                val now = System.currentTimeMillis()
                                if (now - lastDispatchTimeMs >= 32L) {
                                    lastDispatchTimeMs = now
                                    currentOnSeek(fraction)
                                }
                            } else {
                                currentOnSeek(fraction)
                            }
                        }
                    }
                )
            }
    ) {
        val trackHeight = 3.5.dp.toPx()
        val thumbRadius = 6.dp.toPx()
        val yCenter = size.height / 2f
        val r = CornerRadius(trackHeight / 2f, trackHeight / 2f)

        val fillFraction = effectiveProgress.coerceIn(0f, 1f)
        val fillWidth = size.width * fillFraction

        // 1. Inactive background continuous rail
        drawRoundRect(
            color = inactiveColor,
            topLeft = Offset(0f, yCenter - trackHeight / 2f),
            size = Size(size.width, trackHeight),
            cornerRadius = r
        )

        // 2. Active fill continuous rail
        if (fillWidth > 0f) {
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(0f, yCenter - trackHeight / 2f),
                size = Size(fillWidth, trackHeight),
                cornerRadius = r
            )
        }

        // 3. Sleek subtle thumb indicator
        val thumbX = fillWidth.coerceIn(thumbRadius, size.width - thumbRadius)
        val thumbColor = if (colors.isDark) colors.primaryText else colors.accent
        drawCircle(
            color = thumbColor,
            radius = thumbRadius,
            center = Offset(thumbX, yCenter)
        )
    }
}

/**
 * Progress Rail -- Segmented continuous liquid fill across tick marks (Sonara signature identity).
 * Supports both instant tap and smooth continuous scrubbing gestures.
 */
@Composable
private fun ExpandedSegmentedProgressRail(
    progress: Float,
    onSeek: (Float) -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = SonaraTheme.colors
    val activeColor = colors.playbackActive
    val inactiveColor = colors.surfaceVariant

    val currentOnSeek by rememberUpdatedState(onSeek)
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val effectiveProgress = if (isDragging) dragProgress else progress.coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat()
                    if (width > 0f) {
                        val fraction = (down.position.x / width).coerceIn(0f, 1f)
                        isDragging = true
                        dragProgress = fraction
                        currentOnSeek(fraction)
                        down.consume()
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            isDragging = false
                            break
                        }

                        val width = size.width.toFloat()
                        if (width > 0f) {
                            val fraction = (change.position.x / width).coerceIn(0f, 1f)
                            dragProgress = fraction
                            currentOnSeek(fraction)
                            change.consume()
                        }
                    }
                }
            }
    ) {
        val segmentWidth = 3.5.dp.toPx()
        val segmentGap   = 3.5.dp.toPx()
        val segmentHeight = 14.dp.toPx()
        val step = segmentWidth + segmentGap

        val totalSegments = ((size.width + segmentGap) / step).toInt().coerceAtLeast(1)
        val yTop = (size.height - segmentHeight) / 2f
        val cornerRadius = CornerRadius(segmentWidth / 2f, segmentWidth / 2f)

        val fillX = (size.width * effectiveProgress.coerceIn(0f, 1f))

        // 1. Draw all inactive segments
        for (i in 0 until totalSegments) {
            val xLeft = i * step
            if (xLeft + segmentWidth > size.width) break
            drawRoundRect(
                color        = inactiveColor,
                topLeft      = Offset(xLeft, yTop),
                size         = Size(segmentWidth, segmentHeight),
                cornerRadius = cornerRadius
            )
        }

        // 2. Continuous liquid fill clipped to boundary
        if (fillX > 0f) {
            clipRect(left = 0f, top = 0f, right = fillX, bottom = size.height) {
                for (i in 0 until totalSegments) {
                    val xLeft = i * step
                    if (xLeft > fillX) break
                    drawRoundRect(
                        color        = activeColor,
                        topLeft      = Offset(xLeft, yTop),
                        size         = Size(segmentWidth, segmentHeight),
                        cornerRadius = cornerRadius
                    )
                }
            }
        }
    }
}

/**
 * Lyrics View: Full Synchronized Karaoke Scrolling Lyrics.
 * Features Container-Scroll depth, click-to-seek, and localized word-by-word active tracking.
 */
@Composable
private fun LyricsViewContent(
    state: LyricsUiState,
    playerState: PlayerUiState,
    onSeek: (Float) -> Unit
) {
    val colors = SonaraTheme.colors

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 4.dp)
    ) {
        val isLandscape = maxWidth > maxHeight
        val (syncedTopPadding, syncedBottomPadding) = calculateSyncedLyricsPaddings(isLandscape, maxHeight)
        val (plainTopPadding, plainBottomPadding) = calculatePlainLyricsPaddings(isLandscape)

        when (state) {
            is LyricsUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    SonaraLoadingIndicator(size = 48.dp)
                }
            }

            is LyricsUiState.Synced -> {
                val listState = rememberLazyListState()

                // Auto-scroll each active line to vertical optical center
                LaunchedEffect(state.activeLineIndex) {
                    if (state.activeLineIndex >= 0 && state.activeLineIndex < state.lines.size) {
                        listState.animateScrollToItem(
                            index = state.activeLineIndex,
                            scrollOffset = 0
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(if (isLandscape) 12.dp else 16.dp),
                        contentPadding = PaddingValues(top = syncedTopPadding, bottom = syncedBottomPadding)
                    ) {
                        itemsIndexed(
                            items = state.lines,
                            key = { index, line -> "${line.timestampMs}_$index" }
                        ) { index, line ->
                            val isActive = index == state.activeLineIndex
                            val dist = if (state.activeLineIndex >= 0) kotlin.math.abs(index - state.activeLineIndex) else index
                            val lineAlpha = when (dist) {
                                0 -> 1.0f
                                1 -> 0.65f
                                2 -> 0.42f
                                3 -> 0.22f
                                else -> 0.12f
                            }

                            val displayText = if (state.isRomanized && line.romanizedText != null) {
                                line.romanizedText
                            } else {
                                line.text
                            }

                            val wordsToRender = if (state.isRomanized && line.romanizedWords.isNotEmpty()) {
                                line.romanizedWords
                            } else {
                                line.words
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isActive) colors.surfaceVariant.copy(alpha = 0.75f) else Color.Transparent
                                    )
                                    .clickable {
                                        if (playerState.durationMs > 0) {
                                            val fraction = (line.timestampMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
                                            onSeek(fraction)
                                        }
                                    }
                                    .padding(vertical = 12.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (isActive && wordsToRender.isNotEmpty()) {
                                    // Localized Word-by-Word highlighting for active line
                                    ActiveLyricLineWords(
                                        words = wordsToRender,
                                        currentPositionMs = playerState.currentPositionMs
                                    )
                                } else {
                                    Text(
                                        text = displayText,
                                        fontSize = 23.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isActive) colors.playbackActive else colors.primaryText.copy(alpha = lineAlpha),
                                        lineHeight = 31.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (state.isRomanized && line.romanizedText != null && line.text != line.romanizedText) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = line.text,
                                        fontSize = 14.sp,
                                        color = if (isActive) colors.primaryText.copy(alpha = 0.60f) else colors.secondaryText.copy(alpha = (lineAlpha * 0.6f).coerceAtLeast(0.1f)),
                                        lineHeight = 20.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            is LyricsUiState.Plain -> {
                val lines = state.text.split("\n")
                val romanizedLines = state.romanizedText?.split("\n")

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(if (isLandscape) 12.dp else 16.dp),
                    contentPadding = PaddingValues(top = plainTopPadding, bottom = plainBottomPadding),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    itemsIndexed(lines) { index, lineText ->
                        val trimmedLine = lineText.trim()
                        if (trimmedLine.isNotBlank()) {
                            val romanizedLine = romanizedLines?.getOrNull(index)?.trim()
                            val displayText = if (state.isRomanized && !romanizedLine.isNullOrBlank()) {
                                romanizedLine
                            } else {
                                trimmedLine
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = displayText,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.primaryText,
                                    lineHeight = 28.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (state.isRomanized && !romanizedLine.isNullOrBlank() && romanizedLine != trimmedLine) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = trimmedLine,
                                        fontSize = 14.sp,
                                        color = colors.secondaryText.copy(alpha = 0.60f),
                                        lineHeight = 20.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }

            is LyricsUiState.Unavailable -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    SonaraCard {
                        SonaraEmptyState(
                            title = "No Lyrics Available",
                            message = state.reason
                        )
                    }
                }
            }

            LyricsUiState.Hidden -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Lyrics not loaded",
                        color = colors.secondaryText
                    )
                }
            }
        }
    }
}

/**
 * Localized Word-by-Word highlighting composable.
 * Features continuous forward pointer tracking (no gap dropouts), invariant layout geometry,
 * and smooth animated GPU scale and color crossfades.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveLyricLineWords(
    words: List<LyricWord>,
    currentPositionMs: Long,
    modifier: Modifier = Modifier
) {
    val colors = SonaraTheme.colors

    // Continuous word index pointer: prevents highlight dropouts during breath gaps
    val activeWordIndex = remember(words, currentPositionMs) {
        when {
            words.isEmpty() -> -1
            currentPositionMs < words.first().startMs - 50L -> -1
            currentPositionMs >= words.last().endMs -> words.size
            else -> {
                val idx = words.indexOfLast { currentPositionMs >= it.startMs - 50L }
                if (idx != -1) idx else 0
            }
        }
    }

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        words.forEachIndexed { idx, word ->
            val isWordActive = idx == activeWordIndex
            val isWordPast = idx < activeWordIndex

            // Progressive karaoke fill: active and sung words remain lit in OxideAccent, future words are dimmed
            val targetColor = when {
                isWordActive || isWordPast -> colors.playbackActive
                else -> colors.primaryText.copy(alpha = 0.40f)
            }
            val wordColor by animateColorAsState(
                targetValue = targetColor,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "WordColor_$idx"
            )

            // Smooth hardware-accelerated micro-scale (1.08x) for active singing word
            val targetScale = if (isWordActive) 1.08f else 1.0f
            val wordScale by animateFloatAsState(
                targetValue = targetScale,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "WordScale_$idx"
            )

            Text(
                text = word.text,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold, // Invariant weight prevents text reflow jitter
                color = wordColor,
                lineHeight = 31.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    scaleX = wordScale
                    scaleY = wordScale
                }
            )
        }
    }
}

private fun formatTime(totalSeconds: Long): String {
    if (totalSeconds < 0L) return "0:00"
    val hours = totalSeconds / 3600L
    val remainderSeconds = totalSeconds % 3600L
    val minutes = remainderSeconds / 60L
    val seconds = remainderSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
