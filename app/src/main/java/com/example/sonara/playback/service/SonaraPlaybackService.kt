package com.example.sonara.playback.service

import com.example.sonara.domain.model.SelectedAudioStream
import com.example.sonara.playback.client.toBundle
import com.example.sonara.playback.client.playbackUriHash

import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionError
import com.example.sonara.MainActivity
import com.example.sonara.R
import com.example.sonara.SonaraApp
import com.example.sonara.core.notification.NotificationChannels
import com.example.sonara.data.stream.StreamResolverImpl
import com.example.sonara.domain.model.AudioQuality
import com.example.sonara.domain.model.PlaybackOrigin
import com.example.sonara.domain.model.Track
import com.example.sonara.domain.model.UserPreferences
import com.example.sonara.domain.repository.SettingsRepository
import com.example.sonara.playback.client.ResolvedStreamMetadataRegistry
import com.example.sonara.domain.model.soundcloud.SoundcloudSourceIdentity
import com.example.sonara.domain.ports.StreamResolverPort
import com.example.sonara.playback.client.MediaControllerClient
import com.example.sonara.playback.checkpoint.PlaybackHistoryCoordinator
import com.example.sonara.playback.client.MediaControllerState
import com.example.sonara.playback.controller.NextTrackDecision
import com.example.sonara.playback.controller.PlaybackController
import com.example.sonara.playback.controller.PlaybackQueueEngine
import com.example.sonara.playback.controller.PreviousTrackDecision
import com.example.sonara.playback.controller.QueueManager
import com.example.sonara.playback.controller.TransitionManager
import com.example.sonara.playback.player.EqualizerManager
import com.example.sonara.playback.player.ExoPlayerHolder
import com.example.sonara.playback.player.datasource.RefreshingDataSource
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import com.example.sonara.playback.player.cache.NextTrackPrefetcher
import com.example.sonara.playback.player.cache.SonaraMediaCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import androidx.media3.common.PlaybackException
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Authoritative Android Foreground Service owning ExoPlayer and MediaSession.
 * Implements Phase 4B-1 Playback Architecture.
 *
 * Phase 1 additions:
 *
 * [stopMusicOnTaskClear]:
 *   When this preference is ON, [onTaskRemoved] unconditionally stops the service.
 *   When OFF (default), the existing behaviour applies:
 *     - stop only if player is idle / has no items
 *     - continue if actually playing (user gets background music)
 *
 * [equalizerEnabled / equalizerBandGains]:
 *   [EqualizerManager] is attached to the ExoPlayer audio session in [onCreate].
 *   It is released in [onDestroy] before ExoPlayer.release().
 *   Preferences are observed reactively and applied to the live EQ.
 *   If the device does not support hardware EQ, [EqualizerManager.isSupported]
 *   is false and all operations are no-ops — playback is unaffected.
 */
class SonaraPlaybackService() : MediaSessionService() {

    /** Injectable Android boundaries allow JVM tests to execute the actual service transition path. */
    internal data class QueuePlaybackDependencies(
        val player: Player,
        val queue: PlaybackQueueEngine,
        val resolver: StreamResolverPort,
        val scope: CoroutineScope,
        val ioDispatcher: CoroutineDispatcher,
        val transitionManager: TransitionManager,
        val publishError: (SessionError) -> Unit,
        val settingsRepository: SettingsRepository? = null
    )

    private var queuePlaybackDependencies: QueuePlaybackDependencies? = null

    internal constructor(dependencies: QueuePlaybackDependencies) : this() {
        queuePlaybackDependencies = dependencies
        if (dependencies.settingsRepository != null) {
            observePreferences()
        }
    }

    private fun queuePlayer(): Player? = queuePlaybackDependencies?.player ?: exoPlayerHolder?.player
    private fun playbackQueue(): PlaybackQueueEngine? =
        queuePlaybackDependencies?.queue ?: (application as? SonaraApp)?.container?.playbackQueueEngine
    private val settingsRepo: SettingsRepository?
        get() = queuePlaybackDependencies?.settingsRepository
            ?: runCatching { (application as? SonaraApp)?.container?.settingsRepository }.getOrNull()

    companion object {
        private const val TAG = "SonaraPlaybackService"
        const val ACTION_TOGGLE_FAVORITE = "app.sonara.music.ACTION_TOGGLE_FAVORITE"
        const val ACTION_OPEN_EXPANDED_PLAYER = "app.sonara.music.ACTION_OPEN_EXPANDED_PLAYER"
        const val EXTRA_OPEN_EXPANDED_PLAYER = "app.sonara.music.EXTRA_OPEN_EXPANDED_PLAYER"
        private const val ARTWORK_BOUND_PX = 512
        private const val PRELOAD_DEBOUNCE_MS = 1500L

        /** Called on the player thread: SoundCloud must resolve when the queue advances. */
        internal fun deferSoundcloudPreload(player: Player, nextTrackId: String): Boolean {
            if (!SoundcloudSourceIdentity.isSoundcloudTrackId(nextTrackId)) return false
            val firstPendingIndex = (player.currentMediaItemIndex + 1).coerceAtLeast(0)
            if (firstPendingIndex < player.mediaItemCount) {
                player.removeMediaItems(firstPendingIndex, player.mediaItemCount)
            }
            return true
        }

        /**
         * Pure controller classification helpers used for authorization decisions
         * in both onConnect() and onCustomCommand().
         */
        internal fun isInternalController(
            controllerPackageName: String,
            controllerUid: Int,
            expectedPackageName: String,
            expectedUid: Int
        ): Boolean {
            return controllerPackageName == expectedPackageName && controllerUid == expectedUid
        }

        internal fun isTrustedPlatformController(
            isNotificationController: Boolean,
            isTrusted: Boolean,
            controllerUid: Int,
            controllerPackageName: String
        ): Boolean {
            if (isNotificationController) return true
            if (isTrusted) return true
            if (controllerUid == android.os.Process.SYSTEM_UID) return true
            if (controllerPackageName == "com.android.systemui" &&
                (isTrusted || controllerUid == android.os.Process.SYSTEM_UID)) {
                return true
            }
            return false
        }

        internal fun isExtractedVideoMediaItem(
            mediaItem: androidx.media3.common.MediaItem?
        ): Boolean {
            val mediaKind = com.example.sonara.playback.client.MediaControllerClient.EXTRA_MEDIA_KIND
            return isExtractedVideoMarker(
                tag = mediaItem?.localConfiguration?.tag,
                metadataMediaKind = mediaItem?.mediaMetadata?.extras?.getString(mediaKind),
                requestMediaKind = mediaItem?.requestMetadata?.extras?.getString(mediaKind)
            )
        }

        internal fun isExtractedVideoMarker(
            tag: Any?,
            metadataMediaKind: String?,
            requestMediaKind: String?
        ): Boolean {
            val extractedKind = com.example.sonara.playback.client.MediaControllerClient.MEDIA_KIND_EXTRACTED_VIDEO
            return tag == extractedKind ||
                metadataMediaKind == extractedKind ||
                requestMediaKind == extractedKind
        }

        internal fun shouldAdvanceQueueOnEnded(
            isExtractedVideo: Boolean,
            hasCurrentMediaItem: Boolean = true,
            mediaItemCount: Int = 1,
            playWhenReady: Boolean = true
        ): Boolean =
            !isExtractedVideo && hasCurrentMediaItem && mediaItemCount > 0 && playWhenReady

        internal fun shouldRecordAutoTransitionHistory(
            reason: Int,
            isExtractedVideo: Boolean
        ): Boolean =
            reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && !isExtractedVideo

        internal fun shouldHandleNativeTrackTransition(isExtractedVideo: Boolean): Boolean =
            !isExtractedVideo

        internal fun shouldSuppressPlaybackCommand(isIFrameVideoActive: Boolean): Boolean =
            isIFrameVideoActive

        internal fun resolvePlayerCommandRequestResult(
            playerCommand: Int,
            isIFrameVideoActive: Boolean,
            defaultResultSupplier: () -> Int
        ): Int {
            if (isIFrameVideoActive) {
                when (playerCommand) {
                    Player.COMMAND_PLAY_PAUSE,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> {
                        return androidx.media3.session.SessionResult.RESULT_INFO_SKIPPED
                    }
                }
            }
            return when (playerCommand) {
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> {
                    androidx.media3.session.SessionResult.RESULT_SUCCESS
                }
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> {
                    androidx.media3.session.SessionResult.RESULT_SUCCESS
                }
                else -> defaultResultSupplier()
            }
        }

        internal fun resolveActiveFavoriteTrack(
            isVideoActive: Boolean,
            currentVideoTrack: Track?,
            currentMediaItem: androidx.media3.common.MediaItem?,
            audioCurrentTrack: Track?
        ): Track? {
            return if (isVideoActive) {
                if (currentVideoTrack != null && (currentMediaItem == null || currentVideoTrack.id == currentMediaItem.mediaId)) {
                    currentVideoTrack
                } else if (currentMediaItem != null && currentMediaItem.mediaId.isNotBlank()) {
                    currentVideoTrack ?: Track(
                        id = currentMediaItem.mediaId,
                        title = currentMediaItem.mediaMetadata.title?.toString() ?: "",
                        artist = currentMediaItem.mediaMetadata.artist?.toString() ?: "",
                        album = currentMediaItem.mediaMetadata.albumTitle?.toString() ?: "",
                        artworkUrl = currentMediaItem.mediaMetadata.artworkUri?.toString()
                    )
                } else {
                    null
                }
            } else {
                audioCurrentTrack
            }
        }

        internal fun resolveTransitionTrack(
            isExtracted: Boolean,
            mediaItem: androidx.media3.common.MediaItem,
            currentVideoTrack: Track?
        ): Track? {
            if (!isExtracted) return null
            return currentVideoTrack?.takeIf { it.id == mediaItem.mediaId }
                ?: Track(
                    id = mediaItem.mediaId,
                    title = mediaItem.mediaMetadata.title?.toString() ?: "",
                    artist = mediaItem.mediaMetadata.artist?.toString() ?: "",
                    album = mediaItem.mediaMetadata.albumTitle?.toString() ?: "",
                    artworkUrl = mediaItem.mediaMetadata.artworkUri?.toString()
                )
        }

        @Volatile
        var instancePrefetcher: NextTrackPrefetcher? = null
            private set
    }

