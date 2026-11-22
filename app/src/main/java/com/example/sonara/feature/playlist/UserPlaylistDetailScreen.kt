package com.example.sonara.feature.playlist

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.sonara.core.ui.components.PhosphorIcons
import com.example.sonara.core.ui.components.SonaraButton
import com.example.sonara.core.ui.components.SonaraButtonVariant
import com.example.sonara.core.ui.components.SonaraIconButton
import com.example.sonara.core.ui.components.SonaraIconButtonVariant
import com.example.sonara.core.ui.components.TrackRow
import com.example.sonara.core.ui.haptics.LocalSonaraHaptics
import com.example.sonara.core.ui.motion.LocalReduceMotion
import com.example.sonara.core.ui.theme.SonaraTheme
import com.example.sonara.core.util.MediaTitleFormatter
import com.example.sonara.domain.model.PlaylistDetail
import com.example.sonara.domain.model.PlaylistSummary
import com.example.sonara.domain.model.Track

@Composable
fun UserPlaylistDetailScreen(
    playlist: PlaylistDetail,
    isReorderMode: Boolean,
    reorderedTracks: List<Track>,
    onBack: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayTrackWithContext: (Track, List<Track>) -> Unit = { track, _ -> onPlayTrack(track) },
    onToggleLike: (Track, Boolean) -> Unit,
    isLiked: (String) -> Boolean,
    onStartReorder: () -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onCommitReorder: () -> Unit,
    onCancelReorder: () -> Unit,
    onRename: (PlaylistSummary) -> Unit,
    onDelete: (PlaylistSummary) -> Unit,
    onRequestRemoveTrack: (Track) -> Unit,
    onChangeCover: (String, String) -> Unit = { _, _ -> },
    onRemoveCover: (String) -> Unit = {},
    isCoverUpdating: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier,
    onTrackLongClick: (Track, List<Track>) -> Unit = { _, _ -> }
) {
    BackHandler(onBack = {
        if (isReorderMode) onCancelReorder() else onBack()
    })

    val colors = SonaraTheme.colors
    val typography = SonaraTheme.typography
    val dimensions = SonaraTheme.dimensions

    var pendingCoverUri by rememberSaveable { mutableStateOf<String?>(null) }
    var showPreviewDialog by rememberSaveable { mutableStateOf(false) }
    var showOptionsDialog by rememberSaveable { mutableStateOf(false) }
    var showRemoveConfirmDialog by rememberSaveable { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingCoverUri = uri.toString()
            showPreviewDialog = true
        }
    }

    val tracksToDisplay = if (isReorderMode) reorderedTracks else playlist.tracks
    val summary = PlaylistSummary(
        id = playlist.id,
        name = playlist.name,
        size = playlist.tracks.size,
        coverImage = playlist.coverImage,
        hasCustomCover = playlist.hasCustomCover
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding() + dimensions.spaceLg
            ),
            verticalArrangement = Arrangement.spacedBy(dimensions.spaceMd)
        ) {
        // Top Navigation Bar
        item(key = "user-playlist-header-nav") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = dimensions.spaceLg,
                        end = dimensions.spaceLg,
                        top = dimensions.spaceSm
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SonaraIconButton(
                        onClick = { if (isReorderMode) onCancelReorder() else onBack() },
                        contentDescription = "Back",
                        variant = SonaraIconButtonVariant.Ghost,
                        size = dimensions.minTouchTarget
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.ArrowLeft,
                            contentDescription = null,
                            tint = colors.primaryText,
                            modifier = Modifier.size(dimensions.iconMedium)
                        )
                    }
                    Text(
                        text = if (isReorderMode) "Reorder Songs" else "Playlist",
                        style = typography.sectionTitle,
                        color = colors.primaryText,
                        modifier = Modifier.padding(start = dimensions.spaceSm)
                    )
                }

                if (isReorderMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(dimensions.spaceSm)) {
                        SonaraButton(
                            text = "Done",
                            onClick = onCommitReorder,
                            variant = SonaraButtonVariant.Primary
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(dimensions.spaceXs)) {
                        if (playlist.tracks.size > 1) {
                            SonaraIconButton(
                                onClick = onStartReorder,
                                contentDescription = "Reorder tracks",
                                variant = SonaraIconButtonVariant.Ghost,
                                size = dimensions.minTouchTarget
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.DotsSixVertical,
                                    contentDescription = null,
                                    tint = colors.secondaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        SonaraIconButton(
                            onClick = {
                                if (!isCoverUpdating) {
                                    if (playlist.hasCustomCover) {
                                        showOptionsDialog = true
                                    } else {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                }
                            },
                            contentDescription = "Change cover",
                            variant = SonaraIconButtonVariant.Ghost,
                            enabled = !isCoverUpdating,
                            size = dimensions.minTouchTarget
                        ) {
                            if (isCoverUpdating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.secondaryText
                                )
                            } else {
                                Icon(
                                    imageVector = PhosphorIcons.Image,
                                    contentDescription = null,
                                    tint = colors.secondaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        SonaraIconButton(
                            onClick = { onRename(summary) },
                            contentDescription = "Rename playlist",
                            variant = SonaraIconButtonVariant.Ghost,
                            size = dimensions.minTouchTarget
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.PencilSimple,
                                contentDescription = null,
                                tint = colors.secondaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        SonaraIconButton(
                            onClick = { onDelete(summary) },
                            contentDescription = "Delete playlist",
                            variant = SonaraIconButtonVariant.Ghost,
                            size = dimensions.minTouchTarget
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Trash,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        if (isLandscape) {
            // ── Landscape Compact User Playlist Hero Row ────────────────────────────────────
            item(key = "user-playlist-landscape-hero") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dimensions.spaceLg, vertical = dimensions.spaceSm),
                    horizontalArrangement = Arrangement.spacedBy(dimensions.spaceLg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Compact Artwork Card (130dp square) with change cover overlay
                    Box(
                        modifier = Modifier
                            .size(130.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!playlist.coverImage.isNullOrBlank()) {
                            AsyncImage(
                                model = playlist.coverImage,
                                contentDescription = "${playlist.name} artwork",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = PhosphorIcons.Playlist,
                                contentDescription = null,
                                tint = colors.secondaryText,
                                modifier = Modifier.size(40.dp)
                            )
                        }

                        if (!isReorderMode) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .clickable(enabled = !isCoverUpdating) {
                                        if (playlist.hasCustomCover) {
                                            showOptionsDialog = true
                                        } else {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            ) {
                                if (isCoverUpdating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(12.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                } else {
                                    Icon(
                                        imageVector = PhosphorIcons.Image,
                                        contentDescription = "Change cover",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Right: Title, Track count, and Play All action
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(dimensions.spaceSm)
                    ) {
                        Text(
                            text = playlist.name,
                            style = typography.display.copy(fontSize = 28.sp),
                            color = colors.primaryText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = "${playlist.tracks.size} tracks",
                            style = typography.caption,
                            color = colors.secondaryText
                        )

                        if (playlist.tracks.isNotEmpty() && !isReorderMode) {
                            Spacer(modifier = Modifier.height(dimensions.spaceXs))
                            SonaraButton(
                                text = "Play All",
                                onClick = { onPlayTrackWithContext(tracksToDisplay.first(), tracksToDisplay) },
                                variant = SonaraButtonVariant.Primary,
                                leadingIcon = {
                                    Icon(
                                        imageVector = PhosphorIcons.Play,
                                        contentDescription = null,
                                        tint = colors.onAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        } else {
            // Header Banner Artwork (Portrait)
            item(key = "user-playlist-banner") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
                        .background(colors.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (!playlist.coverImage.isNullOrBlank()) {
                        AsyncImage(
                            model = playlist.coverImage,
                            contentDescription = "${playlist.name} banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = PhosphorIcons.Playlist,
                            contentDescription = null,
                            tint = colors.secondaryText,
                            modifier = Modifier.size(48.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Transparent,
                                        0.35f to Color.Transparent,
                                        0.75f to colors.background.copy(alpha = 0.65f),
                                        1.0f to colors.background
                                    )
                                )
                            )
                    )

                    if (!isReorderMode) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(dimensions.spaceMd)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .clickable(enabled = !isCoverUpdating) {
                                    if (playlist.hasCustomCover) {
                                        showOptionsDialog = true
                                    } else {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isCoverUpdating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Updating...",
                                        style = typography.caption,
                                        color = Color.White
                                    )
                                } else {
                                    Icon(
                                        imageVector = PhosphorIcons.Image,
                                        contentDescription = "Change cover",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (playlist.hasCustomCover) "Edit Cover" else "Add Cover",
                                        style = typography.caption,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Metadata & Actions (Portrait)
            item(key = "user-playlist-metadata") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dimensions.spaceLg),
                    verticalArrangement = Arrangement.spacedBy(dimensions.spaceSm)
                ) {
                    Text(
                        text = playlist.name,
                        style = typography.display,
                        color = colors.primaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = "${playlist.tracks.size} tracks",
                        style = typography.caption,
                        color = colors.secondaryText
                    )

                    if (playlist.tracks.isNotEmpty() && !isReorderMode) {
                        Spacer(modifier = Modifier.height(dimensions.spaceXs))
                        SonaraButton(
                            text = "Play All",
                            onClick = { onPlayTrackWithContext(tracksToDisplay.first(), tracksToDisplay) },
                            variant = SonaraButtonVariant.Primary,
                            leadingIcon = {
                                Icon(
                                    imageVector = PhosphorIcons.Play,
                                    contentDescription = null,
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }
        }

        // Tracks section
        if (tracksToDisplay.isEmpty()) {
            item(key = "user-playlist-empty") {
                Text(
                    text = "No songs in this playlist yet. Add songs using the playlist button in the player or search results.",
                    style = typography.secondaryBody,
                    color = colors.secondaryText,
                    modifier = Modifier.padding(horizontal = dimensions.spaceLg, vertical = dimensions.spaceMd)
                )
            }
        } else {
            itemsIndexed(tracksToDisplay, key = { _, track -> track.id }) { index, track ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = dimensions.spaceLg)
                        .animateItem()
                ) {
                    if (isReorderMode) {
                        ReorderTrackRow(
                            track = track,
                            index = index,
                            totalCount = tracksToDisplay.size,
                            onMoveUp = { onMoveTrack(index, index - 1) },
                            onMoveDown = { onMoveTrack(index, index + 1) }
                        )
                    } else {
                        TrackRow(
                            track = track,
                            isLiked = isLiked(track.id),
                             onPlay = { onPlayTrackWithContext(track, tracksToDisplay) },
                            onLongClick = { onTrackLongClick(track, tracksToDisplay) },
                            onToggleLike = { liked -> onToggleLike(track, liked) },
                            trailingContent = {
                                SonaraIconButton(
                                    onClick = { onRequestRemoveTrack(track) },
                                    contentDescription = "Remove from playlist",
                                    variant = SonaraIconButtonVariant.Ghost,
                                    size = dimensions.minTouchTarget
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.MinusCircle,
                                        contentDescription = null,
                                        tint = colors.secondaryText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showOptionsDialog) {
        AlertDialog(
            onDismissRequest = { showOptionsDialog = false },
            modifier = Modifier.widthIn(max = 480.dp),
            containerColor = colors.surface,
            title = { Text("Playlist Cover") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Choose a new cover image from your device gallery, or remove the custom cover to restore track artwork.",
                        style = typography.secondaryBody,
                        color = colors.secondaryText
                    )
                    TextButton(
                        onClick = {
                            showOptionsDialog = false
                            showRemoveConfirmDialog = true
                        },
                        enabled = !isCoverUpdating
                    ) {
                        Text(
                            text = "Remove Custom Cover",
                            color = if (isCoverUpdating) colors.secondaryText else colors.error,
                            style = typography.buttonLabel
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOptionsDialog = false
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isCoverUpdating
                ) {
                    Text("Choose New Image")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOptionsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPreviewDialog && pendingCoverUri != null) {
        AlertDialog(
            onDismissRequest = {
                showPreviewDialog = false
                pendingCoverUri = null
            },
            modifier = Modifier.widthIn(max = 480.dp),
            containerColor = colors.surface,
            title = { Text("Preview Cover Image") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 140.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = pendingCoverUri,
                            contentDescription = "Selected cover preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Text(
                        text = "Set this image as the custom cover for \"${playlist.name}\"?",
                        style = typography.secondaryBody,
                        color = colors.secondaryText
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val uri = pendingCoverUri
                        showPreviewDialog = false
                        pendingCoverUri = null
                        if (uri != null && !isCoverUpdating) {
                            onChangeCover(playlist.id, uri)
                        }
                    },
                    enabled = !isCoverUpdating
                ) {
                    Text("Set as Cover")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPreviewDialog = false
                        pendingCoverUri = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showRemoveConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirmDialog = false },
            modifier = Modifier.widthIn(max = 480.dp),
            containerColor = colors.surface,
            title = { Text("Remove Custom Cover") },
            text = {
                Text(
                    text = "Remove custom cover and restore dynamic track artwork?",
                    style = typography.secondaryBody,
                    color = colors.secondaryText
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRemoveConfirmDialog = false
                        if (!isCoverUpdating) {
                            onRemoveCover(playlist.id)
                        }
                    },
                    enabled = !isCoverUpdating
                ) {
                    Text("Remove", color = if (isCoverUpdating) colors.secondaryText else colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    }
}

@Composable
private fun ReorderTrackRow(
    track: Track,
    index: Int,
    totalCount: Int,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val colors = SonaraTheme.colors
    val typography = SonaraTheme.typography
    val dimensions = SonaraTheme.dimensions
    val haptics = LocalSonaraHaptics.current
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current

    var isDragging by remember { mutableStateOf(false) }
    var dragAccumulator by remember { mutableFloatStateOf(0f) }
    val rowStepPx = with(density) { 56.dp.toPx() }

    val currentOnMoveUp by rememberUpdatedState(onMoveUp)
    val currentOnMoveDown by rememberUpdatedState(onMoveDown)
    val currentIndex by rememberUpdatedState(index)
    val currentTotalCount by rememberUpdatedState(totalCount)

    val elevation by animateDpAsState(
        targetValue = if (isDragging && !reduceMotion) 8.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "reorder_elevation"
    )
    val scale by animateFloatAsState(
        targetValue = if (isDragging && !reduceMotion) 1.02f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "reorder_scale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = elevation.toPx()
                shape = RoundedCornerShape(8.dp)
                clip = false
            }
            .clip(RoundedCornerShape(8.dp))
            .background(if (isDragging) colors.surfaceVariant.copy(alpha = 0.95f) else colors.surfaceVariant)
            .padding(horizontal = dimensions.spaceMd, vertical = dimensions.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensions.spaceMd)
    ) {
        Box(
            modifier = Modifier
                .size(dimensions.minTouchTarget)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            isDragging = true
                            dragAccumulator = 0f
                            haptics.performTick()
                        },
                        onDragEnd = {
                            isDragging = false
                            dragAccumulator = 0f
                        },
                        onDragCancel = {
                            isDragging = false
                            dragAccumulator = 0f
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            dragAccumulator += dragAmount
                            if (dragAccumulator > rowStepPx) {
                                if (currentIndex < currentTotalCount - 1) {
                                    currentOnMoveDown()
                                    haptics.performTick()
                                    dragAccumulator -= rowStepPx
                                } else {
                                    dragAccumulator = rowStepPx
                                }
                            } else if (dragAccumulator < -rowStepPx) {
                                if (currentIndex > 0) {
                                    currentOnMoveUp()
                                    haptics.performTick()
                                    dragAccumulator += rowStepPx
                                } else {
                                    dragAccumulator = -rowStepPx
                                }
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = PhosphorIcons.DotsSixVertical,
                contentDescription = "Drag to reorder",
                tint = if (isDragging) colors.accent else colors.secondaryText,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = MediaTitleFormatter.format(track.title, track.artist),
                style = typography.trackTitle,
                color = colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = typography.caption,
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(dimensions.spaceXs)) {
            SonaraIconButton(
                onClick = onMoveUp,
                enabled = index > 0,
                contentDescription = "Move up",
                variant = SonaraIconButtonVariant.Ghost,
                size = dimensions.minTouchTarget
            ) {
                Text(
                    text = "▲",
                    fontSize = 14.sp,
                    color = if (index > 0) colors.primaryText else colors.disabledText
                )
            }

            SonaraIconButton(
                onClick = onMoveDown,
                enabled = index < totalCount - 1,
                contentDescription = "Move down",
                variant = SonaraIconButtonVariant.Ghost,
                size = dimensions.minTouchTarget
            ) {
                Text(
                    text = "▼",
                    fontSize = 14.sp,
                    color = if (index < totalCount - 1) colors.primaryText else colors.disabledText
                )
            }
        }
    }
}