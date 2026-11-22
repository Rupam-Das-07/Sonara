package com.example.sonara.feature.shell

import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.flowWithLifecycle
import com.example.sonara.feature.profile.ProfileScreen
import com.example.sonara.feature.profile.ProfileUiState
import com.example.sonara.feature.profile.ProfileViewModel
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.example.sonara.R
import com.example.sonara.core.ui.components.TrackContextMenuSheet
import com.example.sonara.core.ui.haptics.AndroidSonaraHapticFeedback
import com.example.sonara.core.ui.haptics.LocalSonaraHaptics
import com.example.sonara.core.ui.motion.LocalReduceMotion
import com.example.sonara.core.ui.motion.SonaraMotion
import com.example.sonara.core.ui.theme.SonaraTheme
import com.example.sonara.data.remote.backend.SonaraBackendClient
import com.example.sonara.domain.model.ColorPalette
import com.example.sonara.domain.model.PlaybackOrigin
import com.example.sonara.domain.model.ThemeMode
import com.example.sonara.domain.model.Track
import com.example.sonara.domain.model.soundcloud.SoundcloudSourceIdentity
import com.example.sonara.feature.home.HomeScreen
import com.example.sonara.feature.home.HomeUiState
import com.example.sonara.feature.home.HomeViewModel
import com.example.sonara.feature.home.HomeViewMode
import com.example.sonara.feature.home.resolveHomeViewMode
import com.example.sonara.feature.library.LibraryScreen
import com.example.sonara.feature.library.LibraryViewModel
import com.example.sonara.feature.lyrics.LyricsViewModel
import com.example.sonara.feature.player.components.AudioOutputSelectorDialog
import com.example.sonara.feature.player.components.DownloadProgressDialog
import com.example.sonara.feature.player.components.ExpandedPlayerScreen
import com.example.sonara.feature.player.components.MiniPlayer
import com.example.sonara.feature.player.PlayerUiState
import com.example.sonara.feature.player.PlayerViewModel
import com.example.sonara.feature.import.ImportScreen
import com.example.sonara.feature.import.ImportStep
import com.example.sonara.feature.import.ImportUiState
import com.example.sonara.feature.import.ImportViewModel
import com.example.sonara.feature.playlist.PlaylistUiState
import com.example.sonara.feature.playlist.PlaylistViewModel
import com.example.sonara.feature.playlist.PlaylistsScreen
import com.example.sonara.feature.playlist.UserPlaylistDetailScreen
import com.example.sonara.feature.playlist.components.AddToPlaylistSheet
import com.example.sonara.feature.playlist.components.CreatePlaylistDialog
import com.example.sonara.feature.playlist.components.DeletePlaylistConfirmationDialog
import com.example.sonara.feature.playlist.components.RemoveSongConfirmationDialog
import com.example.sonara.feature.playlist.components.RenamePlaylistDialog
import com.example.sonara.feature.search.SearchScreen
import com.example.sonara.feature.search.SearchViewModel
import com.example.sonara.feature.settings.SettingsScreen
import com.example.sonara.feature.settings.SettingsUiState
import com.example.sonara.feature.settings.SettingsViewModel
import com.example.sonara.feature.video.VideoMediaCard
import com.example.sonara.feature.video.VideoMedia3Surface
import com.example.sonara.feature.video.VideoResolutionSurface
import com.example.sonara.feature.video.YouTubePlayerController
import com.example.sonara.feature.video.YouTubePlayerState
import com.example.sonara.feature.video.VideoPlaybackViewModel
import com.example.sonara.feature.video.shouldRenderMedia3Surface
import com.example.sonara.feature.video.shouldRenderResolutionState
import com.example.sonara.feature.video.toMedia3VideoPlayerUiState
import com.example.sonara.feature.video.toVideoPlayerUiState
import com.example.sonara.feature.video.VideoQualityUiState
import com.example.sonara.feature.video.VideoPreviousNavigationCoordinator
import kotlin.math.abs
import kotlin.math.hypot

private const val THEME_MOTION_TAG = "SonaraThemeMotion"

/**
 * Duration of the wave-ripple theme reveal, in milliseconds.
 *
 * Immutable brand value: the Sonara web player runs `ToggleTheme animationType="wave-ripple"` at
 * `duration={800}`, which the web implementation scales by 1.5 to 1200 ms
 * (`WEB_THEME_TOGGLE_MOTION_SPECIFICATION.md` section 2.2). Do not shorten it -- the first ~400 ms
 * are the anticipation phase, so a shorter duration does not just speed the reveal up, it deletes
 * the part of the motion that gives it its character.
 */
private const val THEME_REVEAL_DURATION_MS = 1200

/**
 * Live read of the platform animator duration scale. Developer options ("Animator duration scale"),
 * battery saver, and the accessibility "remove animations" switch all write to this setting.
 *
 * Compose's animation clock honours it continuously -- at a scale of 0 every tween completes on its
 * first frame -- so the theme reveal must consult it at the moment of the toggle. A value cached at
 * startup goes stale as soon as the user flips any of those switches, and the reveal then "runs" in
 * 0 ms while still reporting success.
 */
private fun systemAnimatorDurationScale(context: android.content.Context): Float =
    try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    } catch (_: Exception) {
        1f
    }

private val DownloadTrackSaver: Saver<Track?, ArrayList<String?>> = Saver(
    save = { track ->
        if (track == null) null
        else arrayListOf(track.id, track.title, track.artist, track.album, track.durationMs.toString(), track.artworkUrl)
    },
    restore = { list ->
        if (list == null || list.size < 6) null
        else Track(
            id = list[0] ?: "",
            title = list[1] ?: "",
            artist = list[2] ?: "",
            album = list[3] ?: "",
            durationMs = list[4]?.toLongOrNull() ?: 0L,
            artworkUrl = list[5]
        )
    }
)

/**
 * Root composition shell hosting persistent Desktop MiniPlayer, Navigation, Lyrics Sheet, Playlists, and Screens.
 *
 * Theme changes use Web View Transition parity ("wave-ripple"): the outgoing theme is mounted as a
 * still backdrop and the live shell -- which is never unmounted -- is clipped to a circle grown from
 * the SCREEN CENTRE over 1200 ms on an anticipatory overshoot curve. The reveal is driven entirely
 * from inside the draw block, so it costs no recomposition and no re-layout.
 *
 * The geometry, origin, easing and duration are frozen brand identity. See
 * [THEME_REVEAL_DURATION_MS] and the draw block on the live shell below.
 */