    private var exoPlayerHolder: ExoPlayerHolder? = null
    private var forwardingPlayer: SonaraForwardingPlayer? = null
    private var mediaSession: MediaSession? = null
    private var playbackController: PlaybackController? = null
    private var equalizerManager: EqualizerManager? = null
    private var nextTrackPrefetcher: NextTrackPrefetcher? = null

    /** Thread-safe transition manager coordinating playback generations across service and viewmodel. */
    private val transitionManager: TransitionManager by lazy {
        queuePlaybackDependencies?.transitionManager
            ?: (application as? SonaraApp)?.container?.transitionManager ?: TransitionManager()
    }
    private var activePlaybackJob: kotlinx.coroutines.Job? = null

    /** Bounded in-memory software bitmap cache for IPC MediaMetadata delivery. */
    private val artworkCache = LruCache<String, ByteArray>(10)
    private var artworkLoadJob: kotlinx.coroutines.Job? = null
    private var likedObserverJob: kotlinx.coroutines.Job? = null
    private var isCurrentTrackLiked: Boolean = false

    /** Coroutine scope for preference observation within this service's lifecycle. */
    private val ownedServiceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val serviceScope: CoroutineScope get() = queuePlaybackDependencies?.scope ?: ownedServiceScope

    /**
     * Cached value of the stopMusicOnTaskClear preference.
     * Updated reactively via [observePreferences].
     */
    @Volatile
    private var stopMusicOnTaskClear: Boolean = false

    @Volatile
    internal var activeStreamingQuality: AudioQuality = AudioQuality.AUTO

    internal val qualitySwitchGeneration = AtomicLong(0L)

    @Volatile
    internal var pendingQualitySwitch: PendingQualitySwitch? = null

    internal val retiredQualitySwitches = ConcurrentLinkedDeque<RetiredQualitySwitch>()

    @Volatile
    private var lastHandledError: PlaybackException? = null

    /**
     * Authoritative ExoPlayer state snapshots published for [playbackHistoryCoordinator].
     *
     * Immutable snapshots are published (rather than letting the coordinator read the live
     * player) so it can never observe a half-updated player and never needs the main thread.
     */
    private val historyPlaybackState = MutableStateFlow(MediaControllerState())

