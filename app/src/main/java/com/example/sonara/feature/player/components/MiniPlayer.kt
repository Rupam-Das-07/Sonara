package com.example.sonara.feature.player.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.graphicsLayer
import com.example.sonara.core.ui.motion.LocalReduceMotion
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.sonara.core.ui.components.AnimatedPlayPauseIcon
import com.example.sonara.core.ui.components.PhosphorIcons
import com.example.sonara.core.ui.components.PlayPauseMorph
import com.example.sonara.core.ui.components.SonaraIconButton
import com.example.sonara.core.ui.components.SonaraIconButtonVariant
import com.example.sonara.core.ui.components.SonaraLoadingIndicator
import com.example.sonara.core.ui.haptics.LocalSonaraHaptics
import com.example.sonara.core.ui.theme.SonaraTheme
import com.example.sonara.feature.player.PlayerUiState

// ── Width Breakpoints ──
private val COMPACT_MAX_DP = 360.dp   // < 360dp -> Compact Phone
private val NORMAL_MAX_DP  = 412.dp   // 360-411dp -> Normal Phone (Primary Target)
private val LARGE_MAX_DP   = 600.dp   // 412-599dp -> Large Phone
// >= 600dp -> Tablet / Expanded

// Entrance animation specs matching Web Desktop (translateY(24px) + scale(0.98) -> natural)
private val EnterEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val EnterSlide  = tween<IntOffset>(durationMillis = 320, easing = EnterEasing)
private val ExitSlide   = tween<IntOffset>(durationMillis = 200, easing = EnterEasing)
private val EnterFade   = tween<Float>(durationMillis = 300, easing = EnterEasing)
private val ExitFade    = tween<Float>(durationMillis = 200, easing = EnterEasing)

/**
 * Sonara Android MiniPlayer -- Final Three Approved Refinements.
 *
 * 1. Stronger Center Transport Grouping:
 *    Shuffle  --[flankSpacing]--  [ Previous -[coreSpacing]- PLAY -[coreSpacing]- Next ]  --[flankSpacing]--  Repeat
 * 2. Optical Artwork + Metadata Alignment:
 *    Start padding 12dp + Arrangement.Center for optical baseline alignment with 46dp artwork.
 * 3. Subtle Artwork Elevation:
 *    Restrained 8dp shadow, 0.75dp border sheen, and crisp separation from capsule surface.
 *
 * Authority: Consumes PlayerUiState only -- zero direct ExoPlayer access.
 */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onClickBody: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    audioOutputState: com.example.sonara.domain.model.AudioOutputState = com.example.sonara.domain.model.AudioOutputState(),
    onOpenAudioOutputSelector: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isVisible = state.isConnected && state.trackTitle != "No Track Selected"

    AnimatedVisibility(
        visible = isVisible,
        enter = slideInVertically(animationSpec = EnterSlide) { it / 2 } +
                fadeIn(animationSpec = EnterFade) +
                scaleIn(initialScale = 0.97f, animationSpec = EnterFade),
        exit  = slideOutVertically(animationSpec = ExitSlide) { it / 3 } +
                fadeOut(animationSpec = ExitFade) +
                scaleOut(targetScale = 0.97f, animationSpec = ExitFade),
        modifier = modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val screenWidth = maxWidth

            // Responsive layout configuration with distinct core vs flank spacing
            val (horizontalMargin, paddingH, artworkSize, coreSpacing, flankSpacing) = when {
                screenWidth < COMPACT_MAX_DP -> Quint(8.dp,  10.dp, 38.dp, 6.dp,  12.dp)
                screenWidth < NORMAL_MAX_DP  -> Quint(10.dp, 14.dp, 42.dp, 8.dp,  18.dp)
                screenWidth < LARGE_MAX_DP   -> Quint(12.dp, 16.dp, 44.dp, 10.dp, 20.dp)
                else                         -> Quint(16.dp, 18.dp, 48.dp, 12.dp, 24.dp)
            }

            MiniPlayerCard(
                state                     = state,
                margin                    = horizontalMargin,
                paddingH                  = paddingH,
                artworkSize               = artworkSize,
                coreSpacing               = coreSpacing,
                flankSpacing              = flankSpacing,
                onPlay                    = onPlay,
                onPause                   = onPause,
                onNext                    = onNext,
                onPrevious                = onPrevious,
                onSeek                    = onSeek,
                onClickBody               = onClickBody,
                onToggleShuffle           = onToggleShuffle,
                onToggleRepeat            = onToggleRepeat,
                audioOutputState          = audioOutputState,
                onOpenAudioOutputSelector = onOpenAudioOutputSelector
            )
        }
    }
}