@Composable
fun SonaraAppRoot(
    playerViewModel: PlayerViewModel,
    libraryViewModel: LibraryViewModel,
    searchViewModel: SearchViewModel,
    homeViewModel: HomeViewModel,
    lyricsViewModel: LyricsViewModel,
    playlistViewModel: PlaylistViewModel,
    settingsViewModel: SettingsViewModel,
    backendClient: SonaraBackendClient,
    videoPlaybackViewModel: VideoPlaybackViewModel,
    importViewModel: ImportViewModel? = null,
    themeMode: ThemeMode,
    selectedPalette: ColorPalette = ColorPalette.SONARA_CLASSIC,
    onToggleTheme: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    /**
     * Phase 2B: origin-carrying play intent. Each surface supplies its own explicit semantic
     * origin (Search, Library, Home, or Playlist); callers that do not opt in fail closed.
     */
     onPlayTrackWithOrigin: (Track, PlaybackOrigin) -> Unit = { track, _ -> onPlayTrack(track) },
     onPlayTrackWithContext: (Track, PlaybackOrigin, List<Track>) -> Unit = { track, origin, _ ->
         onPlayTrackWithOrigin(track, origin)
     },
    profileViewModel: ProfileViewModel? = null,
    openExpandedPlayerTrigger: Long = 0L,
    modifier: Modifier = Modifier
) {
    val importFallbackState = remember { kotlinx.coroutines.flow.MutableStateFlow(ImportUiState()) }
    val importState by (importViewModel?.uiState ?: importFallbackState).collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val profileFallback = remember { kotlinx.coroutines.flow.MutableStateFlow(ProfileUiState()) }
    val profileFlow = remember(profileViewModel, lifecycleOwner) {
        (profileViewModel?.uiState ?: profileFallback).flowWithLifecycle(lifecycleOwner.lifecycle, Lifecycle.State.STARTED)
    }
    val profileState by profileFlow.collectAsState(initial = ProfileUiState())
    DisposableEffect(lifecycleOwner, profileViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) profileViewModel?.refreshIdentity()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Register once, outside the live/outgoing theme shells.
    val picturePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        profileViewModel?.selectPicture(it?.toString())
    }
    val playerState by playerViewModel.uiState.collectAsState()
    val libraryState by libraryViewModel.uiState.collectAsState()
    val searchState by searchViewModel.uiState.collectAsState()
    val searchQuery by searchViewModel.query.collectAsState()
    val homeState by homeViewModel.uiState.collectAsState()
    val lyricsState by lyricsViewModel.uiState.collectAsState()
    val playlistState by playlistViewModel.uiState.collectAsState()
    val settingsState by settingsViewModel.uiState.collectAsState()
    val audioOutputState by playerViewModel.audioOutputState.collectAsState()
    val videoQueueState by videoPlaybackViewModel.state.collectAsState()
    val videoPlaybackState by videoPlaybackViewModel.playback.collectAsState()
    val videoMedia3State by videoPlaybackViewModel.media3State.collectAsState()
    val currentVideoMedia3Player by videoPlaybackViewModel.currentMedia3PlayerFlow.collectAsState()
    val videoVolume by videoPlaybackViewModel.videoVolume.collectAsState()
    val videoMuted by videoPlaybackViewModel.videoMuted.collectAsState()
    val activeVideoViewCount by videoPlaybackViewModel.activeViewCount.collectAsState()
    val activeVideoIsLive by videoPlaybackViewModel.activeIsLive.collectAsState()
    val activeVideoIsUpcoming by videoPlaybackViewModel.activeIsUpcoming.collectAsState()
    val videoFeedbackMessage by videoPlaybackViewModel.feedbackMessage.collectAsState()
    val activeProgressMap by playerViewModel.activeProgressMap.collectAsState()
    val isVideoDownloadSheetOpen by videoPlaybackViewModel.isVideoDownloadSheetOpen.collectAsState()
    val availableDownloadOptions by videoPlaybackViewModel.availableDownloadOptions.collectAsState()
    val selectedDownloadOption by videoPlaybackViewModel.selectedDownloadOption.collectAsState()
    val downloadPreselectionResult by videoPlaybackViewModel.downloadPreselectionResult.collectAsState()
    val isExtractingDownloadOptions by videoPlaybackViewModel.isExtractingDownloadOptions.collectAsState()
    val videoQualityState = if (
        videoPlaybackState.route == com.example.sonara.feature.video.VideoPlaybackRoute.MEDIA3 ||
            videoPlaybackState.route == com.example.sonara.feature.video.VideoPlaybackRoute.RESOLVING
    ) {
        VideoQualityUiState(
            requestedQuality = videoPlaybackState.requestedQuality,
            availableHeights = videoMedia3State.availableVideoHeights,
            actualHeight = videoMedia3State.selectedVideoHeight,
            isPreparing = videoPlaybackState.route == com.example.sonara.feature.video.VideoPlaybackRoute.RESOLVING ||
                (videoMedia3State.availableVideoHeights.isEmpty() && videoMedia3State.availableVideoQualities.isEmpty()),
            availableQualities = videoMedia3State.availableVideoQualities,
            availableQualityOptions = videoMedia3State.availableVideoQualityOptions,
            actualQuality = videoMedia3State.selectedVideoQuality
        )
    } else {
        null
    }

    var navigation by rememberSaveable(stateSaver = ShellNavigationState.Saver) { mutableStateOf(ShellNavigationState()) }
    val currentDestination = navigation.current
    var isExpandedPlayerOpen by rememberSaveable { mutableStateOf(false) }
    var isAudioOutputDialogOpen by rememberSaveable { mutableStateOf(false) }
    var activeVideoId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeVideoTitle by rememberSaveable { mutableStateOf("") }
    var activeVideoArtist by rememberSaveable { mutableStateOf("") }
    var activeVideoAlbum by rememberSaveable { mutableStateOf("") }
    var activeVideoDurationMs by rememberSaveable { mutableStateOf(0L) }
    var activeVideoArtworkUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var activeVideoController by remember { mutableStateOf<YouTubePlayerController?>(null) }
    var activeVideoPlayerState by remember { mutableStateOf<YouTubePlayerState?>(null) }
    var handledEndedVideoId by remember { mutableStateOf<String?>(null) }
    val activeVideoTrack = activeVideoId?.let { videoId ->
        Track(
            id = videoId,
            title = activeVideoTitle,
            artist = activeVideoArtist,
            album = activeVideoAlbum,
            durationMs = activeVideoDurationMs,
            artworkUrl = activeVideoArtworkUrl
        )
    }
    val closeVideo = {
        videoPlaybackViewModel.stop()
        activeVideoController = null
        activeVideoPlayerState = null
        activeVideoId = null
        activeVideoTitle = ""
        activeVideoArtist = ""
        activeVideoAlbum = ""
        activeVideoDurationMs = 0L
        activeVideoArtworkUrl = null
        handledEndedVideoId = null
    }
    fun activateVideoTrack(track: Track) {
        activeVideoController?.pause()
        activeVideoController = null
        val retainedPos = videoPlaybackViewModel.getIFramePosition(track.id).takeIf { it > 0L }
        activeVideoPlayerState = YouTubePlayerState(
            videoId = track.id,
            generation = 1L,
            currentPositionMs = retainedPos
        )
        handledEndedVideoId = null
        activeVideoId = track.id
        activeVideoTitle = track.title
        activeVideoArtist = track.artist
        activeVideoAlbum = track.album
        activeVideoDurationMs = track.durationMs
        activeVideoArtworkUrl = track.artworkUrl
    }

    LaunchedEffect(openExpandedPlayerTrigger) {
        if (openExpandedPlayerTrigger > 0L) {
            isExpandedPlayerOpen = true
        }
    }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(isExpandedPlayerOpen) {
        if (isExpandedPlayerOpen) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    // System back navigation routing:
    // 1. Settings routes back to previous destination (or Home fallback).
    // 2. Peer tabs (Search, Library, Playlists root) route back to Home instead of closing the app.
    // 3. Playlists detail (selectedPlaylist != null) is excluded here so UserPlaylistDetailScreen's
    //    own BackHandler can pop the playlist detail first.
    BackHandler(
        enabled = (activeVideoTrack != null && !isExpandedPlayerOpen) || (
            currentDestination != NavigationDestination.Home &&
                (currentDestination != NavigationDestination.Playlists || playlistState.selectedPlaylist == null)
            )
    ) {
        if (activeVideoTrack != null) {
            closeVideo()
        } else {
            navigation = navigation.back()
        }
    }

    val isCurrentTrackFavorite = remember(libraryState.likedSongs, playerState.trackId) {
        libraryState.likedSongs.any { it.id == playerState.trackId }
    }
    val effectivePlayerState = playerState.copy(isFavorite = isCurrentTrackFavorite)

    val presentedPlayerState = when {
        activeVideoTrack == null -> effectivePlayerState
        videoPlaybackState.route == com.example.sonara.feature.video.VideoPlaybackRoute.MEDIA3 ->
            activeVideoTrack.toMedia3VideoPlayerUiState(
                mediaState = videoMedia3State,
                isFavorite = libraryState.likedSongs.any { it.id == activeVideoTrack.id },
                volume = videoVolume,
                isMuted = videoMuted,
                isShuffled = videoQueueState.isShuffled,
                repeatMode = videoQueueState.repeatMode,
                viewCount = activeVideoViewCount,
                isLive = activeVideoIsLive,
                isUpcoming = activeVideoIsUpcoming
            )
        else -> activeVideoTrack.toVideoPlayerUiState(
            youtubeState = activeVideoPlayerState
                ?: YouTubePlayerState(
                    videoId = activeVideoTrack.id,
                    generation = 1L,
                    currentPositionMs = videoPlaybackViewModel.getIFramePosition(activeVideoTrack.id).takeIf { it > 0L },
                    isLive = activeVideoIsLive,
                    isUpcoming = activeVideoIsUpcoming
                ),
            isFavorite = libraryState.likedSongs.any { it.id == activeVideoTrack.id },
            volume = videoVolume,
            isMuted = videoMuted,
            isShuffled = videoQueueState.isShuffled,
            repeatMode = videoQueueState.repeatMode,
            viewCount = activeVideoViewCount,
            isLive = activeVideoPlayerState?.isLive ?: activeVideoIsLive,
            isUpcoming = activeVideoPlayerState?.isUpcoming ?: activeVideoIsUpcoming
        )
    }

    val downloadsMap by playerViewModel.downloads.collectAsState()
    val currentDownloadInfo = downloadsMap[presentedPlayerState.trackId]
    val isCurrentTrackDownloaded = currentDownloadInfo?.status == com.example.sonara.domain.model.DownloadStatus.DOWNLOADED
    val isCurrentTrackDownloading = currentDownloadInfo?.status == com.example.sonara.domain.model.DownloadStatus.DOWNLOADING || currentDownloadInfo?.status == com.example.sonara.domain.model.DownloadStatus.QUEUED

    var activeDownloadTrack by rememberSaveable(stateSaver = DownloadTrackSaver) { mutableStateOf<Track?>(null) }

    val onPresentedPlay: () -> Unit = {
        if (activeVideoTrack != null) {
            videoPlaybackViewModel.play()
            if (videoPlaybackState.route == com.example.sonara.feature.video.VideoPlaybackRoute.IFRAME) {
                activeVideoController?.play()
            }
        } else {
            playerViewModel.play()
        }
    }

    LaunchedEffect(activeVideoId, activeVideoPlayerState?.playbackState, videoPlaybackState.route) {
        val videoId = activeVideoId
        if (videoPlaybackState.route != com.example.sonara.feature.video.VideoPlaybackRoute.IFRAME ||
            activeVideoPlayerState?.playbackState != com.example.sonara.feature.video.YouTubePlaybackState.ENDED
        ) {
            if (handledEndedVideoId == videoId) handledEndedVideoId = null
        } else if (videoId != null && handledEndedVideoId != videoId) {
            handledEndedVideoId = videoId
            videoPlaybackViewModel.onEnded { track -> activateVideoTrack(track) }
        }
    }
    val onPresentedPause: () -> Unit = {
        if (activeVideoTrack != null) {
            videoPlaybackViewModel.pause()
            if (videoPlaybackState.route == com.example.sonara.feature.video.VideoPlaybackRoute.IFRAME) {
                activeVideoController?.pause()
            }
        } else {
            playerViewModel.pause()
        }
    }
    val onPresentedSeek: (Float) -> Unit = { fraction ->
        if (activeVideoTrack != null) {
            if (videoPlaybackState.route == com.example.sonara.feature.video.VideoPlaybackRoute.MEDIA3) {
                val targetMs = VideoPreviousNavigationCoordinator.calculateSeekTargetMs(fraction, videoMedia3State.durationMs)
                videoPlaybackViewModel.seekMedia3(targetMs)
            } else {
                val durationMs = activeVideoPlayerState?.durationMs
                if (durationMs != null && durationMs > 0L) {
                    val targetMs = VideoPreviousNavigationCoordinator.calculateSeekTargetMs(fraction, durationMs)
                    activeVideoController?.seekTo(targetMs)
                    videoPlaybackViewModel.updateIFramePosition(activeVideoTrack.id, targetMs, durationMs)
                    activeVideoPlayerState = activeVideoPlayerState?.copy(currentPositionMs = targetMs)
                }
            }
        } else {
            playerViewModel.seekTo((fraction * playerState.durationMs).toLong())
        }
    }
    val onPresentedSeekBackward10: () -> Unit = {
        if (activeVideoTrack != null) {
            val isMedia3 = videoPlaybackState.route == com.example.sonara.feature.video.VideoPlaybackRoute.MEDIA3
            val currentPos = VideoPreviousNavigationCoordinator.resolveCurrentPosition(
                isMedia3 = isMedia3,
                media3PositionMs = videoMedia3State.currentPositionMs,
                iframeStatePositionMs = activeVideoPlayerState?.currentPositionMs,
                retainedIFramePositionMs = videoPlaybackViewModel.getIFramePosition(activeVideoTrack.id)
            )
            val targetMs = (currentPos - 10_000L).coerceAtLeast(0L)
            if (isMedia3) {
                videoPlaybackViewModel.seekMedia3(targetMs)
            } else {
                val durationMs = activeVideoPlayerState?.durationMs ?: 0L
                activeVideoController?.seekTo(targetMs)
                videoPlaybackViewModel.updateIFramePosition(activeVideoTrack.id, targetMs, durationMs)
                activeVideoPlayerState = activeVideoPlayerState?.copy(currentPositionMs = targetMs)
            }
        } else {
            val currentPos = playerState.currentPositionMs
            val targetMs = (currentPos - 10_000L).coerceAtLeast(0L)
            playerViewModel.seekTo(targetMs)
        }
    }
    val onPresentedSeekForward10: () -> Unit = {
        if (activeVideoTrack != null) {
            val isMedia3 = videoPlaybackState.route == com.example.sonara.feature.video.VideoPlaybackRoute.MEDIA3
            val currentPos = VideoPreviousNavigationCoordinator.resolveCurrentPosition(
                isMedia3 = isMedia3,
                media3PositionMs = videoMedia3State.currentPositionMs,
                iframeStatePositionMs = activeVideoPlayerState?.currentPositionMs,
                retainedIFramePositionMs = videoPlaybackViewModel.getIFramePosition(activeVideoTrack.id)
            )
            val durationMs = if (isMedia3) videoMedia3State.durationMs else (activeVideoPlayerState?.durationMs ?: 0L)
            val isLive = activeVideoPlayerState?.isLive ?: activeVideoIsLive
            val targetMs = if (!isLive && durationMs > 0L) {
                (currentPos + 10_000L).coerceAtMost(durationMs)
            } else {
                currentPos + 10_000L
            }
            if (isMedia3) {
                videoPlaybackViewModel.seekMedia3(targetMs)
            } else {
                activeVideoController?.seekTo(targetMs)
                videoPlaybackViewModel.updateIFramePosition(activeVideoTrack.id, targetMs, durationMs)
                activeVideoPlayerState = activeVideoPlayerState?.copy(currentPositionMs = targetMs)
            }
        } else {
            val durationMs = playerState.durationMs
            val targetMs = if (!playerState.isLive && durationMs > 0L) {
                (playerState.currentPositionMs + 10_000L).coerceAtMost(durationMs)
            } else {
                playerState.currentPositionMs + 10_000L
            }
            playerViewModel.seekTo(targetMs)
        }
    }
    val onPresentedNext: () -> Unit = {
        if (activeVideoTrack == null) {
            playerViewModel.skipToNext()
        } else {
            val isMedia3 = videoPlaybackState.route == com.example.sonara.feature.video.VideoPlaybackRoute.MEDIA3
            if (VideoPreviousNavigationCoordinator.shouldPauseBeforeNext()) {
                if (isMedia3) {
                    videoPlaybackViewModel.pauseMedia3()
                } else {
                    activeVideoController?.pause()
                }
            }
            videoPlaybackViewModel.next { track -> activateVideoTrack(track) }
        }
    }
    val onPresentedPrevious: () -> Unit = {
        if (activeVideoTrack == null) {
            playerViewModel.skipToPrevious()
        } else {
            val isMedia3 = videoPlaybackState.route == com.example.sonara.feature.video.VideoPlaybackRoute.MEDIA3
            val currentPos = VideoPreviousNavigationCoordinator.resolveCurrentPosition(
                isMedia3 = isMedia3,
                media3PositionMs = videoMedia3State.currentPositionMs,
                iframeStatePositionMs = activeVideoPlayerState?.currentPositionMs,
                retainedIFramePositionMs = videoPlaybackViewModel.getIFramePosition(activeVideoTrack.id)
            )
            val hasPrevious = videoPlaybackViewModel.peekPreviousTrack() != null
            if (VideoPreviousNavigationCoordinator.shouldPauseBeforePrevious(currentPos, hasPrevious)) {
                if (isMedia3) {
                    videoPlaybackViewModel.pauseMedia3()
                } else {
                    activeVideoController?.pause()
                }
            }
            videoPlaybackViewModel.previous(
                currentPositionMs = currentPos,
                onRestartCurrent = {
                    if (isMedia3) {
                        videoPlaybackViewModel.seekMedia3(0L)
                    } else {
                        activeVideoController?.seekTo(0L)
                        activeVideoTrack?.let { track ->
                            videoPlaybackViewModel.updateIFramePosition(track.id, 0L)
                        }
                        activeVideoPlayerState = activeVideoPlayerState?.copy(currentPositionMs = 0L)
                            ?: activeVideoTrack?.let { track ->
                                YouTubePlayerState(videoId = track.id, generation = 1L, currentPositionMs = 0L)
                            }
                    }
                },
                onTrackReady = { track -> activateVideoTrack(track) }
            )
        }
    }
    val onPresentedVolumeChange: (Float) -> Unit = { volume ->
        if (activeVideoTrack == null) {
            playerViewModel.setVolume(volume)
        } else {
            videoPlaybackViewModel.setVolume(volume)
            activeVideoController?.setVolume(volume)
        }
    }
    val onPresentedToggleMute: () -> Unit = {
        if (activeVideoTrack == null) {
            playerViewModel.toggleMute()
        } else {
            val isMuted = videoPlaybackViewModel.toggleMute()
            activeVideoController?.setMuted(isMuted)
        }
    }

    val videoMediaContent: (@Composable (Modifier) -> Unit)? = activeVideoTrack?.let { videoTrack ->
        { surfaceModifier ->
            when {
                videoPlaybackState.route.shouldRenderMedia3Surface() -> {
                    VideoMedia3Surface(
                        player = currentVideoMedia3Player ?: videoPlaybackViewModel.currentMedia3Player(),
                        modifier = surfaceModifier,
                        isVisible = isExpandedPlayerOpen
                    )
                }
                videoPlaybackState.route.shouldRenderResolutionState() -> {
                    VideoResolutionSurface(modifier = surfaceModifier)
                }
                else -> {
                    VideoMediaCard(
                        videoId = videoTrack.id,
                        backendClient = backendClient,
                        initialPositionMs = videoPlaybackViewModel.getIFramePosition(videoTrack.id),
                        autoPlay = videoPlaybackState.userPlayIntent,
                        modifier = surfaceModifier,
                        onCanvasTap = {
                            if (presentedPlayerState.isPlaying) {
                                onPresentedPause()
                            } else {
                                onPresentedPlay()
                            }
                        },
                        onControllerAvailable = { controller ->
                            if (activeVideoId == videoTrack.id) {
                                activeVideoController = controller
                                if (controller != null) {
                                    controller.setVolume(videoPlaybackViewModel.videoVolume.value)
                                    if (videoPlaybackViewModel.videoMuted.value) {
                                        controller.setMuted(true)
                                    }
                                }
                            }
                        },
                        onPlayerStateChanged = { state ->
                            if (activeVideoId == videoTrack.id) {
                                activeVideoPlayerState = state
                                state.currentPositionMs?.let { pos ->
                                    videoPlaybackViewModel.updateIFramePosition(videoTrack.id, pos, state.durationMs)
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    val context = LocalContext.current

    LaunchedEffect(playlistState.feedbackMessage) {
        playlistState.feedbackMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            playlistViewModel.clearFeedbackMessage()
        }
    }

    LaunchedEffect(videoFeedbackMessage) {
        videoFeedbackMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            videoPlaybackViewModel.clearFeedbackMessage()
        }
    }

    // The in-app preference is a hard opt-out. The *system* animator scale is deliberately NOT
    // cached here: it can flip mid-session (battery saver, accessibility "remove animations"), and
    // Compose's animation clock honours it live -- a stale "animations are on" read produces a
    // 0 ms "animation" that draws no frames at all. It is re-read at toggle time instead.
    val reduceMotionPreference = settingsState.preferences.reduceMotion

    val isSystemDark = isSystemInDarkTheme()
    val targetIsDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    var displayedIsDark by remember { mutableStateOf(targetIsDark) }
    val view = LocalView.current
    val hapticFeedbackPreference = settingsState.preferences.hapticFeedbackEnabled
    val sonaraHaptics = remember(view, hapticFeedbackPreference) {
        AndroidSonaraHapticFeedback(view, hapticFeedbackPreference)
    }
    val activity = remember(view) {
        generateSequence(view.context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>()
            .firstOrNull()
    }
    SideEffect {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !displayedIsDark
                isAppearanceLightNavigationBars = !displayedIsDark
            }
        }
    }
    var previousIsDark by remember { mutableStateOf(targetIsDark) }
    var isTransitioning by remember { mutableStateOf(false) }
    val rippleProgress = remember { Animatable(1f) }

    // Single, permanently mounted Home scroll state. The reveal backdrop gets its own seeded copy
    // so the live list is never re-created (and never re-measured from the top) by a theme change.
    val homeListState = rememberLazyListState()
    val profileListState = rememberLazyListState()
    var backdropProfileScroll by remember { mutableStateOf(0 to 0) }
    var backdropScroll by remember { mutableStateOf(0 to 0) }

    // Guards against a cancelled reveal (rapid double toggle) tearing down the reveal that replaced
    // it: the loser's finally block would otherwise clear isTransitioning out from under the winner.
    val revealEpoch = remember { java.util.concurrent.atomic.AtomicInteger(0) }

    LaunchedEffect(themeMode, targetIsDark) {
        if (targetIsDark == displayedIsDark) return@LaunchedEffect
        val epoch = revealEpoch.incrementAndGet()

        val systemScale = systemAnimatorDurationScale(context)
        if (reduceMotionPreference || systemScale == 0f) {
            android.util.Log.d(
                THEME_MOTION_TAG,
                "reveal skipped (reduceMotion=$reduceMotionPreference, systemAnimatorScale=$systemScale)"
            )
            rippleProgress.snapTo(1f)
            previousIsDark = targetIsDark
            displayedIsDark = targetIsDark
            isTransitioning = false
            return@LaunchedEffect
        }

        // Close the circle BEFORE the incoming theme is adopted, otherwise the new theme lands
        // full-screen for one frame and the reveal is over before it begins.
        rippleProgress.snapTo(0f)
        previousIsDark = displayedIsDark
        backdropProfileScroll = profileListState.firstVisibleItemIndex to profileListState.firstVisibleItemScrollOffset
        backdropScroll = Pair(
            homeListState.firstVisibleItemIndex,
            homeListState.firstVisibleItemScrollOffset
        )
        displayedIsDark = targetIsDark
        isTransitioning = true
        android.util.Log.d(THEME_MOTION_TAG, "reveal start: dark $previousIsDark -> $targetIsDark")

        try {
            // Spend the expensive frames before the clock starts running. Mounting the
            // outgoing-theme backdrop is the heaviest frame of the whole toggle, and tween() is
            // wall-clock driven: it does not catch up, it jumps. Without this gate the first frame
            // that reaches the screen is already near the end of the curve, which reads as
            // "the animation never rendered at all".
            withFrameNanos { }
            withFrameNanos { }

            val startNanos = System.nanoTime()
            rippleProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = THEME_REVEAL_DURATION_MS,
                    // Immutable brand curve, ported 1:1 from the web player's
                    // cubic-bezier(0.68, -0.55, 0.265, 1.55). It deliberately dips below 0 (to
                    // -0.093 at 240ms) and overshoots past 1 (to +1.093 at 960ms). Animatable is
                    // unbounded here on purpose so both excursions survive.
                    easing = CubicBezierEasing(0.68f, -0.55f, 0.265f, 1.55f)
                )
            )
            android.util.Log.d(
                THEME_MOTION_TAG,
                "reveal ran ${(System.nanoTime() - startNanos) / 1_000_000}ms of an expected " +
                    "${THEME_REVEAL_DURATION_MS}ms (systemAnimatorScale=$systemScale)"
            )
        } finally {
            if (revealEpoch.get() == epoch) {
                isTransitioning = false
                previousIsDark = targetIsDark
            }
        }
    }

    // One argument list, two mount points: the live shell, and -- only while the reveal runs -- the
    // outgoing-theme backdrop beneath it. Sibling call sites, not the two arms of an if/else, so a
    // theme change no longer tears the live shell down and rebuilds it from scratch.
    val shellContent: @Composable (LazyListState, LazyListState) -> Unit = { listState, profileScroll ->
        AppScaffoldContent(
            currentDestination = currentDestination,
            onNavigate = { navigation = navigation.navigate(it) },
            onOpenSettings = { navigation = navigation.openSettings() },
            onOpenProfile = {
                profileViewModel?.refreshIdentity()
                navigation = navigation.openProfile()
            },
            onBack = { navigation = navigation.back() },
            profileState = profileState,
            profileViewModel = profileViewModel,
            profileListState = profileScroll,
            onChooseProfilePicture = {
                picturePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            themeMode = themeMode,
            onToggleTheme = onToggleTheme,
            playerState = presentedPlayerState,
            playerViewModel = playerViewModel,
            libraryState = libraryState,
            libraryViewModel = libraryViewModel,
            searchState = searchState,
            searchQuery = searchQuery,
            searchViewModel = searchViewModel,
            homeState = homeState,
            homeViewModel = homeViewModel,
            homeListState = listState,
            playlistState = playlistState,
            playlistViewModel = playlistViewModel,
            settingsState = settingsState,
            settingsViewModel = settingsViewModel,
            importViewModel = importViewModel,
            audioOutputState = audioOutputState,
            onPlayTrack = { track ->
                if (activeVideoTrack != null) closeVideo()
                onPlayTrack(track)
            },
             onPlayTrackWithOrigin = { track, origin ->
                 if (activeVideoTrack != null) closeVideo()
                 onPlayTrackWithOrigin(track, origin)
             },
             onPlayTrackWithContext = { track, origin, contextQueue ->
                 if (activeVideoTrack != null) closeVideo()
                 onPlayTrackWithContext(track, origin, contextQueue)
             },
            onPlayCurrent = onPresentedPlay,
            onPauseCurrent = onPresentedPause,
            onNextCurrent = onPresentedNext,
            onPreviousCurrent = onPresentedPrevious,
            onSeekCurrent = onPresentedSeek,
            onOpenVideo = { track ->
                playerViewModel.pause()
                videoPlaybackViewModel.seed(track) { activateVideoTrack(it) }
                isExpandedPlayerOpen = true
            },
            onOpenVideoWithContext = { track, fallbackTracks ->
                playerViewModel.pause()
                videoPlaybackViewModel.seed(track, searchFallback = fallbackTracks) { activateVideoTrack(it) }
                isExpandedPlayerOpen = true
            },
            onOpenExpandedPlayer = { isExpandedPlayerOpen = true },
                 onOpenAudioOutputSelector = {
                playerViewModel.refreshAudioOutputs()
                isAudioOutputDialogOpen = true
            }
        )
    }

    // Centralized reduced-motion gate for the whole navigation motion system (shell + Home +
    // Playlists all read LocalReduceMotion). Provided once here so both the live shell and the
    // theme-reveal backdrop inherit the same value. System animator-duration-scale == 0 is honoured
    // automatically by Compose's clock and needs no entry here (see SonaraMotion).
    CompositionLocalProvider(
        LocalReduceMotion provides reduceMotionPreference,
        LocalSonaraHaptics provides sonaraHaptics
    ) {
    Box(modifier = modifier.fillMaxSize()) {
        // BACKDROP: the outgoing theme, held still beneath the growing circle. Mounted for the
        // duration of the reveal only, and only ever as a sibling of the live shell.
        if (isTransitioning) {
            val backdropListState = rememberLazyListState(
                initialFirstVisibleItemIndex = backdropScroll.first,
                initialFirstVisibleItemScrollOffset = backdropScroll.second
            )
            SonaraTheme(darkTheme = previousIsDark, palette = selectedPalette) {
                val backdropProfileListState = rememberLazyListState(
                    initialFirstVisibleItemIndex = backdropProfileScroll.first,
                    initialFirstVisibleItemScrollOffset = backdropProfileScroll.second
                )
                shellContent(backdropListState, backdropProfileListState)
            }
        }

        // LIVE SHELL: one permanent call site. While the reveal runs it already wears the incoming
        // theme and is clipped to the circle growing out of the screen centre; at rest it draws
        // unclipped. isTransitioning and rippleProgress are read inside the draw block, so each
        // frame of the reveal re-runs the draw phase only -- no recomposition, no re-layout.
        SonaraTheme(darkTheme = displayedIsDark, palette = selectedPalette) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusProperties {
                        canFocus = !isExpandedPlayerOpen
                    }
                    .then(
                        if (isExpandedPlayerOpen) {
                            Modifier.clearAndSetSemantics { }
                        } else {
                            Modifier
                        }
                    )
                    .drawWithContent {
                        // Applied unconditionally so the modifier chain never changes shape; the
                        // draw block itself decides whether to clip. Reading isTransitioning here
                        // instead of branching on it in composition keeps the entire reveal off the
                        // composition and layout phases.
                        if (!isTransitioning) {
                            drawContent()
                            return@drawWithContent
                        }

                        // FROZEN GEOMETRY -- centre origin, half-diagonal radius. Origin and radius
                        // are a matched pair: at |progress| == 1f the circle is tangent to all four
                        // corners simultaneously. Changing one without the other breaks coverage.
                        val maxRadius = hypot(size.width / 2f, size.height / 2f)

                        // USING ABSOLUTE VALUE!
                        // The easing curve (CubicBezierEasing(0.68f, -0.55f, 0.265f, 1.55f))
                        // dips into the negatives for the first ~300ms to create "anticipation".
                        // If clamped to 0, it stays invisible.
                        // If absolute, it appears, shrinks back, then blasts outward!
                        val currentRadius = abs(rippleProgress.value * maxRadius)

                        val centerOffset = Offset(size.width / 2f, size.height / 2f)

                        clipPath(
                            path = Path().apply {
                                addOval(
                                    Rect(
                                        center = centerOffset,
                                        radius = currentRadius
                                    )
                                )
                            }
                        ) {
                            this@drawWithContent.drawContent()
                        }
                    }
            ) {
                shellContent(homeListState, profileListState)
            }
        }

        // Modal Expanded Player Screen (Immersive Now Playing)
        SonaraTheme(darkTheme = displayedIsDark, palette = selectedPalette) {
            val audioFormat by playerViewModel.expandedAudioFormat.collectAsState()
            val expandedAudioFormat = if (activeVideoTrack == null) audioFormat else null
            ExpandedPlayerScreen(
                isExpanded = isExpandedPlayerOpen,
                playerState = presentedPlayerState,
                audioFormat = expandedAudioFormat,
                lyricsState = lyricsState,
                onCollapse = { isExpandedPlayerOpen = false },
                onPlay = onPresentedPlay,
                onPause = onPresentedPause,
                onNext = onPresentedNext,
                onPrevious = onPresentedPrevious,
                 peekNextTrack = { if (activeVideoTrack == null) playerViewModel.peekNextTrack() else videoPlaybackViewModel.peekNextTrack() },
                 peekPreviousTrack = { if (activeVideoTrack == null) playerViewModel.peekPreviousTrack() else videoPlaybackViewModel.peekPreviousTrack() },
                onSeek = onPresentedSeek,
                onSeekBackward10 = onPresentedSeekBackward10,
                onSeekForward10 = onPresentedSeekForward10,
                onToggleShuffle = { if (activeVideoTrack == null) playerViewModel.toggleShuffle() else videoPlaybackViewModel.toggleShuffle() },
                onToggleRepeat = { if (activeVideoTrack == null) playerViewModel.toggleRepeatMode() else videoPlaybackViewModel.toggleRepeat() },
                onToggleFavorite = {
                    if (presentedPlayerState.trackId.isNotBlank()) {
                        val currentTrack = Track(
                            id = presentedPlayerState.trackId,
                            title = presentedPlayerState.trackTitle,
                            artist = presentedPlayerState.artistName,
                            album = presentedPlayerState.albumTitle,
                            artworkUrl = presentedPlayerState.artworkUrl
                        )
                        libraryViewModel.toggleLike(currentTrack, presentedPlayerState.isFavorite) { isNowLiked ->
                            if (isNowLiked) sonaraHaptics.performConfirm() else sonaraHaptics.performTick()
                        }
                    }
                },
                onAddPlaylist = {
                    if (presentedPlayerState.trackId.isNotBlank()) {
                        val currentTrack = Track(
                            id = presentedPlayerState.trackId,
                            title = presentedPlayerState.trackTitle,
                            artist = presentedPlayerState.artistName,
                            album = presentedPlayerState.albumTitle,
                            artworkUrl = presentedPlayerState.artworkUrl
                        )
                        playlistViewModel.openAddToPlaylist(currentTrack)
                    }
                },
                onVolumeChange = onPresentedVolumeChange,
                onToggleMute = onPresentedToggleMute,
                onToggleRomanization = { lyricsViewModel.toggleRomanization() },
                isDownloaded = isCurrentTrackDownloaded,
                isDownloading = isCurrentTrackDownloading,
                onToggleDownload = {
                    val currentTrack = Track(
                        id = presentedPlayerState.trackId,
                        title = presentedPlayerState.trackTitle,
                        artist = presentedPlayerState.artistName,
                        album = presentedPlayerState.albumTitle,
                        artworkUrl = presentedPlayerState.artworkUrl
                    )
                    if (activeVideoTrack != null) {
                        val downloadInfo = downloadsMap[currentTrack.id]
                        if (downloadInfo != null && (downloadInfo.status == com.example.sonara.domain.model.DownloadStatus.DOWNLOADING || downloadInfo.status == com.example.sonara.domain.model.DownloadStatus.DOWNLOADED)) {
                            activeDownloadTrack = currentTrack
                        } else {
                            videoPlaybackViewModel.onOpenDownloadSheet()
                        }
                    } else if (SoundcloudSourceIdentity.isSoundcloudTrackId(currentTrack.id)) {
                        Toast.makeText(context, R.string.download_unsupported_soundcloud, Toast.LENGTH_SHORT).show()
                    } else {
                        activeDownloadTrack = currentTrack
                        val downloadInfo = downloadsMap[currentTrack.id]
                        if (downloadInfo == null || (downloadInfo.status != com.example.sonara.domain.model.DownloadStatus.DOWNLOADED && downloadInfo.status != com.example.sonara.domain.model.DownloadStatus.DOWNLOADING)) {
                            playerViewModel.requestDownload(currentTrack)
                        }
                    }
                },
                audioOutputState = audioOutputState,
                onOpenAudioOutputSelector = {
                    playerViewModel.refreshAudioOutputs()
                    isAudioOutputDialogOpen = true
                 },
                 mediaContent = videoMediaContent,
                 videoQualityState = videoQualityState,
                 onSelectVideoQuality = videoPlaybackViewModel::selectVideoQuality,
                 onOpenVideoQualitySelector = videoPlaybackViewModel::onOpenQualitySelector,
                 videoSize = if (videoMedia3State.videoSize.width > 0 && videoMedia3State.videoSize.height > 0) {
                     videoMedia3State.videoSize
                 } else {
                     val playerSize = (currentVideoMedia3Player ?: videoPlaybackViewModel.currentMedia3Player())?.videoSize
                     if (playerSize != null && playerSize.width > 0 && playerSize.height > 0) playerSize else videoMedia3State.videoSize
                 }
             )

            // Centralized DownloadProgressDialog
            if (activeDownloadTrack != null) {
                val track = activeDownloadTrack!!
                val downloadInfo = downloadsMap[track.id]
                DownloadProgressDialog(
                    track = track,
                    downloadInfo = downloadInfo,
                    activeProgress = activeProgressMap[track.id],
                    onCancel = {
                        playerViewModel.cancelDownload(track.id)
                        activeDownloadTrack = null
                    },
                    onRetry = {
                        playerViewModel.requestDownload(track)
                    },
                    onRemove = {
                        playerViewModel.removeDownload(track.id)
                        activeDownloadTrack = null
                    },
                    onPlayOffline = {
                        playerViewModel.playTrack(track)
                        activeDownloadTrack = null
                    },
                    onDismiss = {
                        activeDownloadTrack = null
                    }
                )
            }

            // Centralized VideoDownloadBottomSheet
            if (isVideoDownloadSheetOpen && activeVideoTrack != null) {
                com.example.sonara.feature.video.download.VideoDownloadBottomSheet(
                    track = activeVideoTrack,
                    availableOptions = availableDownloadOptions,
                    selectedOption = selectedDownloadOption,
                    preselectionResult = downloadPreselectionResult,
                    isLoadingOptions = isExtractingDownloadOptions,
                    onSelectOption = videoPlaybackViewModel::selectDownloadOption,
                    onConfirmDownload = videoPlaybackViewModel::confirmVideoDownload,
                    onDismiss = videoPlaybackViewModel::dismissDownloadSheet
                )
            }

            // Centralized AddToPlaylistSheet
            AddToPlaylistSheet(
                isOpen = playlistState.isAddToPlaylistSheetOpen,
                track = playlistState.pendingAddTrack,
                playlists = playlistState.playlists,
                selectedPlaylistId = playlistState.selectedPlaylistIdForAdd,
                onSelectPlaylist = { playlistViewModel.selectPlaylistForAdd(it) },
                onConfirmAdd = { playlistViewModel.addPendingTrackToSelectedPlaylist { sonaraHaptics.performConfirm() } },
                onCreateNewPlaylist = { playlistViewModel.openCreateDialog() },
                onDismiss = { playlistViewModel.dismissAddToPlaylist() }
            )

            // Centralized CreatePlaylistDialog
            CreatePlaylistDialog(
                isOpen = playlistState.isCreateDialogOpen,
                onDismiss = { playlistViewModel.dismissCreateDialog() },
                onConfirm = { name ->
                    playlistViewModel.createPlaylist(name, andAddPendingTrack = playlistState.pendingAddTrack != null) {
                        sonaraHaptics.performConfirm()
                    }
                }
            )

            // Centralized RenamePlaylistDialog
            RenamePlaylistDialog(
                playlist = playlistState.playlistToRename,
                onDismiss = { playlistViewModel.dismissRenameDialog() },
                onConfirm = { newName -> playlistState.playlistToRename?.let { playlistViewModel.renamePlaylist(it.id, newName) } }
            )

            // Centralized DeletePlaylistConfirmationDialog
            DeletePlaylistConfirmationDialog(
                playlist = playlistState.playlistToDelete,
                onDismiss = { playlistViewModel.dismissDeleteDialog() },
                onConfirm = {
                    playlistState.playlistToDelete?.let {
                        playlistViewModel.confirmDeletePlaylist(it.id) { sonaraHaptics.performConfirm() }
                    }
                }
            )

            // Centralized RemoveSongConfirmationDialog
            RemoveSongConfirmationDialog(
                track = playlistState.trackToRemove?.second,
                onDismiss = { playlistViewModel.dismissRemoveTrackDialog() },
                onConfirm = { playlistViewModel.confirmRemoveTrack { sonaraHaptics.performTick() } }
            )

            // Centralized AudioOutputSelectorDialog (Connected to... output switcher)
            if (isAudioOutputDialogOpen) {
                AudioOutputSelectorDialog(
                    state = audioOutputState,
                    onSelectDevice = { device -> playerViewModel.selectAudioOutput(device) },
                    onDismiss = { isAudioOutputDialogOpen = false }
                )
            }
        }
    }
    } // CompositionLocalProvider(LocalReduceMotion)
}

private data class TrackMenuSelection(
    val track: Track,
    val origin: PlaybackOrigin,
    val contextQueue: List<Track>
)

@Composable
private fun AppScaffoldContent(
    currentDestination: NavigationDestination,
    onNavigate: (NavigationDestination) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
    profileState: ProfileUiState,
    profileViewModel: ProfileViewModel?,
    profileListState: LazyListState,
    onChooseProfilePicture: () -> Unit,
    onBack: () -> Unit,
    themeMode: ThemeMode,
    onToggleTheme: () -> Unit,
    playerState: PlayerUiState,
    playerViewModel: PlayerViewModel,
    libraryState: com.example.sonara.feature.library.LibraryUiState,
    libraryViewModel: LibraryViewModel,
    searchState: com.example.sonara.feature.search.SearchUiState,
    searchQuery: String,
    searchViewModel: SearchViewModel,
    homeState: HomeUiState,
    homeViewModel: HomeViewModel,
    homeListState: LazyListState,
    playlistState: PlaylistUiState,
    playlistViewModel: PlaylistViewModel,
    settingsState: SettingsUiState,
    settingsViewModel: SettingsViewModel,
    importViewModel: ImportViewModel? = null,
    audioOutputState: com.example.sonara.domain.model.AudioOutputState,
    onPlayTrack: (Track) -> Unit,
     onPlayTrackWithOrigin: (Track, PlaybackOrigin) -> Unit = { track, _ -> onPlayTrack(track) },
     onPlayTrackWithContext: (Track, PlaybackOrigin, List<Track>) -> Unit = { track, origin, _ ->
         onPlayTrackWithOrigin(track, origin)
     },
    onPlayCurrent: () -> Unit,
    onPauseCurrent: () -> Unit,
    onNextCurrent: () -> Unit,
    onPreviousCurrent: () -> Unit,
    onSeekCurrent: (Float) -> Unit,
    onOpenVideo: (Track) -> Unit,
    onOpenVideoWithContext: (Track, List<Track>) -> Unit = { track, _ -> onOpenVideo(track) },
    onOpenExpandedPlayer: () -> Unit,
    onOpenAudioOutputSelector: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SonaraTheme.colors
    val context = LocalContext.current
    val sonaraHaptics = LocalSonaraHaptics.current
    val importFallbackState = remember { kotlinx.coroutines.flow.MutableStateFlow(ImportUiState()) }
    val importState by (importViewModel?.uiState ?: importFallbackState).collectAsState()
    var trackMenuSelection by remember { mutableStateOf<TrackMenuSelection?>(null) }
    val openTrackMenu: (Track, PlaybackOrigin, List<Track>) -> Unit = { track, origin, queue ->
        // Keep the initiating list and provenance, even if a refresh arrives while the sheet is open.
        // Ordering and duplicate handling remain the responsibility of the existing queue engine.
        trackMenuSelection = TrackMenuSelection(track, origin, queue.toList())
    }

    trackMenuSelection?.let { selection ->
        TrackContextMenuSheet(
            track = selection.track,
            onPlayNext = {
                playerViewModel.playNext(selection.track, origin = selection.origin)
                Toast.makeText(context, R.string.toast_added_to_play_next, Toast.LENGTH_SHORT).show()
            },
            onPlayNow = {
                onPlayTrackWithContext(selection.track, selection.origin, selection.contextQueue)
            },
            onAddToPlaylist = { playlistViewModel.openAddToPlaylist(selection.track) },
            onCreatePlaylistWithSong = { playlistViewModel.openCreatePlaylistWithTrack(selection.track) },
            onDismiss = { trackMenuSelection = null }
        )
    }
    // Single centralized reduced-motion gate (see SonaraMotion / LocalReduceMotion). Read here in
    // composition and captured by the transitionSpec lambdas below, which are not @Composable and
    // so cannot read the CompositionLocal themselves.
    val reduceMotion = LocalReduceMotion.current

    // Resolve home view mode to suppress the global Top Bar when Home is showing a sub-screen.
    // The bar must only appear on the Home Feed surface; detail and catalog sub-screens own their
    // contextual header row and must NOT be double-barred.
    val homeViewMode = resolveHomeViewMode(homeState)

    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (isTablet) {
                SonaraNavigationRail(
                    currentRoute = currentDestination.route,
                    onNavigate = onNavigate
                )
            }

            Scaffold(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.End)
                    )
                    .background(colors.background),
                containerColor = colors.background,
                contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                topBar = {
                    // Contextual top bar — only visible on surfaces that need a persistent global bar.
                    // Detail and catalog sub-screens (ArtistDetail, PlaylistDetail,
                    // CuratedPlaylistsCatalog, FeaturedArtistsCatalog) own their own contextual
                    // header row and receive an empty top bar here.
                    val mainHeader = (currentDestination == NavigationDestination.Home && homeViewMode is HomeViewMode.Feed) ||
                        currentDestination == NavigationDestination.Search ||
                        currentDestination == NavigationDestination.Library ||
                        (currentDestination == NavigationDestination.Playlists && playlistState.selectedPlaylist == null)
                    when {
                        currentDestination == NavigationDestination.Settings -> SonaraTopBar(
                            currentTitle = "", onToggleTheme = onToggleTheme,
                            isSettings = true, onBack = onBack
                        )
                        currentDestination == NavigationDestination.Profile -> SonaraTopBar(
                            currentTitle = "", onToggleTheme = onToggleTheme,
                            backTitle = stringResource(R.string.profile_title), onBack = onBack
                        )
                        mainHeader -> SonaraTopBar(
                            currentTitle = "", onToggleTheme = onToggleTheme,
                            onOpenSettings = onOpenSettings, onBack = onBack,
                            profileIdentity = profileState.currentIdentity, onOpenProfile = onOpenProfile
                        )
                    }
                },
                bottomBar = {
                    Column(
                        modifier = if (isTablet) {
                            Modifier.windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
                            )
                        } else {
                            Modifier
                        }
                    ) {
                        MiniPlayer(
                            state = playerState,
                            onPlay = onPlayCurrent,
                            onPause = onPauseCurrent,
                            onNext = onNextCurrent,
                            onPrevious = onPreviousCurrent,
                            onSeek = onSeekCurrent,
                            onClickBody = onOpenExpandedPlayer,
                            onToggleShuffle = { playerViewModel.toggleShuffle() },
                            onToggleRepeat = { playerViewModel.toggleRepeatMode() },
                            audioOutputState = audioOutputState,
                            onOpenAudioOutputSelector = onOpenAudioOutputSelector
                        )
                        if (!isTablet) {
                            SonaraBottomNavBar(
                                currentRoute = currentDestination.route,
                                onNavigate = onNavigate
                            )
                        }
                    }
                }
            ) { innerPadding ->
                // When a global top bar is present it internally consumes the status bar inset via
                // WindowInsets.statusBars inside SonaraTopBar, and the Scaffold innerPadding.top
                // already accounts for it. When no top bar is rendered (all detail/catalog sub-
                // screens, Search, Library, Playlists) innerPadding.calculateTopPadding() == 0 and
                // content would bleed under the status bar. effectivePadding replaces the missing
                // inset for those cases so every screen stays safely below the notch.
                val hasGlobalTopBar = currentDestination == NavigationDestination.Settings ||
                    currentDestination == NavigationDestination.Profile ||
                    currentDestination == NavigationDestination.Search ||
                    currentDestination == NavigationDestination.Library ||
                    (currentDestination == NavigationDestination.Playlists && playlistState.selectedPlaylist == null) ||
                    (currentDestination == NavigationDestination.Home && homeViewMode is HomeViewMode.Feed)
                val statusBarTop = WindowInsets.statusBars
                    .asPaddingValues()
                    .calculateTopPadding()
                val effectivePadding = if (hasGlobalTopBar) {
                    innerPadding
                } else {
                    PaddingValues(
                        top = statusBarTop,
                        bottom = innerPadding.calculateBottomPadding()
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                ) {
                    // FROZEN navigation motion — see docs/navigation-motion-freeze.md.
                    // Only this inner content region is animated; the Scaffold, MiniPlayer, bottom
                    // nav and rail live OUTSIDE it and never travel. The shell owns three cases:
                    // peer slide, Settings depth, and the Library→playlist depth-forward.
                    // Keyed on `currentDestination` — orthogonal to Home's `HomeViewMode` key and
                    // Playlists' `selectedPlaylist` key, so one navigation action yields exactly ONE
                    // transition (no stacked/double animation).
                    AnimatedContent(
                        targetState = currentDestination,
                        transitionSpec = {
                            when {
                                targetState == NavigationDestination.Settings ->
                                    SonaraMotion.depthForward(reduceMotion)
                                initialState == NavigationDestination.Settings ->
                                    SonaraMotion.depthBack(reduceMotion)
                                targetState == NavigationDestination.Profile ->
                                    SonaraMotion.depthForward(reduceMotion)
                                initialState == NavigationDestination.Profile ->
                                    SonaraMotion.depthBack(reduceMotion)
                                targetState == NavigationDestination.Playlists &&
                                    playlistState.selectedPlaylist != null &&
                                    initialState != NavigationDestination.Playlists ->
                                    SonaraMotion.depthForward(reduceMotion)
                                else -> {
                                    // Peer ↔ peer: restrained full-width horizontal page slide,
                                    // directed by tab order (Home→Search→Library→Playlists). Moving
                                    // DOWN the order is "forward" (current exits left, incoming from
                                    // the right); moving UP is the mirror. Both peers are always in
                                    // `items`, so indexOf is 0..3 here (Settings is handled above and
                                    // never reaches this branch). Reduced motion collapses to an
                                    // opacity-only fade inside peerSlide.
                                    val order = NavigationDestination.items
                                    val forward = order.indexOf(targetState) > order.indexOf(initialState)
                                    SonaraMotion.peerSlide(forward = forward, reduceMotion = reduceMotion)
                                }
                            }
                        },
                        label = "SonaraShellNavTransition",
                        // clipToBounds keeps the peer slide inside the content region: as one peer
                        // slides out and the next slides in, neither may draw past this Box onto the
                        // navigation rail (tablet) or the screen edge. Harmless for depth (its scale
                        // stays within bounds). The chrome (top bar, MiniPlayer, bottom nav, rail)
                        // lives OUTSIDE this Box and never moves.
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                    ) { destination ->
                    when (destination) {
                        NavigationDestination.Home -> {
                            HomeScreen(
                                state = homeState,
                                listState = homeListState,
                                contentPadding = effectivePadding,
                                onArtistClick = { artist -> homeViewModel.selectArtist(artist) },
                                onPlaylistClick = { playlist -> homeViewModel.selectPlaylist(playlist) },
                                onSeeAllPlaylists = { homeViewModel.viewAllPlaylists(true) },
                                onSeeAllArtists = { homeViewModel.viewAllArtists(true) },
                                onBackFromDetail = {
                                    if (homeState.selectedPlaylist != null) {
                                        homeViewModel.selectPlaylist(null)
                                    } else if (homeState.selectedArtist != null) {
                                        homeViewModel.selectArtist(null)
                                    } else if (homeState.isViewingAllPlaylists) {
                                        homeViewModel.viewAllPlaylists(false)
                                    } else if (homeState.isViewingAllArtists) {
                                        homeViewModel.viewAllArtists(false)
                                    }
                                },
                                onBackFromCatalog = { homeViewModel.viewAllPlaylists(false) },
                                onBackFromArtistsCatalog = { homeViewModel.viewAllArtists(false) },
                                onRefreshQuickPicks = { homeViewModel.refreshQuickPicks() },
                                onTrackLongClick = openTrackMenu,
                                 onPlayTrack = onPlayTrack,
                                 onPlayTrackWithOrigin = onPlayTrackWithOrigin,
                                 onPlayTrackWithContext = onPlayTrackWithContext,
                                onToggleLike = { track, liked ->
                                    libraryViewModel.toggleLike(track, liked) { isLiked ->
                                        if (isLiked) sonaraHaptics.performConfirm() else sonaraHaptics.performTick()
                                    }
                                },
                                isLiked = { id -> libraryState.likedSongs.any { it.id == id } },
                                isDownloaded = { id -> libraryState.downloads.any { it.id == id } }
                            )
                        }
                        NavigationDestination.Search -> {
                            SearchScreen(
                                contentPadding = effectivePadding,
                                state = searchState,
                                query = searchQuery,
                                onQueryChange = { searchViewModel.onQueryChange(it) },
                                onQuerySubmit = { searchViewModel.onQuerySubmit(it) },
                                onSuggestionSelected = { searchViewModel.onSuggestionSelected(it) },
                                onSelectMode = { searchViewModel.selectMode(it) },
                                onPlayTrack = onPlayTrack,
                                onPlayVideo = onOpenVideo,
                                onPlayVideoWithContext = onOpenVideoWithContext,
                                 onPlayTrackWithOrigin = onPlayTrackWithOrigin,
                                 onPlayTrackWithContext = onPlayTrackWithContext,
                                onToggleLike = { track, liked ->
                                    libraryViewModel.toggleLike(track, liked) { isLiked ->
                                        if (isLiked) sonaraHaptics.performConfirm() else sonaraHaptics.performTick()
                                    }
                                },
                                isLiked = { id -> libraryState.likedSongs.any { it.id == id } },
                                onDeleteHistoryEntry = { searchViewModel.deleteHistoryEntry(it) },
                                onClearHistory = { searchViewModel.clearSearchHistory() },
                                onTrackLongClick = openTrackMenu
                            )
                        }
                        NavigationDestination.Library -> {
                            LibraryScreen(
                                contentPadding = effectivePadding,
                                state = libraryState,
                                onSelectTab = { libraryViewModel.selectTab(it) },
                                onTrackLongClick = openTrackMenu,
                                onPlayTrack = onPlayTrack,
                                 onPlayTrackWithOrigin = onPlayTrackWithOrigin,
                                 onPlayTrackWithContext = onPlayTrackWithContext,
                                onToggleLike = { track, liked ->
                                    libraryViewModel.toggleLike(track, liked) { isLiked ->
                                        if (isLiked) sonaraHaptics.performConfirm() else sonaraHaptics.performTick()
                                    }
                                },
                                onRemoveDownload = { trackId -> libraryViewModel.removeDownload(trackId) }
                            )
                        }
                        NavigationDestination.Playlists -> {
                            // Playlist list ↔ detail is depth, owned INTERNALLY by this feature.
                            // contentKey = { it != null } makes the transition fire only on the
                            // presence/absence of a selection (the frozen "keyed on selectedPlaylist
                            // != null"), not on switching between two playlists. The target state is
                            // the playlist itself (not a Boolean) so the EXITING detail keeps
                            // rendering its own playlist during depth-back instead of dereferencing a
                            // now-null selection. Arriving from Library the selection is already set,
                            // so this first-composes straight to detail with NO internal transition —
                            // leaving the single shell depth-forward as the only visible motion.
                            AnimatedContent(
                                targetState = playlistState.selectedPlaylist,
                                contentKey = { it != null },
                                transitionSpec = {
                                    if (targetState != null) SonaraMotion.depthForward(reduceMotion)
                                    else SonaraMotion.depthBack(reduceMotion)
                                },
                                label = "PlaylistListDetailTransition",
                                modifier = Modifier.fillMaxSize()
                            ) { selected ->
                                if (importState.step !is ImportStep.Idle && importViewModel != null) {
                                    ImportScreen(
                                        viewModel = importViewModel,
                                        modifier = Modifier.padding(effectivePadding),
                                        onNavigateToPlaylist = { playlistId ->
                                            playlistViewModel.selectPlaylistById(playlistId)
                                        },
                                        onDismiss = {
                                            importViewModel.cancelImport()
                                        }
                                    )
                                } else if (selected != null) {
                                    UserPlaylistDetailScreen(
                                        playlist = selected,
                                        isReorderMode = playlistState.isReorderMode,
                                        reorderedTracks = playlistState.reorderedTracks,
                                        contentPadding = effectivePadding,
                                        onBack = { playlistViewModel.selectPlaylist(null) },
                                        onTrackLongClick = { track, queue ->
                                            openTrackMenu(track, PlaybackOrigin.PLAYLIST, queue)
                                        },
                                         onPlayTrack = { track ->
                                              onPlayTrackWithOrigin(track, PlaybackOrigin.PLAYLIST)
                                          },
                                         onPlayTrackWithContext = { track, contextQueue ->
                                              onPlayTrackWithContext(track, PlaybackOrigin.PLAYLIST, contextQueue)
                                          },
                                        onToggleLike = { track, liked ->
                                            libraryViewModel.toggleLike(track, liked) { isLiked ->
                                                if (isLiked) sonaraHaptics.performConfirm() else sonaraHaptics.performTick()
                                            }
                                        },
                                        isLiked = { id -> libraryState.likedSongs.any { it.id == id } },
                                        onStartReorder = { playlistViewModel.startReorderMode() },
                                        onMoveTrack = { from, to ->
                                            sonaraHaptics.performTick()
                                            playlistViewModel.moveTrackInReorder(from, to)
                                        },
                                        onCommitReorder = { playlistViewModel.commitReorder() },
                                        onCancelReorder = { playlistViewModel.cancelReorder() },
                                        onRename = { playlistViewModel.requestRename(it) },
                                        onDelete = { playlistViewModel.requestDelete(it) },
                                        onRequestRemoveTrack = { track ->
                                            playlistViewModel.requestRemoveTrack(selected.id, track)
                                        },
                                        onChangeCover = { id, uri -> playlistViewModel.setCustomCover(id, uri) },
                                        onRemoveCover = { id -> playlistViewModel.removeCustomCover(id) },
                                        isCoverUpdating = playlistState.isCoverUpdating
                                    )
                                } else {
                                    PlaylistsScreen(
                                        state = playlistState,
                                        contentPadding = effectivePadding,
                                        onSelectPlaylist = { playlistViewModel.selectPlaylist(it) },
                                        onCreatePlaylist = { playlistViewModel.openCreateDialog() },
                                        onRenamePlaylist = { playlistViewModel.requestRename(it) },
                                        onDeletePlaylist = { playlistViewModel.requestDelete(it) },
                                        onImportPlaylist = { importViewModel?.startImport() }
                                    )
                                }
                            }
                        }
                        NavigationDestination.Profile -> {
                            ProfileScreen(
                                state = profileState, contentPadding = effectivePadding, listState = profileListState,
                                onSaveName = { profileViewModel?.saveName(it) },
                                onChoosePicture = onChooseProfilePicture,
                                onRemovePicture = { profileViewModel?.removePicture() },
                                onRetry = { profileViewModel?.retry(it) },
                                onDismissEditError = { profileViewModel?.dismissEditError() },
                                onOpenSettings = onOpenSettings,
                                onOpenLibrary = {
                                    libraryViewModel.selectTab(it)
                                    onNavigate(NavigationDestination.Library)
                                }
                            )
                        }
                        NavigationDestination.Settings -> {
                            SettingsScreen(
                                modifier = Modifier.padding(effectivePadding),
                                state = settingsState,
                                onToggleCategory = { settingsViewModel.toggleCategory(it) },
                                onOpenDialog = { settingsViewModel.openDialog(it) },
                                onDismissDialog = { settingsViewModel.dismissDialog() },
                                onSetThemeMode = { settingsViewModel.setThemeMode(it) },
                                onSetSelectedPalette = { settingsViewModel.setSelectedPalette(it) },
                                onSetAppLanguage = { settingsViewModel.setAppLanguage(it) },
                                onSetShowRomanized = { settingsViewModel.setShowRomanized(it) },
                                onSetRestorePlaybackSession = { settingsViewModel.setRestorePlaybackSession(it) },
                                onSetDefaultSearchMode = { settingsViewModel.setDefaultSearchMode(it) },
                                onSetReduceMotion = { settingsViewModel.setReduceMotion(it) },
                                onSetHapticFeedbackEnabled = { settingsViewModel.setHapticFeedbackEnabled(it) },
                                onSetEqualizerEnabled = { settingsViewModel.setEqualizerEnabled(it) },
                                onSetEqualizerBandGain = { index, gain -> settingsViewModel.setEqualizerBandGain(index, gain) },
                                onResetEqualizerGains = { settingsViewModel.resetEqualizerGains() },
                                onSetStopMusicOnTaskClear = { settingsViewModel.setStopMusicOnTaskClear(it) },
                                onRefreshBatteryOptimizationStatus = { settingsViewModel.refreshBatteryOptimizationStatus() },
                                onSetStreamingQuality = { settingsViewModel.setStreamingQuality(it) },
                                onSetDownloadQuality = { settingsViewModel.setDownloadQuality(it) },
                                onSetDownloadFileFormat = { settingsViewModel.setDownloadFileFormat(it) },
                                 onSetDownloadOverWifiOnly = { settingsViewModel.setDownloadOverWifiOnly(it) },
                                 onSetDefaultVideoQuality = { settingsViewModel.setDefaultVideoQuality(it) },
                                onClearAllDownloads = { settingsViewModel.clearAllDownloads() },
                                onClearImageCache = { settingsViewModel.clearImageCache() },
                                onClearPlaybackHistory = { settingsViewModel.clearPlaybackHistory() },
                                onResetSettings = { settingsViewModel.resetSettings() },
                                onClearFeedbackMessage = { settingsViewModel.clearFeedbackMessage() }
                            )
                        }
                    }
                    } // AnimatedContent(SonaraShellNavTransition)
                }
            }
        }
    }
}