    /** The SOLE production playback-history writer. Owned and lifecycled by this service. */
    private var playbackHistoryCoordinator: PlaybackHistoryCoordinator? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "SonaraPlaybackService onCreate")

        val streamResolver = (application as? SonaraApp)?.container?.streamResolver ?: StreamResolverImpl()
        val refreshingFactory = RefreshingDataSource.Factory(this, streamResolver)

        val cache = SonaraMediaCache.getCache(this)
        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(refreshingFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .setEventListener(object : CacheDataSource.EventListener {
                override fun onCachedBytesRead(cacheSizeBytes: Long, cachedBytesRead: Long) {
                    Log.d("SonaraMediaCache", "CACHE_HIT: cachedBytesRead=$cachedBytesRead totalCacheSize=$cacheSizeBytes t=${System.currentTimeMillis()}")
                }
                override fun onCacheIgnored(reason: Int) {
                    Log.d("SonaraMediaCache", "CACHE_IGNORED: reason=$reason t=${System.currentTimeMillis()}")
                }
            })

        val boundHttpFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
            .setUserAgent(com.example.sonara.data.remote.extractor.NewPipeDownloader.DEFAULT_BROWSER_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
        val boundCacheFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setCacheKeyFactory(com.example.sonara.playback.player.cache.SelectedStreamCache.keyFactory)
            .setUpstreamDataSourceFactory(boundHttpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val audioDataSourceFactory = com.example.sonara.playback.player.cache.SelectedStreamCache.factory(
            cacheDataSourceFactory, boundCacheFactory, streamResolver
        )
        val defaultDataSourceFactory = DefaultDataSource.Factory(this, audioDataSourceFactory)
        val playerHolder = ExoPlayerHolder(this, defaultDataSourceFactory)
        exoPlayerHolder = playerHolder

        // Stage 3 — SOLE authoritative history writer.
        // The coordinator is owned by this service (not the Activity) so it keeps measuring
        // listening sessions while the UI is gone — background, locked screen, auto-advance —
        // and it is driven by the real ExoPlayer state published in
        // publishHistoryPlaybackState(). No other production component writes playback_history.
        (application as? SonaraApp)?.container?.let { container ->
            val coordinator = PlaybackHistoryCoordinator(
                playbackState = historyPlaybackState,
                historyRepository = container.historyRepository,
                settingsRepository = container.settingsRepository,
                // Phase 2B: provenance comes from the queue engine, which owns the queue
                // context. Resolved lazily per qualifying track and fails closed to
                // LEGACY_UNKNOWN when the engine is unavailable or has moved on.
                originFor = { trackId ->
                    container.playbackQueueEngine
                        ?.originFor(trackId)
                        ?: PlaybackOrigin.LEGACY_UNKNOWN
                },
                onSessionClosed = { trackId, sessionId ->
                    container.playerCheckpointEngine.clearPersistedSessionIdentity(
                        trackId = trackId,
                        expectedSessionId = sessionId
                    )
                }
            )
            playbackHistoryCoordinator = coordinator
            container.playerCheckpointEngine.setSessionIdProvider(coordinator::sessionIdFor)
            coordinator.start()
        }

        val prefetcher = NextTrackPrefetcher(
            cacheDataSourceFactory = audioDataSourceFactory,
            coroutineScope = serviceScope
        )
        nextTrackPrefetcher = prefetcher
        instancePrefetcher = prefetcher

        val routeCoordinator = (application as? SonaraApp)?.container?.playbackRouteCoordinator

        val forwardingPlayer = SonaraForwardingPlayer(
            player = playerHolder.player,
            queueEngineProvider = { (application as? SonaraApp)?.container?.playbackQueueEngine },
            isIFrameVideoActive = { routeCoordinator?.isIFrameVideoActive == true },
            onSeekToNext = { advanceToNext() },
            onSeekToPrevious = { advanceToPrevious() },
            routeCoordinator = routeCoordinator
        )
        this.forwardingPlayer = forwardingPlayer

        // Wire PlaybackRouteCoordinator route changes to invalidate available commands
        routeCoordinator?.let { rc ->
            rc.onRouteChanged = {
                serviceScope.launch(Dispatchers.Main) {
                    forwardingPlayer.invalidateAvailableCommands()
                }
            }
        }

        // Wire PlaybackQueueEngine queue changes to invalidate commands and update preloaded next track
        (application as? SonaraApp)?.container?.playbackQueueEngine?.let { qe ->
            qe.onQueueChanged = {
                serviceScope.launch(Dispatchers.Main) {
                    forwardingPlayer.invalidateAvailableCommands()
                    preloadNextTrackAhead()
                }
            }
        }

        // Auto-advance & transition listener for instant gapless transitions and lookahead buffering
        val playerListener = createPlayerListener()
        playerHolder.player.addListener(playerListener)

        (playerHolder.player as? androidx.media3.exoplayer.ExoPlayer)?.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onPlayerError(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                error: PlaybackException
            ) {
                val producingTrackId = try {
                    if (!eventTime.timeline.isEmpty && eventTime.windowIndex >= 0 && eventTime.windowIndex < eventTime.timeline.windowCount) {
                        val window = androidx.media3.common.Timeline.Window()
                        eventTime.timeline.getWindow(eventTime.windowIndex, window).mediaItem?.mediaId
                    } else null
                } catch (_: Exception) {
                    null
                }
                dispatchPlaybackError(producingTrackId = producingTrackId, error = error)
            }
        })

        // ─── Equalizer setup ──────────────────────────────────────────────────
        // Bind hardware EQ to ExoPlayer's audio session.
        // audioSessionId is valid immediately after ExoPlayer construction.
        val sessionId = playerHolder.player.audioSessionId
        if (sessionId != 0) {
            equalizerManager = EqualizerManager(sessionId).also {
                if (!it.isSupported) {
                    Log.i(TAG, "Hardware equalizer not available on this device — EQ will be a no-op")
                }
            }
        } else {
            Log.w(TAG, "ExoPlayer returned audioSessionId=0 — equalizer cannot be attached")
        }

        val queueManager = QueueManager(emptyList())
        val controller = PlaybackController(
            player = playerHolder.player,
            queueManager = queueManager,
            transitionManager = transitionManager,
            streamResolverPort = streamResolver
        )
        playbackController = controller

        val sessionCallback = object : MediaSession.Callback {
            @OptIn(UnstableApi::class)
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val isInternal = isInternalController(controller)
                val isTrustedPlatform = isTrustedPlatformController(session, controller)

                val sessionCommandsBuilder = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                if (isInternal) {
                    sessionCommandsBuilder.add(
                        androidx.media3.session.SessionCommand(
                            com.example.sonara.playback.client.MediaControllerClient.ACTION_SET_AUDIO_DEVICE,
                            android.os.Bundle.EMPTY
                        )
                    )
                    sessionCommandsBuilder.add(
                        androidx.media3.session.SessionCommand(ACTION_TOGGLE_FAVORITE, android.os.Bundle.EMPTY)
                    )
                } else if (isTrustedPlatform) {
                    sessionCommandsBuilder.add(
                        androidx.media3.session.SessionCommand(ACTION_TOGGLE_FAVORITE, android.os.Bundle.EMPTY)
                    )
                }
                val sessionCommands = sessionCommandsBuilder.build()

                val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()

                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(playerCommands)
                    .build()
            }

            @Suppress("DEPRECATION")
            override fun onPlayerCommandRequest(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                playerCommand: Int
            ): Int {
                val isIFrameActive = (application as? SonaraApp)?.container?.playbackRouteCoordinator?.isIFrameVideoActive == true
                return resolvePlayerCommandRequestResult(
                    playerCommand = playerCommand,
                    isIFrameVideoActive = isIFrameActive,
                    defaultResultSupplier = { super.onPlayerCommandRequest(session, controller, playerCommand) }
                )
            }

            @OptIn(UnstableApi::class)
            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: androidx.media3.session.SessionCommand,
                args: android.os.Bundle
            ): com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.SessionResult> {
                val isInternal = isInternalController(controller)
                val isTrustedPlatform = isTrustedPlatformController(session, controller)

                if (customCommand.customAction == com.example.sonara.playback.client.MediaControllerClient.ACTION_SET_AUDIO_DEVICE) {
                    if (!isInternal) {
                        Log.w(TAG, "Unauthorized ACTION_SET_AUDIO_DEVICE rejected from UID ${controller.uid}")
                        return com.google.common.util.concurrent.Futures.immediateFuture(
                            androidx.media3.session.SessionResult(SessionError.ERROR_PERMISSION_DENIED)
                        )
                    }
                    val deviceId = args.getInt(com.example.sonara.playback.client.MediaControllerClient.EXTRA_DEVICE_ID, 0)
                    val audioManager = getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
                    val targetDevice = if (deviceId > 0 && audioManager != null) {
                        audioManager.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).find { it.id == deviceId }
                    } else {
                        null
                    }
                    exoPlayerHolder?.player?.setPreferredAudioDevice(targetDevice)
                    Log.i(TAG, "Applied setPreferredAudioDevice: id=$deviceId, name=${targetDevice?.productName}")
                    return com.google.common.util.concurrent.Futures.immediateFuture(
                        androidx.media3.session.SessionResult(androidx.media3.session.SessionResult.RESULT_SUCCESS)
                    )
                }
                if (customCommand.customAction == ACTION_TOGGLE_FAVORITE) {
                    if (!isInternal && !isTrustedPlatform) {
                        Log.w(TAG, "Unauthorized ACTION_TOGGLE_FAVORITE rejected from UID ${controller.uid}")
                        return com.google.common.util.concurrent.Futures.immediateFuture(
                            androidx.media3.session.SessionResult(SessionError.ERROR_PERMISSION_DENIED)
                        )
                    }
                    val container = (application as? SonaraApp)?.container
                    val routeCoordinator = container?.playbackRouteCoordinator
                    val isVideoActive = isExtractedVideoMediaItem(exoPlayerHolder?.player?.currentMediaItem) ||
                        (routeCoordinator?.isVideoActive == true && routeCoordinator.isIFrameVideoActive != true)

                    val targetTrack: Track? = resolveActiveFavoriteTrack(
                        isVideoActive = isVideoActive,
                        currentVideoTrack = routeCoordinator?.currentVideoTrack(),
                        currentMediaItem = exoPlayerHolder?.player?.currentMediaItem,
                        audioCurrentTrack = container?.playbackQueueEngine?.currentTrack
                    )

                    if (targetTrack != null && targetTrack.id.isNotBlank() && container != null) {
                        serviceScope.launch(Dispatchers.IO) {
                            try {
                                val currentlyLiked = container.libraryRepository.isLiked(targetTrack.id).firstOrNull() ?: false
                                container.libraryRepository.setLiked(targetTrack, !currentlyLiked)
                                Log.i(TAG, "Toggled favorite for [${if (isVideoActive) "video" else "audio"}] ${targetTrack.title}: was $currentlyLiked -> now ${!currentlyLiked}")
                            } catch (e: Exception) {
                                Log.w(TAG, "Failed to toggle favorite: ${e.message}")
                            }
                        }
                        return com.google.common.util.concurrent.Futures.immediateFuture(
                            androidx.media3.session.SessionResult(androidx.media3.session.SessionResult.RESULT_SUCCESS)
                        )
                    }
                    return com.google.common.util.concurrent.Futures.immediateFuture(
                        androidx.media3.session.SessionResult(SessionError.ERROR_INVALID_STATE)
                    )
                }
                return com.google.common.util.concurrent.Futures.immediateFuture(
                    androidx.media3.session.SessionResult(SessionError.ERROR_NOT_SUPPORTED)
                )
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<androidx.media3.common.MediaItem>
            ): com.google.common.util.concurrent.ListenableFuture<MutableList<androidx.media3.common.MediaItem>> {
                val requestGen = mediaItems.firstOrNull()?.let { item ->
                    item.requestMetadata.extras?.getLong(
                        com.example.sonara.playback.client.MediaControllerClient.EXTRA_REQUEST_GENERATION, 0L
                    ) ?: item.mediaMetadata.extras?.getLong(
                        com.example.sonara.playback.client.MediaControllerClient.EXTRA_REQUEST_GENERATION, 0L
                    )
                } ?: 0L

                if (requestGen > 0L) {
                    if (requestGen < transitionManager.currentGeneration()) {
                        Log.w(TAG, "onAddMediaItems: Stale request generation $requestGen < ${transitionManager.currentGeneration()}, rejecting MediaItem")
                        return com.google.common.util.concurrent.Futures.immediateFailedFuture(
                            java.util.concurrent.CancellationException("Stale request generation $requestGen < ${transitionManager.currentGeneration()}")
                        )
                    }
                    transitionManager.updateIfGreater(requestGen)
                } else {
                    transitionManager.nextGeneration()
                }

                // Invalidate in-flight service-level async playback resolutions when new items arrive from controller
                activePlaybackJob?.cancel()
                if (updatedMediaItemsContainExtractedVideo(mediaItems)) {
                    preloadJob?.cancel()
                    nextTrackPrefetcher?.cancelActivePrefetch("extracted_video_request")
                }

                // The stream URI is always set in requestMetadata.mediaUri by MediaControllerClient
                // before sending the MediaItem to the session. No local fallback is needed.
                val updatedMediaItems = mediaItems.map { item ->
                    val builder = item.buildUpon()
                    if (item.localConfiguration == null) {
                        val uri = item.requestMetadata.mediaUri
                        if (uri != null) {
                            builder.setUri(uri)
                        }
                    }
                    val itemMimeType = item.localConfiguration?.mimeType
                        ?: item.requestMetadata.extras?.getString(com.example.sonara.playback.client.MediaControllerClient.EXTRA_MIME_TYPE)
                        ?: item.mediaMetadata.extras?.getString(com.example.sonara.playback.client.MediaControllerClient.EXTRA_MIME_TYPE)
                    if (itemMimeType != null) {
                        builder.setMimeType(itemMimeType)
                    }
                    val artworkUrl = item.mediaMetadata.artworkUri?.toString()
                    val cachedBytes = artworkUrl?.let { artworkCache.get(it) }
                    if (cachedBytes != null && cachedBytes.isNotEmpty()) {
                        val updatedMetadata = item.mediaMetadata.buildUpon()
                            .setArtworkData(cachedBytes, androidx.media3.common.MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                            .build()
                        builder.setMediaMetadata(updatedMetadata)
                    }
                    builder.build()
                }.toMutableList()
                return com.google.common.util.concurrent.Futures.immediateFuture(updatedMediaItems)
            }
        }

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_EXPANDED_PLAYER
            putExtra(EXTRA_OPEN_EXPANDED_PLAYER, true)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val session = MediaSession.Builder(this, forwardingPlayer)
            .setCallback(sessionCallback)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
        mediaSession = session

        updateMediaButtons(false)

        // ─── Bind Media3 to Sonara's frozen playback channel & small icon ─────
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(NotificationChannels.CHANNEL_PLAYBACK)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_stat_sonara)
        setMediaNotificationProvider(notificationProvider)

        // ─── Observe user preferences reactively ──────────────────────────────
        observePreferences()
    }

    /**
     * Observe the settings repository for EQ, task-clear, and streaming quality preferences.
     * Applied immediately on first emission and on every subsequent change.
     */
    private fun observePreferences() {
        val settingsRepository = settingsRepo ?: run {
            Log.w(TAG, "SettingsRepository not available — using defaults for EQ / task-clear / streaming quality")
            return
        }

        settingsRepository.getUserPreferences()
            .map { it.stopMusicOnTaskClear }
            .distinctUntilChanged()
            .onEach { enabled ->
                stopMusicOnTaskClear = enabled
                Log.d(TAG, "stopMusicOnTaskClear = $enabled")
            }
            .launchIn(serviceScope)

        settingsRepository.getUserPreferences()
            .map { Triple(it.equalizerEnabled, it.equalizerBandGains, Unit) }
            .distinctUntilChanged()
            .onEach { (enabled, bandGains, _) ->
                applyEqualizerPreferences(enabled, bandGains)
            }
            .launchIn(serviceScope)

        settingsRepository.getUserPreferences()
            .map { it.streamingQuality }
            .distinctUntilChanged()
            .onEach { quality ->
                handleLiveStreamingQualityChange(quality)
            }
            .launchIn(serviceScope)
    }

    /**
     * Apply equalizer preferences to the active [EqualizerManager].
     * Safe to call multiple times — idempotent for the same values.
     */
    private fun applyEqualizerPreferences(enabled: Boolean, bandGains: List<Int>) {
        val eq = equalizerManager ?: return
        if (!eq.isSupported) return
        eq.applyBandGains(bandGains)
        eq.setEnabled(enabled)
        Log.d(TAG, "Equalizer applied: enabled=$enabled, gains=$bandGains")
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    internal fun isInternalController(controller: MediaSession.ControllerInfo): Boolean {
        return isInternalController(
            controllerPackageName = controller.packageName,
            controllerUid = controller.uid,
            expectedPackageName = packageName,
            expectedUid = android.os.Process.myUid()
        )
    }

    @OptIn(UnstableApi::class)
    internal fun isTrustedPlatformController(
        session: MediaSession,
        controller: MediaSession.ControllerInfo
    ): Boolean {
        val isNotifCtrl = try {
            session.isMediaNotificationController(controller)
        } catch (_: Throwable) {
            false
        }
        return isTrustedPlatformController(
            isNotificationController = isNotifCtrl,
            isTrusted = controller.isTrusted,
            controllerUid = controller.uid,
            controllerPackageName = controller.packageName
        )
    }

    /**
     * Called when the user removes Sonara from the Recents list.
     *
     * [stopMusicOnTaskClear] = true  → unconditionally stop the service.
     * [stopMusicOnTaskClear] = false → original behaviour:
     *   stop only if player is idle; continue if actively playing (background music).
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (stopMusicOnTaskClear) {
            Log.i(TAG, "onTaskRemoved: stopMusicOnTaskClear=true — stopping playback")
            exoPlayerHolder?.player?.stop()
            stopSelf()
            return
        }
        // Original behaviour: stop only when idle
        val player = exoPlayerHolder?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.hasExtra("EXTRA_PREFETCH_ENABLED") == true) {
            val enabled = intent.getBooleanExtra("EXTRA_PREFETCH_ENABLED", true)
            nextTrackPrefetcher?.isEnabled = enabled
            Log.i(TAG, "onStartCommand: updated prefetcher isEnabled=$enabled")
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onDestroy() {
        Log.i(TAG, "SonaraPlaybackService onDestroy")
        // This is a lifecycle stop, not a genuine session close. Detach the provider first so
        // an Activity-scoped checkpoint engine retains the persisted id while the service is
        // being recreated instead of interpreting the stopped coordinator as a new session.
        (application as? SonaraApp)?.container?.playerCheckpointEngine?.setSessionIdProvider(null)
        (application as? SonaraApp)?.container?.playbackRouteCoordinator?.onRouteChanged = null
        playbackHistoryCoordinator?.stop()
        playbackHistoryCoordinator = null
        nextTrackPrefetcher?.cancelActivePrefetch("service_destroyed")
        instancePrefetcher = null
        likedObserverJob?.cancel()
        artworkLoadJob?.cancel()
        preloadJob?.cancel()
        activePlaybackJob?.cancel()
        artworkCache.evictAll()
        serviceScope.cancel()

        // Release EQ before ExoPlayer to avoid attaching to a dead session
        equalizerManager?.release()
        equalizerManager = null

        playbackController?.release()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        exoPlayerHolder = null
        forwardingPlayer = null
        super.onDestroy()
    }

    /**
     * Publishes an immutable snapshot of the authoritative ExoPlayer state to
     * [historyPlaybackState] for [playbackHistoryCoordinator].
     *
     * Called from the player listener on media-item transition, playback-state change and
     * play/pause change — the three signals the session state machine needs. Safe to call
     * repeatedly: identical snapshots are conflated by the StateFlow.
     */
    private fun publishHistoryPlaybackState() {
        val player = exoPlayerHolder?.player ?: return
        val currentMediaItem = player.currentMediaItem
        historyPlaybackState.value = MediaControllerState(
            isConnected = true,
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
            currentMediaItem = currentMediaItem.takeUnless { isExtractedVideoMediaItem(it) },
            currentPositionMs = player.currentPosition.coerceAtLeast(0L),
            // coerceAtLeast also normalises C.TIME_UNSET (a large negative) to 0.
            durationMs = player.duration.coerceAtLeast(0L),
            playbackState = player.playbackState,
            errorMessage = null
        )
    }

    internal fun advanceToNext() {
        val qe = playbackQueue() ?: return
        val currentTrackId = queuePlayer()?.currentMediaItem?.mediaId
        val decision = qe.advance(fromTrackId = currentTrackId)
        val gen = transitionManager.nextGeneration()
        activePlaybackJob?.cancel()
        Log.i(TAG, "advanceToNext [gen=$gen]: currentTrackId=$currentTrackId, decision=$decision t=${System.currentTimeMillis()}")

        when (decision) {
            is NextTrackDecision.PlayTrack -> {
                queuePlayer()?.pause()
                playTrackInternal(decision.track, gen)
            }
            is NextTrackDecision.ReplayCurrent -> {
                queuePlayer()?.seekTo(0L)
                queuePlayer()?.play()
            }
            is NextTrackDecision.NeedRecommendations -> {
                queuePlayer()?.pause()
                fetchRecommendationsAndAdvance(decision.seedTrackId, gen)
            }
            is NextTrackDecision.StopPlayback -> {
                queuePlayer()?.pause()
            }
        }
    }

    private fun fetchRecommendationsAndAdvance(seedTrackId: String, generation: Long) {
        val discoveryRepo = (application as? SonaraApp)?.container?.discoveryRepository ?: return
        val qe = (application as? SonaraApp)?.container?.playbackQueueEngine ?: return
        activePlaybackJob?.cancel()
        activePlaybackJob = serviceScope.launch(Dispatchers.IO) {
            try {
                discoveryRepo.getRelatedTracks(seedTrackId).onSuccess { candidates ->
                    if (!transitionManager.isAuthoritative(generation) || !isActive) {
                        Log.d(TAG, "Dropping stale recommendation result [gen=$generation]")
                        return@onSuccess
                    }
                    qe.ingestRecommendations(candidates)
                    val nextDecision = qe.advance()
                    if (nextDecision is NextTrackDecision.PlayTrack) {
                        playTrackInternal(nextDecision.track, generation)
                    } else {
                        Log.i(TAG, "No valid candidates after recommendation fetch -> stopping")
                        withContext(Dispatchers.Main) {
                            exoPlayerHolder?.player?.pause()
                        }
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Recommendation fetch failed: ${err.message}")
                    if (transitionManager.isAuthoritative(generation)) {
                        withContext(Dispatchers.Main) {
                            exoPlayerHolder?.player?.pause()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching recommendations: ${e.message}")
            }
        }
    }

    internal fun advanceToPrevious() {
        val player = queuePlayer() ?: return
        val qe = playbackQueue() ?: return
        val currentPos = player.currentPosition
        val decision = qe.previous(currentPos)
        val gen = transitionManager.nextGeneration()
        activePlaybackJob?.cancel()
        Log.i(TAG, "advanceToPrevious [gen=$gen]: currentPos=$currentPos, decision=$decision")

        when (decision) {
            is PreviousTrackDecision.SeekToStart,
            is PreviousTrackDecision.None -> {
                player.seekTo(0L)
            }
            is PreviousTrackDecision.PlayTrack -> {
                // Match the ViewModel fallback path: stop the old item before resolving the
                // previous stream. The preloaded next-track path is handled separately and remains
                // gapless.
                player.pause()
                playTrackInternal(decision.track, gen)
            }
        }
    }

    private fun playTrackInternal(
        track: Track,
        generation: Long = transitionManager.currentGeneration()
    ) {
        val container = (application as? SonaraApp)?.container
        val downloadRepo = container?.downloadRepository
        val settingsRepo = container?.settingsRepository
        val retainedTrackId = queuePlayer()?.currentMediaItem?.mediaId

        activePlaybackJob?.cancel()
        preloadJob?.cancel()
        nextTrackPrefetcher?.cancelActivePrefetch("play_track_internal")
        activePlaybackJob = serviceScope.launch(queuePlaybackDependencies?.ioDispatcher ?: Dispatchers.IO) {
            // 1. Check local download
            val localFilePath = if (SoundcloudSourceIdentity.isSoundcloudTrackId(track.id)) null
                else downloadRepo?.getDownloadedFileUri(track.id)
            if (localFilePath != null && localFilePath.isNotBlank()) {
                if (!transitionManager.isAuthoritative(generation) || !isActive) {
                    Log.d(TAG, "Dropping stale offline playback commit for ${track.title} [gen=$generation]")
                    return@launch
                }
                Log.i(TAG, "playTrackInternal: Playing offline downloaded track ${track.title}")
                val downloadInfo = downloadRepo?.getDownload(track.id)
                val dlTier = downloadInfo?.quality?.name
                val dlNominal = if (downloadInfo?.quality == AudioQuality.VERY_HIGH) 320 else 160
                withContext(Dispatchers.Main) {
                    if (transitionManager.isAuthoritative(generation)) {
                        setPlayerMediaItem(
                            track = track,
                            streamUrl = "file://$localFilePath",
                            qualityTier = dlTier,
                            provider = "offline",
                            nominalBitrateKbps = dlNominal
                        )
                    }
                }
                return@launch
            }

            // 2. Resolve remote stream
            val quality = activeStreamingQuality
            val durationSec = if (track.durationMs > 0) (track.durationMs / 1000).toInt() else 0
            val streamResolver = queuePlaybackDependencies?.resolver ?: container?.streamResolver ?: StreamResolverImpl()
            var streamResult = streamResolver.resolveStream(
                trackId = track.id,
                quality = quality,
                title = track.title,
                artist = track.artist,
                durationSeconds = durationSec
            )

            // If resolution with preferred quality failed and track is not SoundCloud, negotiate fallback to AUTO baseline
            if (streamResult.isFailure && quality != AudioQuality.AUTO && !SoundcloudSourceIdentity.isSoundcloudTrackId(track.id)) {
                Log.i(TAG, "Stream resolution with quality $quality failed for ${track.title}, negotiating fallback to AUTO baseline")
                streamResult = streamResolver.resolveStream(
                    trackId = track.id,
                    quality = AudioQuality.AUTO,
                    title = track.title,
                    artist = track.artist,
                    durationSeconds = durationSec
                )
            }

            if (!transitionManager.isAuthoritative(generation) || !isActive) {
                Log.d(TAG, "Dropping stale stream resolution for ${track.title} [gen=$generation]")
                return@launch
            }

            streamResult.onSuccess { streamInfo ->
                if (!transitionManager.isAuthoritative(generation) || !isActive) {
                    Log.d(TAG, "Dropping stale stream commit for ${track.title} [gen=$generation]")
                    return@onSuccess
                }
                withContext(Dispatchers.Main) {
                    if (transitionManager.isAuthoritative(generation)) {
                        val mimeType = streamInfo.format.takeIf { it == MimeTypes.APPLICATION_M3U8 }
                        setPlayerMediaItem(
                            track = track,
                            streamUrl = streamInfo.streamUrl,
                            mimeType = mimeType,
                            qualityTier = streamInfo.qualityTier,
                            provider = streamInfo.provider,
                            nominalBitrateKbps = streamInfo.bitrateKbps,
                            selectedStream = streamInfo.selectedStream
                        )
                    }
                }
            }.onFailure { error ->
                Log.e(TAG, "playTrackInternal stream resolution failed for ${track.title}: ${error.message}")
                withContext(Dispatchers.Main) {
                    if (!transitionManager.isAuthoritative(generation)) return@withContext
                    val player = queuePlayer() ?: return@withContext
                    val qe = playbackQueue() ?: return@withContext
                    if (qe.currentTrack?.id != track.id || player.currentMediaItem?.mediaId != retainedTrackId) {
                        return@withContext
                    }
                    player.pause()
                    val reconciled = retainedTrackId == null ||
                        qe.recoverFailedTransition(track.id, retainedTrackId)
                    if (!reconciled) {
                        Log.w(TAG, "Failed selection no longer has a retained queue entry [gen=$generation]")
                    }
                    publishHistoryPlaybackState()
                    val extras = android.os.Bundle().apply {
                        putLong(MediaControllerClient.EXTRA_REQUEST_GENERATION, generation)
                        putString(MediaControllerClient.EXTRA_RETAINED_TRACK_ID, retainedTrackId)
                    }
                    val defaultMsg = if (SoundcloudSourceIdentity.isSoundcloudTrackId(track.id)) {
                        "SoundCloud availability could not be verified"
                    } else {
                        "Stream resolution failed"
                    }
                    val failure = SessionError(
                        SessionError.ERROR_UNKNOWN,
                        "Could not play ${track.title}: ${error.message ?: defaultMsg}. " +
                            if (reconciled) "Use Next or choose another track." else "Choose another track to continue.",
                        extras
                    )
                    val injected = queuePlaybackDependencies
                    if (injected != null) injected.publishError(failure) else mediaSession?.sendError(failure)
                }
            }
        }
    }

    private fun updateMediaButtons(isLiked: Boolean) {
        val session = mediaSession ?: return
        val favButton = androidx.media3.session.CommandButton.Builder()
            .setSessionCommand(androidx.media3.session.SessionCommand(ACTION_TOGGLE_FAVORITE, android.os.Bundle.EMPTY))
            .setDisplayName(getString(if (isLiked) R.string.control_unfavorite else R.string.control_favorite))
            .setIconResId(if (isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart)
            .setEnabled(true)
            .build()

        val mediaButtons = listOf(
            androidx.media3.session.CommandButton.Builder()
                .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS)
                .setDisplayName(getString(R.string.control_previous))
                .setEnabled(true)
                .build(),
            androidx.media3.session.CommandButton.Builder()
                .setPlayerCommand(Player.COMMAND_PLAY_PAUSE)
                .setDisplayName(getString(R.string.control_play_pause))
                .setEnabled(true)
                .build(),
            androidx.media3.session.CommandButton.Builder()
                .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT)
                .setDisplayName(getString(R.string.control_next))
                .setEnabled(true)
                .build(),
            favButton
        )
        session.setMediaButtonPreferences(mediaButtons)
    }

    private fun observeLikedState(track: Track?) {
        likedObserverJob?.cancel()
        if (track == null || track.id.isBlank()) {
            isCurrentTrackLiked = false
            updateMediaButtons(false)
            return
        }
        val libraryRepo = (application as? SonaraApp)?.container?.libraryRepository ?: run {
            updateMediaButtons(false)
            return
        }
        likedObserverJob = libraryRepo.isLiked(track.id)
            .distinctUntilChanged()
            .onEach { liked ->
                isCurrentTrackLiked = liked
                updateMediaButtons(liked)
            }
            .launchIn(serviceScope)
    }

    private fun handleArtworkForMediaItem(mediaItem: androidx.media3.common.MediaItem) {
        artworkLoadJob?.cancel()
        val mediaId = mediaItem.mediaId
        val qe = (application as? SonaraApp)?.container?.playbackQueueEngine
        val track = if (qe?.currentTrack?.id == mediaId) qe.currentTrack else null
        val artworkUrl = mediaItem.mediaMetadata.artworkUri?.toString() ?: track?.artworkUrl

        if (artworkUrl.isNullOrBlank()) {
            forwardingPlayer?.setArtworkDataForMediaId(mediaId, null)
            return
        }

        val cached = artworkCache.get(artworkUrl)
        if (cached != null && cached.isNotEmpty()) {
            forwardingPlayer?.setArtworkDataForMediaId(mediaId, cached)
            return
        }

        val existingData = mediaItem.mediaMetadata.artworkData
        if (existingData != null && existingData.isNotEmpty()) {
            artworkCache.put(artworkUrl, existingData)
            forwardingPlayer?.setArtworkDataForMediaId(mediaId, existingData)
            return
        }

        // Reset artwork for new track until fresh bytes arrive
        forwardingPlayer?.setArtworkDataForMediaId(mediaId, null)

        artworkLoadJob = serviceScope.launch(Dispatchers.IO) {
            val bytes = loadArtworkBytes(artworkUrl)
            if (bytes != null && isActive) {
                withContext(Dispatchers.Main) {
                    val currentId = exoPlayerHolder?.player?.currentMediaItem?.mediaId
                    if (currentId == mediaId) {
                        forwardingPlayer?.setArtworkDataForMediaId(mediaId, bytes)
                    }
                }
            }
        }
    }

    private suspend fun fetchBitmapBytes(url: String): ByteArray? {
        return try {
            val request = ImageRequest.Builder(this@SonaraPlaybackService)
                .data(url)
                .allowHardware(false)
                .size(ARTWORK_BOUND_PX, ARTWORK_BOUND_PX)
                .build()
            val result = imageLoader.execute(request)
            val drawable = (result as? SuccessResult)?.drawable ?: return null
            val bitmap = (drawable as? BitmapDrawable)?.bitmap
                ?: drawable.toBitmap()
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
            val bytes = stream.toByteArray()
            if (bytes.isNotEmpty()) bytes else null
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch bitmap bytes for $url: ${e.message}")
            null
        }
    }

    private suspend fun loadArtworkBytes(url: String?): ByteArray? = withContext(Dispatchers.IO) {
        if (url.isNullOrBlank()) return@withContext null
        val cached = artworkCache.get(url)
        if (cached != null) return@withContext cached

        val bytes = fetchBitmapBytes(url)
            ?: if (url.contains("maxresdefault.jpg")) {
                fetchBitmapBytes(url.replace("maxresdefault.jpg", "hqdefault.jpg"))
            } else {
                null
            }

        if (bytes != null && bytes.isNotEmpty()) {
            artworkCache.put(url, bytes)
        }
        bytes
    }

    private fun buildMediaItem(
        track: Track,
        streamUrl: String,
        artworkBytes: ByteArray? = null,
        mimeType: String? = null,
        qualityTier: String? = null,
        provider: String? = null,
        nominalBitrateKbps: Int? = null,
        selectedStream: SelectedAudioStream? = null
    ): androidx.media3.common.MediaItem {
        val metadataBuilder = androidx.media3.common.MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)

        val bytes = artworkBytes ?: track.artworkUrl?.let { artworkCache.get(it) }
        if (bytes != null && bytes.isNotEmpty()) {
            metadataBuilder.setArtworkData(bytes, androidx.media3.common.MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }

        track.artworkUrl?.let {
            try {
                metadataBuilder.setArtworkUri(android.net.Uri.parse(it))
            } catch (_: Exception) {}
        }

        val requestExtras = android.os.Bundle().apply {
            if (streamUrl.isNotBlank()) {
                putString(com.example.sonara.playback.client.MediaControllerClient.EXTRA_PLAYBACK_URI_HASH, playbackUriHash(streamUrl))
            }
            selectedStream?.let {
                putBundle(com.example.sonara.playback.client.MediaControllerClient.EXTRA_SELECTED_STREAM, it.toBundle())
            }
            if (mimeType != null) {
                putString(com.example.sonara.playback.client.MediaControllerClient.EXTRA_MIME_TYPE, mimeType)
            }
            if (qualityTier != null) {
                putString(com.example.sonara.playback.client.MediaControllerClient.EXTRA_QUALITY_TIER, qualityTier)
            }
            if (provider != null) {
                putString(com.example.sonara.playback.client.MediaControllerClient.EXTRA_PROVIDER, provider)
            }
            if (nominalBitrateKbps != null && nominalBitrateKbps > 0) {
                putInt(com.example.sonara.playback.client.MediaControllerClient.EXTRA_NOMINAL_BITRATE, nominalBitrateKbps)
            }
        }
        metadataBuilder.setExtras(requestExtras)

        com.example.sonara.playback.client.ResolvedStreamMetadataRegistry.register(
            mediaId = track.id,
            qualityTier = qualityTier,
            provider = provider,
            nominalBitrateKbps = nominalBitrateKbps,
            selectedStream = selectedStream,
            streamUrl = streamUrl
        )

        return androidx.media3.common.MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(streamUrl)
            .apply {
                if (mimeType != null) {
                    setMimeType(mimeType)
                }
            }
            // Authoritative trackId carrier → propagates to DataSpec.key for 403/410 recovery.
            .setCustomCacheKey(track.id)
            .setRequestMetadata(
                androidx.media3.common.MediaItem.RequestMetadata.Builder()
                    .setMediaUri(android.net.Uri.parse(streamUrl))
                    .setExtras(requestExtras)
                    .build()
            )
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun setPlayerMediaItem(
        track: Track,
        streamUrl: String,
        mimeType: String? = null,
        qualityTier: String? = null,
        provider: String? = null,
        nominalBitrateKbps: Int? = null,
        selectedStream: SelectedAudioStream? = null
    ) {
        retireActiveQualitySwitch()
        lastHandledError = null
        val player = queuePlayer() ?: return
        val cachedBytes = track.artworkUrl?.let { artworkCache.get(it) }
        val mediaItem = buildMediaItem(
            track = track,
            streamUrl = streamUrl,
            artworkBytes = cachedBytes,
            mimeType = mimeType,
            qualityTier = qualityTier,
            provider = provider,
            nominalBitrateKbps = nominalBitrateKbps,
            selectedStream = selectedStream
        )
        if (cachedBytes != null && cachedBytes.isNotEmpty()) {
            forwardingPlayer?.setArtworkDataForMediaId(track.id, cachedBytes)
        }
        player.setMediaItem(mediaItem)
        player.prepare()
        player.play()
        observeLikedState(track)
        preloadNextTrackAhead()

        if (cachedBytes == null) {
            handleArtworkForMediaItem(mediaItem)
        }
    }

    internal fun handleTrackTransition(newTrackId: String, reason: Int) {
        nextTrackPrefetcher?.cancelActivePrefetch("track_transition")
        val player = queuePlayer() ?: return
        if (!shouldHandleNativeTrackTransition(isExtractedVideoMediaItem(player.currentMediaItem))) return
        val qe = playbackQueue() ?: return

        // Gate qe.advance() strictly to natural auto-advance or seek-in-playlist.
        // Explicit setMediaItem() transitions deliver reason = MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED (3),
        // where the queue has already been advanced/set by the initiator. Advancing here would desynchronize the queue.
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
            (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && player.currentMediaItemIndex > 0)) {
            if (qe.currentTrack?.id != newTrackId) {
                retireActiveQualitySwitch()
                qe.advance(fromTrackId = qe.currentTrack?.id)
            }
        } else if (qe.currentTrack?.id != newTrackId) {
            retireActiveQualitySwitch()
        }

        if (player.currentMediaItemIndex > 0) {
            player.removeMediaItem(0)
        }
        val currentTrack = if (qe.currentTrack?.id == newTrackId) {
            qe.currentTrack
        } else {
            qe.upcomingQueue.find { it.id == newTrackId } ?: qe.currentTrack
        }
        observeLikedState(currentTrack)
        preloadNextTrackAhead()
    }

    private var preloadJob: kotlinx.coroutines.Job? = null

    private fun preloadNextTrackAhead() {
        preloadJob?.cancel()
        val player = queuePlayer() ?: return
        val qe = playbackQueue() ?: return
        val container = (application as? SonaraApp)?.container ?: return
        val streamResolver = queuePlaybackDependencies?.resolver ?: container.streamResolver
        val downloadRepo = container.downloadRepository
        val discoveryRepo = container.discoveryRepository

        preloadJob = serviceScope.launch(queuePlaybackDependencies?.ioDispatcher ?: Dispatchers.IO) {
            try {
                delay(PRELOAD_DEBOUNCE_MS)
                var nextTrack = qe.upcomingQueue.firstOrNull() ?: qe.recommendationCache.firstOrNull()
                if (nextTrack == null && qe.currentTrack != null) {
                    val currentId = qe.currentTrack!!.id
                    if (currentId.isNotBlank()) {
                        discoveryRepo.getRelatedTracks(currentId).onSuccess { candidates ->
                            qe.ingestRecommendations(candidates)
                        }
                        nextTrack = qe.recommendationCache.firstOrNull()
                    }
                }
                if (nextTrack == null || nextTrack.id.isBlank()) return@launch

                // A SoundCloud timeline item could auto-play long after its metadata expired.
                // Leave it in the authoritative queue and use fresh resolution at transition time.
                var deferPreload = false
                var alreadyPreloaded = false
                withContext(Dispatchers.Main) {
                    deferPreload = deferSoundcloudPreload(player, nextTrack.id)
                    if (!deferPreload && player.mediaItemCount > 1) {
                        if (player.getMediaItemAt(1).mediaId == nextTrack.id) {
                            alreadyPreloaded = true
                        } else {
                            player.removeMediaItem(1)
                        }
                    }
                }
                if (deferPreload) return@launch
                if (alreadyPreloaded) {
                    Log.d(TAG, "preloadNextTrackAhead: Track ${nextTrack.id} is already preloaded at index 1")
                    return@launch
                }

                val artworkDeferred = async(Dispatchers.IO) {
                    loadArtworkBytes(nextTrack.artworkUrl)
                }

                var preloadedMimeType: String? = null
                var preloadedQualityTier: String? = null
                var preloadedProvider: String? = null
                var preloadedBitrateKbps: Int? = null
                var preloadedSelectedStream: SelectedAudioStream? = null
                val localFilePath = downloadRepo?.getDownloadedFileUri(nextTrack.id)
                val streamUrl = if (localFilePath != null && localFilePath.isNotBlank()) {
                    val dlInfo = downloadRepo?.getDownload(nextTrack.id)
                    preloadedQualityTier = dlInfo?.quality?.name
                    preloadedProvider = "offline"
                    preloadedBitrateKbps = if (dlInfo?.quality == AudioQuality.VERY_HIGH) 320 else 160
                    "file://$localFilePath"
                } else {
                    val quality = activeStreamingQuality
                    val durationSec = if (nextTrack.durationMs > 0) (nextTrack.durationMs / 1000).toInt() else 0
                    val streamInfo = streamResolver.resolveStream(
                        trackId = nextTrack.id,
                        quality = quality,
                        title = nextTrack.title,
                        artist = nextTrack.artist,
                        durationSeconds = durationSec
                    ).getOrNull()
                    preloadedMimeType = streamInfo?.format?.takeIf { it == MimeTypes.APPLICATION_M3U8 }
                    preloadedQualityTier = streamInfo?.qualityTier
                    preloadedProvider = streamInfo?.provider
                    preloadedBitrateKbps = streamInfo?.bitrateKbps
                    preloadedSelectedStream = streamInfo?.selectedStream
                    streamInfo?.streamUrl
                }

                val preloadedArtworkBytes = artworkDeferred.await()

                if (streamUrl != null && isActive) {
                    withContext(Dispatchers.Main) {
                        val p = queuePlayer() ?: return@withContext
                        if (p.mediaItemCount == 1 && qe.currentTrack?.id != nextTrack.id) {
                            p.addMediaItem(
                                buildMediaItem(
                                    track = nextTrack,
                                    streamUrl = streamUrl,
                                    artworkBytes = preloadedArtworkBytes,
                                    mimeType = preloadedMimeType,
                                    qualityTier = preloadedQualityTier,
                                    provider = preloadedProvider,
                                    nominalBitrateKbps = preloadedBitrateKbps,
                                    selectedStream = preloadedSelectedStream
                                )
                            )
                            Log.i(TAG, "Preloaded next track into ExoPlayer: ${nextTrack.title} t=${System.currentTimeMillis()}")
                            val gen = transitionManager.currentGeneration()
                            nextTrackPrefetcher?.prefetch(
                                trackId = nextTrack.id,
                                streamUrl = streamUrl,
                                generation = gen
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "preloadNextTrackAhead non-fatal: ${e.message}")
            }
        }
    }

    private fun updatedMediaItemsContainExtractedVideo(
        mediaItems: List<androidx.media3.common.MediaItem>
    ): Boolean = mediaItems.any { isExtractedVideoMediaItem(it) }

    internal fun createPlayerListener(): Player.Listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            val isExtracted = isExtractedVideoMediaItem(mediaItem)
            if (shouldRecordAutoTransitionHistory(reason, isExtracted)) {
                playbackHistoryCoordinator?.onAutoTransitionTo(mediaItem?.mediaId)
            }
            publishHistoryPlaybackState()
            if (mediaItem != null) {
                Log.i(TAG, "onMediaItemTransition: mediaId=${mediaItem.mediaId}, reason=$reason")
                handleArtworkForMediaItem(mediaItem)
                if (isExtracted) {
                    preloadJob?.cancel()
                    nextTrackPrefetcher?.cancelActivePrefetch("extracted_video_transition")
                    val container = (application as? SonaraApp)?.container
                    val videoTrack = resolveTransitionTrack(
                        isExtracted = true,
                        mediaItem = mediaItem,
                        currentVideoTrack = container?.playbackRouteCoordinator?.currentVideoTrack()
                    )
                    if (videoTrack != null) {
                        observeLikedState(videoTrack)
                    }
                } else {
                    handleTrackTransition(mediaItem.mediaId, reason)
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            publishHistoryPlaybackState()

            if (playbackState == Player.STATE_BUFFERING) {
                val pending = pendingQualitySwitch
                if (pending != null &&
                    pending.generation == qualitySwitchGeneration.get() &&
                    pending.capturedTrackGen == transitionManager.currentGeneration()
                ) {
                    pending.hasEnteredBuffering = true
                }
            } else if (playbackState == Player.STATE_READY) {
                val pending = pendingQualitySwitch
                if (pending != null &&
                    pending.generation == qualitySwitchGeneration.get() &&
                    pending.capturedTrackGen == transitionManager.currentGeneration() &&
                    pending.hasEnteredBuffering
                ) {
                    val currentItem = queuePlayer()?.currentMediaItem
                    if (currentItem?.mediaId == pending.targetTrackId) {
                        val activeUri = currentItem.localConfiguration?.uri ?: currentItem.requestMetadata.mediaUri
                        val activeUriHash = activeUri?.toString()?.let(::playbackUriHash)
                            ?: currentItem.mediaMetadata.extras?.getString(MediaControllerClient.EXTRA_PLAYBACK_URI_HASH)
                            ?: ResolvedStreamMetadataRegistry.get(currentItem.mediaId)?.playbackUriHash

                        if (activeUriHash != null && activeUriHash == pending.targetUriHash) {
                            val activeIdentity = currentItem.mediaMetadata.extras
                                ?.getBundle(MediaControllerClient.EXTRA_SELECTED_STREAM)
                                ?.getString("identity")
                            val identityMatches = pending.targetStreamIdentity == null || activeIdentity == pending.targetStreamIdentity

                            if (identityMatches) {
                                Log.i(TAG, "Live streaming quality switch to ${pending.targetQuality} COMMITTED at STATE_READY (hash=${pending.targetUriHash})")
                                activeStreamingQuality = pending.targetQuality
                                pendingQualitySwitch = null
                            }
                        }
                    }
                }
            }

            val player = queuePlayer()
            val currentMediaItem = player?.currentMediaItem
            if (playbackState == Player.STATE_ENDED) {
                retireActiveQualitySwitch()
                if (shouldAdvanceQueueOnEnded(
                        isExtractedVideo = isExtractedVideoMediaItem(currentMediaItem),
                        hasCurrentMediaItem = currentMediaItem != null,
                        mediaItemCount = player?.mediaItemCount ?: 0,
                        playWhenReady = player?.playWhenReady == true
                    )
                ) {
                    Log.i(TAG, "ExoPlayer reached STATE_ENDED -> advanceToNext()")
                    advanceToNext()
                } else {
                    Log.d(
                        TAG,
                        "Ignoring STATE_ENDED without an active playing native item: " +
                            "hasItem=${currentMediaItem != null}, count=${player?.mediaItemCount ?: 0}, " +
                            "playWhenReady=${player?.playWhenReady == true}"
                    )
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            dispatchPlaybackError(producingTrackId = null, error = error)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            publishHistoryPlaybackState()
        }
    }

    internal fun handleLiveStreamingQualityChange(newQuality: AudioQuality) {
        Log.i(TAG, "Live streaming quality preference updated: $newQuality (previous: $activeStreamingQuality)")
        val previousQuality = activeStreamingQuality
        activeStreamingQuality = newQuality

        invalidatePreloadedNextTrack()

        val player = queuePlayer() ?: return
        val currentItem = player.currentMediaItem ?: return
        val qe = playbackQueue() ?: return
        val currentTrack = qe.currentTrack ?: return

        if (isExtractedVideoMediaItem(currentItem)) return
        val container = (application as? SonaraApp)?.container
        val downloadRepo = container?.downloadRepository

        if (previousQuality == newQuality && pendingQualitySwitch == null) {
            return
        }

        val thisGen = qualitySwitchGeneration.incrementAndGet()
        val capturedTrackGen = transitionManager.currentGeneration()
        val streamResolver = queuePlaybackDependencies?.resolver ?: container?.streamResolver ?: StreamResolverImpl()

        serviceScope.launch(queuePlaybackDependencies?.ioDispatcher ?: Dispatchers.IO) {
            val localFilePath = downloadRepo?.getDownloadedFileUri(currentTrack.id)
            if (localFilePath != null && localFilePath.isNotBlank()) {
                Log.d(TAG, "Current track is offline download, keeping local stream: ${currentTrack.id}")
                return@launch
            }

            val durationSec = if (currentTrack.durationMs > 0) (currentTrack.durationMs / 1000).toInt() else 0
            val resolveResult = streamResolver.resolveStream(
                trackId = currentTrack.id,
                quality = newQuality,
                title = currentTrack.title,
                artist = currentTrack.artist,
                durationSeconds = durationSec
            )

            withContext(Dispatchers.Main) {
                if (qualitySwitchGeneration.get() != thisGen) {
                    Log.d(TAG, "Dropping stale quality switch resolution [gen=$thisGen, current=${qualitySwitchGeneration.get()}]")
                    return@withContext
                }
                if (transitionManager.currentGeneration() != capturedTrackGen) {
                    Log.d(TAG, "Dropping quality switch resolution due to track transition [captured=$capturedTrackGen, current=${transitionManager.currentGeneration()}]")
                    return@withContext
                }
                val activePlayer = queuePlayer() ?: return@withContext
                val activeItem = activePlayer.currentMediaItem
                val activeQueue = playbackQueue()
                if (activeItem == null || activeItem.mediaId != currentTrack.id || activeQueue?.currentTrack?.id != currentTrack.id) {
                    Log.d(TAG, "Dropping quality switch resolution: active track changed")
                    return@withContext
                }

                resolveResult.onSuccess { newStreamInfo ->
                    if (qualitySwitchGeneration.get() != thisGen || transitionManager.currentGeneration() != capturedTrackGen) {
                        return@onSuccess
                    }
                    val livePlayer = queuePlayer() ?: return@onSuccess
                    val rollbackItem = livePlayer.currentMediaItem ?: return@onSuccess
                    val livePos = livePlayer.currentPosition
                    val livePlayWhenReady = livePlayer.playWhenReady

                    val targetHash = playbackUriHash(newStreamInfo.streamUrl)
                    val rollbackUrl = rollbackItem.localConfiguration?.uri?.toString()
                        ?: rollbackItem.requestMetadata.mediaUri?.toString()
                        ?: ResolvedStreamMetadataRegistry.get(currentTrack.id)?.streamUrl
                        ?: ""
                    val rollbackMeta = ResolvedStreamMetadataRegistry.get(currentTrack.id)

                    val pending = PendingQualitySwitch(
                        generation = thisGen,
                        capturedTrackGen = capturedTrackGen,
                        targetTrackId = currentTrack.id,
                        targetQuality = newQuality,
                        targetUriHash = targetHash,
                        targetStreamIdentity = newStreamInfo.selectedStream?.identity,
                        rollbackMediaItem = rollbackItem,
                        rollbackStreamUrl = rollbackUrl,
                        rollbackPositionMs = livePos,
                        rollbackPlayWhenReady = livePlayWhenReady,
                        rollbackMetadata = rollbackMeta,
                        hasEnteredBuffering = false
                    )
                    pendingQualitySwitch = pending

                    val mimeType = newStreamInfo.format.takeIf { it == MimeTypes.APPLICATION_M3U8 }
                    val cachedBytes = currentTrack.artworkUrl?.let { artworkCache.get(it) }
                    val replacementItem = buildMediaItem(
                        track = currentTrack,
                        streamUrl = newStreamInfo.streamUrl,
                        artworkBytes = cachedBytes,
                        mimeType = mimeType,
                        qualityTier = newStreamInfo.qualityTier,
                        provider = newStreamInfo.provider,
                        nominalBitrateKbps = newStreamInfo.bitrateKbps,
                        selectedStream = newStreamInfo.selectedStream
                    )

                    livePlayer.setMediaItem(replacementItem, livePos)
                    livePlayer.prepare()
                    livePlayer.playWhenReady = livePlayWhenReady
                }.onFailure { error ->
                    Log.e(TAG, "Failed to resolve stream for live quality switch: ${error.message}")
                }
            }
        }
    }

    internal fun invalidatePreloadedNextTrack() {
        preloadJob?.cancel()
        nextTrackPrefetcher?.cancelActivePrefetch("quality_switch")
        val player = queuePlayer() ?: return
        if (player.mediaItemCount > 1) {
            player.removeMediaItem(1)
            Log.d(TAG, "Removed preloaded item at index 1 due to quality switch")
        }
        preloadNextTrackAhead()
    }

    internal fun retireActiveQualitySwitch() {
        val pending = pendingQualitySwitch ?: return
        pendingQualitySwitch = null

        val retired = RetiredQualitySwitch(
            trackId = pending.targetTrackId,
            capturedTrackGen = pending.capturedTrackGen,
            qualityGen = pending.generation,
            targetUriHash = pending.targetUriHash,
            retiredAtMs = System.currentTimeMillis()
        )
        retiredQualitySwitches.addLast(retired)

        val now = System.currentTimeMillis()
        while (retiredQualitySwitches.size > 4) {
            retiredQualitySwitches.pollFirst()
        }
        val iterator = retiredQualitySwitches.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.retiredAtMs > 5000L) {
                iterator.remove()
            }
        }
    }

    internal fun dispatchPlaybackError(producingTrackId: String?, error: PlaybackException) {
        if (lastHandledError === error) {
            return
        }
        lastHandledError = error

        val activeTrackId = playbackQueue()?.currentTrack?.id ?: queuePlayer()?.currentMediaItem?.mediaId
        val activeTrackGen = transitionManager.currentGeneration()
        val activeQualityGen = qualitySwitchGeneration.get()
        val currentPending = pendingQualitySwitch

        if (currentPending != null) {
            // Guard 1: Superseded quality switch
            if (currentPending.generation < activeQualityGen) {
                Log.d(TAG, "Discarding error from older superseded quality switch gen ${currentPending.generation}")
                if (pendingQualitySwitch?.generation == currentPending.generation) {
                    pendingQualitySwitch = null
                }
                return
            }

            // Guard 2: Track transition occurred
            if (currentPending.capturedTrackGen != activeTrackGen || currentPending.targetTrackId != activeTrackId) {
                retireActiveQualitySwitch()
                val now = System.currentTimeMillis()
                val isObsoleteRetiredError = producingTrackId != null &&
                    producingTrackId != activeTrackId &&
                    retiredQualitySwitches.any { retired ->
                        retired.trackId == producingTrackId &&
                            retired.capturedTrackGen < activeTrackGen &&
                            (now - retired.retiredAtMs < 5000L)
                    }
                if (isObsoleteRetiredError) {
                    Log.d(TAG, "Discarding obsolete quality-switch error for previous track ${currentPending.targetTrackId}")
                    return
                }
                handleGeneralPlaybackError(error)
                return
            }

            // Guard 3: Active replacement stream check
            val activePlayer = queuePlayer()
            val activeMediaItem = activePlayer?.currentMediaItem
            val activeUri = activeMediaItem?.localConfiguration?.uri ?: activeMediaItem?.requestMetadata?.mediaUri
            val activeUriHash = activeUri?.toString()?.let(::playbackUriHash)
                ?: activeMediaItem?.mediaMetadata?.extras?.getString(MediaControllerClient.EXTRA_PLAYBACK_URI_HASH)
                ?: ResolvedStreamMetadataRegistry.get(activeMediaItem?.mediaId)?.playbackUriHash

            if (activeUriHash != null && activeUriHash == currentPending.targetUriHash) {
                Log.w(TAG, "Active replacement stream failed for track $activeTrackId; executing rollback")
                pendingQualitySwitch = null
                executeRollback(currentPending)
                return
            } else {
                Log.w(TAG, "Active base-stream failed for track $activeTrackId; routing to general recovery")
                pendingQualitySwitch = null
                handleGeneralPlaybackError(error)
                return
            }
        }

        // When currentPending is null:
        val now = System.currentTimeMillis()
        val isObsoleteRetiredError = producingTrackId != null &&
            producingTrackId != activeTrackId &&
            retiredQualitySwitches.any { retired ->
                retired.trackId == producingTrackId &&
                    retired.capturedTrackGen < activeTrackGen &&
                    (now - retired.retiredAtMs < 5000L)
            }

        if (isObsoleteRetiredError) {
            Log.d(TAG, "Discarding delayed playback error from obsolete quality switch for track $producingTrackId [activeTrack=$activeTrackId]")
            return
        }

        handleGeneralPlaybackError(error)
    }

    internal fun handleGeneralPlaybackError(error: PlaybackException) {
        Log.e(TAG, "handleGeneralPlaybackError: errorCode=${error.errorCode}, message=${error.message}")
        val qe = playbackQueue()
        val activeTrack = qe?.currentTrack
        val extras = android.os.Bundle().apply {
            putLong(MediaControllerClient.EXTRA_REQUEST_GENERATION, transitionManager.currentGeneration())
            activeTrack?.id?.let { putString(MediaControllerClient.EXTRA_RETAINED_TRACK_ID, it) }
        }
        val sessionError = SessionError(
            SessionError.ERROR_UNKNOWN,
            "Playback error: ${error.message ?: "Unknown playback error"}",
            extras
        )
        val injected = queuePlaybackDependencies
        if (injected != null) {
            injected.publishError(sessionError)
        } else {
            mediaSession?.sendError(sessionError)
        }
    }

    internal fun executeRollback(pending: PendingQualitySwitch) {
        Log.w(TAG, "Executing rollback to previous stream for track ${pending.targetTrackId}")
        val player = queuePlayer() ?: return

        val currentTrack = playbackQueue()?.currentTrack
        if (currentTrack?.id != pending.targetTrackId || transitionManager.currentGeneration() != pending.capturedTrackGen) {
            Log.w(TAG, "Skipping rollback: track transition occurred")
            return
        }

        try {
            if (pending.rollbackMetadata != null && pending.rollbackStreamUrl.isNotBlank()) {
                ResolvedStreamMetadataRegistry.register(
                    mediaId = pending.targetTrackId,
                    qualityTier = pending.rollbackMetadata.qualityTier,
                    provider = pending.rollbackMetadata.provider,
                    nominalBitrateKbps = pending.rollbackMetadata.nominalBitrateKbps,
                    selectedStream = pending.rollbackMetadata.selectedStream,
                    streamUrl = pending.rollbackStreamUrl
                )
            }
            player.setMediaItem(pending.rollbackMediaItem, pending.rollbackPositionMs)
            player.prepare()
            player.playWhenReady = pending.rollbackPlayWhenReady
            Log.i(TAG, "Rollback executed successfully for ${pending.targetTrackId} at pos=${pending.rollbackPositionMs}")
        } catch (e: Exception) {
            Log.e(TAG, "Rollback execution failed: ${e.message}", e)
            val playbackException = PlaybackException(
                "Rollback failed: ${e.message}",
                e,
                PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK
            )
            handleGeneralPlaybackError(playbackException)
        }
    }
}