private data class Quint<A, B, C, D, E>(
    val first: A, val second: B, val third: C, val fourth: D, val fifth: E
)

@Composable
private fun MiniPlayerCard(
    state: PlayerUiState,
    margin: Dp,
    paddingH: Dp,
    artworkSize: Dp,
    coreSpacing: Dp,
    flankSpacing: Dp,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onClickBody: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    audioOutputState: com.example.sonara.domain.model.AudioOutputState = com.example.sonara.domain.model.AudioOutputState(),
    onOpenAudioOutputSelector: () -> Unit = {}
) {
    val colors = SonaraTheme.colors
    val materials = SonaraTheme.materials

    // Smooth liquid progress animation synchronized with actual playback position (FROZEN)
    val liquidProgress by animateFloatAsState(
        targetValue = if (state.isLive && !state.isUpcoming) 1f else state.progress,
        animationSpec = if (state.isPlaying) {
            tween(durationMillis = 500, easing = LinearEasing)
        } else {
            snap()
        },
        label = "LiquidProgressAnimation"
    )

    // 28dp pill capsule shape with tight, tailored vertical bounds
    val capsuleShape = RoundedCornerShape(28.dp)

    val isDark = colors.isDark

    val capsuleBackground = materials.player
    val capsuleBorder = colors.divider
    val shadowSpot = if (isDark) Color.Black.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.16f)
    val shadowAmbient = if (isDark) Color.Black.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.08f)
    val timestampColor = colors.secondaryText
    val titleColor = colors.primaryText
    val subtitleColor = colors.secondaryText
    val transportIconColor = colors.primaryText.copy(alpha = 0.90f)
    val haptics = LocalSonaraHaptics.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = margin, vertical = 2.dp)
            // Voluminous ambient shadow
            .shadow(
                elevation    = 16.dp,
                shape        = capsuleShape,
                clip         = false,
                spotColor    = shadowSpot,
                ambientColor = shadowAmbient
            )
            .clip(capsuleShape)
            // Deep Petrol (Dark) / Elevated Bone (Light) translucent surface
            .background(capsuleBackground)
            // Subtle specular border sheen
            .border(1.dp, capsuleBorder, capsuleShape)
    ) {
        // Ambient radial light wash (top-left subtle illumination)
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            colors.accent.copy(alpha = if (isDark) 0.08f else 0.04f),
                            Color.Transparent
                        ),
                        radius = 650f,
                        center = Offset(80f, 80f)
                    )
                )
        )

        // Main 3-Tier Content Stack with tightened vertical padding & rhythm
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = paddingH, end = paddingH, top = 7.dp, bottom = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // ===============================================================
            // TIER 1 -- Liquid-Fill Segmented Progress Bar (FROZEN)
            // ===============================================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Elapsed timestamp (FROZEN: 13.5sp SemiBold, 36dp width)
                Text(
                    text       = if (state.isPositionAvailable) {
                        formatTime(state.currentPositionMs / 1000L)
                    } else {
                        "--:--"
                    },
                    fontSize   = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color      = timestampColor,
                    textAlign  = TextAlign.End,
                    modifier   = Modifier.width(36.dp)
                )

                // Segmented dash progress rail with continuous liquid fill (FROZEN)
                LiquidSegmentedProgressRail(
                    progress = liquidProgress,
                    onSeek   = onSeek,
                    isDark   = isDark,
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                )

                // Duration timestamp (FROZEN: 13.5sp SemiBold, 36dp width)
                Text(
                    text       = if (state.isLive) "LIVE" else if (state.durationMs > 0L) formatTime(state.durationMs / 1000L) else "--:--",
                    fontSize   = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color      = if (state.isLive) colors.accent else timestampColor,
                    textAlign  = TextAlign.Start,
                    modifier   = Modifier.widthIn(min = 36.dp)
                )
            }

            // ===============================================================
            // TIER 2 -- Artwork + Metadata Row (Optically Aligned & Subtle Elevation)
            // Tapping opens Expanded Player; Audio Output button on right
            // ===============================================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val reduceMotion = LocalReduceMotion.current
                val bodyInteractionSource = remember { MutableInteractionSource() }
                val isBodyPressed by bodyInteractionSource.collectIsPressedAsState()
                val artPressScale by animateFloatAsState(
                    targetValue = if (isBodyPressed && !reduceMotion) 0.94f else 1.0f,
                    animationSpec = spring(
                        stiffness = Spring.StiffnessMediumLow,
                        dampingRatio = Spring.DampingRatioNoBouncy
                    ),
                    label = "MiniPlayerArtPressScale"
                )

                // Clickable artwork + metadata area
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = bodyInteractionSource,
                            indication        = ripple(bounded = true, radius = 260.dp),
                            onClick           = onClickBody
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Square Rounded Artwork Thumbnail with Subtle Elevation
                    Box(
                        modifier = Modifier
                            .size(artworkSize)
                            .graphicsLayer {
                                scaleX = artPressScale
                                scaleY = artPressScale
                            }
                            .shadow(
                                elevation    = 6.dp,
                                shape        = RoundedCornerShape(8.dp),
                                clip         = false,
                                spotColor    = if (isDark) Color.Black.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.20f),
                                ambientColor = if (isDark) Color.Black.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.10f)
                            )
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceVariant)
                            .border(0.75.dp, colors.divider.copy(alpha = if (isDark) 0.6f else 0.4f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!state.artworkUrl.isNullOrBlank()) {
                            AsyncImage(
                                model              = ImageRequest.Builder(LocalContext.current)
                                    .data(state.artworkUrl)
                                    .crossfade(250)
                                    .build(),
                                contentDescription = "${state.effectiveTitle} artwork",
                                contentScale       = ContentScale.Crop,
                                modifier           = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text       = "♪",
                                fontSize   = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color      = colors.accent
                            )
                        }
                    }

                    // Metadata Column: Optically Centered with Artwork with Smooth Crossfade
                    AnimatedContent(
                        targetState = state.effectiveTitle to (state.artistName to state.albumTitle),
                        transitionSpec = {
                            fadeIn(animationSpec = tween(200)) togetherWith fadeOut(animationSpec = tween(150))
                        },
                        label = "MiniPlayerMetadataCrossfade",
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp, end = 4.dp)
                    ) { (title, artistAlbum) ->
                        val (artist, album) = artistAlbum
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // Track Title (15sp Bold, crisp white in Dark, dark in Light)
                            Text(
                                text          = title,
                                fontSize      = 15.sp,
                                fontWeight    = FontWeight.Bold,
                                color         = titleColor,
                                maxLines      = 1,
                                overflow      = TextOverflow.Ellipsis,
                                letterSpacing = (-0.2).sp
                            )

                            // Artist • Album subtitle (12sp, muted bone / dark secondary) or actionable error
                            val hasError = !state.errorMessage.isNullOrBlank()
                            val subtitleText = if (hasError) {
                                state.errorMessage!!
                            } else {
                                buildString {
                                    append(artist)
                                    if (album.isNotBlank()) {
                                        append(" • ")
                                        append(album)
                                    }
                                }
                            }
                            Text(
                                text       = subtitleText,
                                fontSize   = 12.sp,
                                fontWeight = if (hasError) FontWeight.SemiBold else FontWeight.Normal,
                                color      = if (hasError) colors.accent else subtitleColor,
                                maxLines   = 1,
                                overflow   = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Audio Output Route Icon Button (Dedicated, accessible, non-intrusive)
                val activeOutputName = getLocalizedDeviceName(audioOutputState.activeDevice)
                val outputDesc = androidx.compose.ui.res.stringResource(
                    com.example.sonara.R.string.audio_output_current_output,
                    activeOutputName
                )
                SonaraIconButton(
                    onClick = onOpenAudioOutputSelector,
                    contentDescription = outputDesc,
                    variant = SonaraIconButtonVariant.Ghost,
                    size = 32.dp
                ) {
                    val isExternal = audioOutputState.activeDevice.type != com.example.sonara.domain.model.AudioDeviceType.PHONE_SPEAKER
                    androidx.compose.material3.Icon(
                        imageVector = getDeviceIcon(audioOutputState.activeDevice),
                        contentDescription = outputDesc,
                        tint = if (isExternal) colors.accent else transportIconColor.copy(alpha = 0.65f),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // ===============================================================
            // TIER 3 -- Stronger Center Transport Grouping (Exactly Centered)
            // Shuffle  --[flankSpacing]--  [ Previous -[coreSpacing]- PLAY -[coreSpacing]- Next ]  --[flankSpacing]--  Repeat
            // ===============================================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(flankSpacing)
                ) {
                    // Left Secondary Flank: Shuffle Icon
                    SonaraIconButton(
                        onClick            = {
                            haptics.performToggle(!state.isShuffled)
                            onToggleShuffle()
                        },
                        contentDescription = if (state.isShuffled) "Disable shuffle" else "Enable shuffle",
                        variant            = SonaraIconButtonVariant.Ghost,
                        size               = 36.dp
                    ) {
                        Icon(
                            imageVector        = PhosphorIcons.Shuffle,
                            contentDescription = if (state.isShuffled) "Disable shuffle" else "Enable shuffle",
                            tint               = if (state.isShuffled) colors.accent else transportIconColor.copy(alpha = 0.80f),
                            modifier           = Modifier.size(21.dp)
                        )
                    }

                    // ── Central Cohesive Transport Core: Previous + Play/Pause (42dp) + Next ──
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(coreSpacing)
                    ) {
                        // Previous Track Icon
                        SonaraIconButton(
                            onClick            = {
                                haptics.performClick()
                                onPrevious()
                            },
                            contentDescription = "Previous track",
                            variant            = SonaraIconButtonVariant.Ghost,
                            size               = 34.dp
                        ) {
                            Icon(
                                imageVector        = PhosphorIcons.SkipBack,
                                contentDescription = "Previous track",
                                tint               = transportIconColor,
                                modifier           = Modifier.size(20.dp)
                            )
                        }

                        // Play/Pause -- Dominant Circular Oxide Accent Button (42dp) (FROZEN)
                        if (state.isBuffering) {
                            Box(
                                modifier         = Modifier.size(42.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                SonaraLoadingIndicator(size = 26.dp)
                            }
                        } else {
                            SonaraIconButton(
                                onClick            = {
                                    haptics.performConfirm()
                                    if (state.isPlaying) onPause() else onPlay()
                                },
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                variant            = SonaraIconButtonVariant.Accent,
                                size               = 42.dp
                            ) {
                                PlayPauseMorph(
                                    isPlaying = state.isPlaying,
                                    size      = 26.dp,
                                    color     = colors.onAccent
                                )
                            }
                        }

                        // Next Track Icon
                        SonaraIconButton(
                            onClick            = {
                                haptics.performClick()
                                onNext()
                            },
                            contentDescription = "Next track",
                            variant            = SonaraIconButtonVariant.Ghost,
                            size               = 34.dp
                        ) {
                            Icon(
                                imageVector        = PhosphorIcons.SkipForward,
                                contentDescription = "Next track",
                                tint               = transportIconColor,
                                modifier           = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Right Secondary Flank: Repeat Icon
                    val repeatIcon = if (state.repeatMode == 2) PhosphorIcons.RepeatOnce else PhosphorIcons.Repeat
                    SonaraIconButton(
                        onClick = {
                            haptics.performToggle()
                            onToggleRepeat()
                        },
                        contentDescription = when (state.repeatMode) {
                            1 -> "Repeat all"
                            2 -> "Repeat one"
                            else -> "Repeat off"
                        },
                        variant = SonaraIconButtonVariant.Ghost,
                        size    = 36.dp
                    ) {
                        Icon(
                            imageVector        = repeatIcon,
                            contentDescription = when (state.repeatMode) {
                                1 -> "Repeat all"
                                2 -> "Repeat one"
                                else -> "Repeat off"
                            },
                            tint               = if (state.repeatMode > 0) colors.accent else transportIconColor.copy(alpha = 0.80f),
                            modifier           = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Liquid Segmented Progress Rail -- continuous liquid energy fill across
 * prominent segmented tick marks (3.2dp tick width, 13dp tick height). (FROZEN)
 */
@Composable
private fun LiquidSegmentedProgressRail(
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
        val segmentWidth = 3.2.dp.toPx()
        val segmentGap   = 3.2.dp.toPx()
        val segmentHeight = 13.dp.toPx()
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

        // 2. Continuous sub-pixel liquid fill clipped exactly to fill boundary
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

// ── Crisp High-Visibility Custom Vector Icons (FROZEN) ──

@Composable
private fun PauseIcon(modifier: Modifier = Modifier, color: Color = Color.White) {
    Canvas(modifier = modifier) {
        val barWidth = 4.dp.toPx()
        val barHeight = 14.dp.toPx()
        val gap = 4.5.dp.toPx()
        val totalW = barWidth * 2 + gap
        val xStart = (size.width - totalW) / 2f
        val yStart = (size.height - barHeight) / 2f
        val r = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())

        // Left bar
        drawRoundRect(color = color, topLeft = Offset(xStart, yStart), size = Size(barWidth, barHeight), cornerRadius = r)
        // Right bar
        drawRoundRect(color = color, topLeft = Offset(xStart + barWidth + gap, yStart), size = Size(barWidth, barHeight), cornerRadius = r)
    }
}

@Composable
private fun PlayIcon(modifier: Modifier = Modifier, color: Color = Color.White) {
    Canvas(modifier = modifier) {
        val h = 15.dp.toPx()
        val w = 13.dp.toPx()
        val xStart = (size.width - w) / 2f + 1.2.dp.toPx()
        val yStart = (size.height - h) / 2f

        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(xStart, yStart)
            lineTo(xStart + w, yStart + h / 2f)
            lineTo(xStart, yStart + h)
            close()
        }
        drawPath(path = path, color = color)
    }
}

/** Format seconds to mm:ss or hh:mm:ss string, matching Web Desktop PlaybackProgress formatTime() (FROZEN) */
private fun formatTime(totalSeconds: Long): String {
    if (totalSeconds <= 0L) return "0:00"
    val hours = totalSeconds / 3600L
    val remainderSeconds = totalSeconds % 3600L
    val m = remainderSeconds / 60L
    val s = remainderSeconds % 60L
    val sStr = if (s < 10L) "0$s" else "$s"
    return if (hours > 0L) {
        val mStr = if (m < 10L) "0$m" else "$m"
        "$hours:$mStr:$sStr"
    } else {
        "$m:$sStr"
    }
}
