package com.example.sonara.playback.service

import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.session.SessionError
import com.example.sonara.core.error.SonaraException
import com.example.sonara.data.remote.backend.SonaraBackendClient
import com.example.sonara.data.stream.StreamResolverImpl
import com.example.sonara.domain.model.AudioQuality
import com.example.sonara.domain.model.PlaybackOrigin
import com.example.sonara.domain.model.SelectedAudioStream
import com.example.sonara.domain.model.StreamInfo
import com.example.sonara.domain.model.Track
import com.example.sonara.domain.ports.StreamResolverPort
import com.example.sonara.domain.ports.YoutubeAudioExtractionPort
import com.example.sonara.playback.client.MediaControllerClient
import com.example.sonara.playback.client.PlaybackAudioFormat
import com.example.sonara.playback.client.ResolvedStreamMetadataRegistry
import com.example.sonara.playback.client.playbackUriHash
import com.example.sonara.playback.controller.PlaybackQueueEngine
import com.example.sonara.playback.controller.TransitionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackResilienceAndQualityIntegrityTest {

    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)

    private val trackA = Track("yt:trackA", "Track A", "Artist A", durationMs = 180_000)
    private val trackB = Track("yt:trackB", "Track B", "Artist B", durationMs = 210_000)
    private val scPreview = Track("sc:preview", "SoundCloud Preview Only", "SC Artist", durationMs = 30_000)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        ResolvedStreamMetadataRegistry.clear()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        ResolvedStreamMetadataRegistry.clear()
    }

    // =========================================================================
    // PRINCIPLE 1 — PLAYBACK RESILIENCE TESTS
    // =========================================================================

    @Test
    fun `preferred provider failure falls back to alternative provider`() = runBlocking {
        val mockBackend = object : SonaraBackendClient() {
            override suspend fun getStreamUrl(
                videoId: String,
                quality: AudioQuality,
                title: String,
                artist: String,
                durationSeconds: Int
            ): Result<StreamInfo> {
                return Result.failure(SonaraException.ProviderUnavailableException("JioSaavn server 503"))
            }
        }
        val mockExtractor = object : YoutubeAudioExtractionPort {
            override suspend fun extractAudioStream(videoId: String, quality: AudioQuality): Result<StreamInfo> {
                val identity = "e".repeat(64)
                return Result.success(
                    StreamInfo(
                        trackId = videoId,
                        streamUrl = "https://rr.googlevideo.com/videoplayback?id=$videoId&stream_identity=$identity",
                        expiresAt = Long.MAX_VALUE,
                        format = "audio/webm",
                        codec = "opus",
                        bitrateKbps = 160,
                        qualityTier = "STANDARD",
                        provider = "youtube",
                        selectedStream = SelectedAudioStream(identity, "251", "opus", "audio/webm", true, 160)
                    )
                )
            }
        }

        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream(trackA.id, AudioQuality.VERY_HIGH)
        assertTrue("Fallback to alternative provider succeeded", result.isSuccess)
        val stream = result.getOrThrow()
        assertEquals("STANDARD", stream.qualityTier)
        assertEquals("youtube", stream.provider)
        assertEquals(160, stream.bitrateKbps)
    }

    @Test
    fun `preferred provider timeout triggers alternative provider fallback`() = runBlocking {
        val mockBackend = object : SonaraBackendClient() {
            override suspend fun getStreamUrl(
                videoId: String,
                quality: AudioQuality,
                title: String,
                artist: String,
                durationSeconds: Int
            ): Result<StreamInfo> {
                return Result.failure(SonaraException.NetworkException("Read timed out after 6000ms"))
            }
        }
        val mockExtractor = object : YoutubeAudioExtractionPort {
            override suspend fun extractAudioStream(videoId: String, quality: AudioQuality): Result<StreamInfo> {
                return Result.success(
                    StreamInfo(
                        trackId = videoId,
                        streamUrl = "https://rr.googlevideo.com/videoplayback?id=$videoId",
                        expiresAt = Long.MAX_VALUE,
                        format = "audio/webm",
                        codec = "opus",
                        bitrateKbps = 160,
                        qualityTier = "STANDARD",
                        provider = "youtube"
                    )
                )
            }
        }

        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream(trackA.id, AudioQuality.VERY_HIGH)
        assertTrue(result.isSuccess)
        assertEquals("youtube", result.getOrThrow().provider)
    }

    @Test
    fun `when all eligible providers fail meaningful error is returned and queue does not wedge`() = scope.runTest {
        val resolver = object : StreamResolverPort {
            override suspend fun resolveStream(trackId: String, quality: AudioQuality): Result<StreamInfo> {
                if (trackId == trackB.id) {
                    return Result.failure(SonaraException.ProviderUnavailableException("Stream resolution failed across all providers: backend failed (Backend down), on-device extraction failed (YouTube extractor blocked)"))
                }
                return Result.success(StreamInfo(trackId, "https://stream/$trackId", expiresAt = Long.MAX_VALUE))
            }
            override fun clearCache() {}
        }

        val queue = PlaybackQueueEngine().apply { setContext(trackA, listOf(trackA, trackB), origin = PlaybackOrigin.PLAYLIST) }
        val timeline = Timeline(trackA)
        val errors = mutableListOf<SessionError>()
        val generations = TransitionManager()

        val service = SonaraPlaybackService(
            SonaraPlaybackService.QueuePlaybackDependencies(
                player = timeline.player,
                queue = queue,
                resolver = resolver,
                scope = this,
                ioDispatcher = dispatcher,
                transitionManager = generations,
                publishError = { errors.add(it) }
            )
        )
        timeline.onTransition = service::handleTrackTransition
        val transport = SonaraForwardingPlayer(
            player = timeline.player,
            queueEngineProvider = { queue },
            onSeekToNext = service::advanceToNext,
            onSeekToPrevious = service::advanceToPrevious
        )

        // Advance to next track (trackB) which fails on all providers
        transport.seekToNext()
        advanceUntilIdle()

        // Verify: Player paused, error reported with track title, queue reconciled
        assertFalse(timeline.playing)
        assertEquals(1, errors.size)
        assertTrue(errors.first().message.contains(trackB.title))
        assertTrue(errors.first().message.contains("Use Next or choose another track"))
        // Current track in queue was reconciled back to trackA
        assertEquals(trackA, queue.currentTrack)
    }

    @Test
    fun `SoundCloud preview-only content is strictly rejected from normal playback`() = scope.runTest {
        val resolver = object : StreamResolverPort {
            override suspend fun resolveStream(trackId: String, quality: AudioQuality): Result<StreamInfo> {
                if (trackId == scPreview.id) {
                    return Result.failure(SonaraException.ProviderUnavailableException("SoundCloud preview-only tracks are not supported"))
                }
                return Result.success(StreamInfo(trackId, "https://stream/$trackId", expiresAt = Long.MAX_VALUE))
            }
            override fun clearCache() {}
        }

        val queue = PlaybackQueueEngine().apply { setContext(trackA, listOf(trackA, scPreview), origin = PlaybackOrigin.PLAYLIST) }
        val timeline = Timeline(trackA)
        val errors = mutableListOf<SessionError>()
        val generations = TransitionManager()

        val service = SonaraPlaybackService(
            SonaraPlaybackService.QueuePlaybackDependencies(
                player = timeline.player,
                queue = queue,
                resolver = resolver,
                scope = this,
                ioDispatcher = dispatcher,
                transitionManager = generations,
                publishError = { errors.add(it) }
            )
        )
        timeline.onTransition = service::handleTrackTransition
        val transport = SonaraForwardingPlayer(
            player = timeline.player,
            queueEngineProvider = { queue },
            onSeekToNext = service::advanceToNext,
            onSeekToPrevious = service::advanceToPrevious
        )

        transport.seekToNext()
        advanceUntilIdle()

        assertEquals(1, errors.size)
        assertTrue(errors.first().message.contains("SoundCloud preview-only tracks are not supported"))
        assertEquals(trackA, queue.currentTrack)
        assertFalse(timeline.playing)
    }

    // =========================================================================
    // PRINCIPLE 2 — NO QUALITY UNAVAILABLE & TRUTHFUL METADATA TESTS
    // =========================================================================

    @Test
    fun `VERY_HIGH preference resolves higher quality when available`() = runBlocking {
        val mockBackend = object : SonaraBackendClient() {
            override suspend fun getStreamUrl(
                videoId: String,
                quality: AudioQuality,
                title: String,
                artist: String,
                durationSeconds: Int
            ): Result<StreamInfo> {
                return Result.success(
                    StreamInfo(
                        trackId = videoId,
                        streamUrl = "https://aac.saavn.cdn.jio.com/audio.mp4",
                        expiresAt = Long.MAX_VALUE,
                        format = "audio/mp4",
                        codec = "aac",
                        bitrateKbps = 320,
                        qualityTier = "VERY_HIGH",
                        provider = "jiosaavn"
                    )
                )
            }
        }
        val resolver = StreamResolverImpl(backendClient = mockBackend)
        val result = resolver.resolveStream(trackA.id, AudioQuality.VERY_HIGH)
        assertTrue(result.isSuccess)
        val stream = result.getOrThrow()
        assertEquals("VERY_HIGH", stream.qualityTier)
        assertEquals("jiosaavn", stream.provider)
        assertEquals(320, stream.bitrateKbps)
    }

    @Test
    fun `VERY_HIGH preference falls back to standard baseline when higher quality is unavailable`() = runBlocking {
        val mockBackend = object : SonaraBackendClient() {
            override suspend fun getStreamUrl(
                videoId: String,
                quality: AudioQuality,
                title: String,
                artist: String,
                durationSeconds: Int
            ): Result<StreamInfo> {
                // High quality endpoint returns 404/not available
                return Result.failure(SonaraException.ProviderUnavailableException("No high quality stream for track"))
            }
        }
        val mockExtractor = object : YoutubeAudioExtractionPort {
            override suspend fun extractAudioStream(videoId: String, quality: AudioQuality): Result<StreamInfo> {
                val identity = "f".repeat(64)
                return Result.success(
                    StreamInfo(
                        trackId = videoId,
                        streamUrl = "https://rr.googlevideo.com/videoplayback?id=$videoId&stream_identity=$identity",
                        expiresAt = Long.MAX_VALUE,
                        format = "audio/webm",
                        codec = "opus",
                        bitrateKbps = 160,
                        qualityTier = "STANDARD",
                        provider = "youtube",
                        selectedStream = SelectedAudioStream(identity, "251", "opus", "audio/webm", true, 160)
                    )
                )
            }
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream(trackA.id, AudioQuality.VERY_HIGH)
        assertTrue("Fallback to standard baseline succeeded", result.isSuccess)
        val stream = result.getOrThrow()
        // Reports actual STANDARD quality without failing or showing unavailable
        assertEquals("STANDARD", stream.qualityTier)
        assertEquals("youtube", stream.provider)
        assertEquals(160, stream.bitrateKbps)
        assertEquals("opus", stream.codec)
    }

    @Test
    fun `service preserves user preference setting after fallback to baseline`() = scope.runTest {
        val resolver = object : StreamResolverPort {
            override suspend fun resolveStream(
                trackId: String,
                quality: AudioQuality
            ): Result<StreamInfo> {
                // Return STANDARD YouTube stream even though quality preference is VERY_HIGH
                val url = "https://stream/$trackId?quality=STANDARD"
                return Result.success(
                    StreamInfo(
                        trackId = trackId,
                        streamUrl = url,
                        expiresAt = Long.MAX_VALUE,
                        format = "audio/webm",
                        codec = "opus",
                        bitrateKbps = 160,
                        qualityTier = "STANDARD",
                        provider = "youtube"
                    )
                )
            }
            override fun clearCache() {}
        }

        val queue = PlaybackQueueEngine().apply { setContext(trackA, listOf(trackA, trackB), origin = PlaybackOrigin.PLAYLIST) }
        val timeline = Timeline(trackA)
        val generations = TransitionManager()

        val service = SonaraPlaybackService(
            SonaraPlaybackService.QueuePlaybackDependencies(
                player = timeline.player,
                queue = queue,
                resolver = resolver,
                scope = this,
                ioDispatcher = dispatcher,
                transitionManager = generations,
                publishError = {}
            )
        )
        service.activeStreamingQuality = AudioQuality.VERY_HIGH

        val transport = SonaraForwardingPlayer(
            player = timeline.player,
            queueEngineProvider = { queue },
            onSeekToNext = service::advanceToNext,
            onSeekToPrevious = service::advanceToPrevious
        )

        transport.seekToNext()
        advanceUntilIdle()

        // User preference remained VERY_HIGH even though stream resolved to STANDARD
        assertEquals(AudioQuality.VERY_HIGH, service.activeStreamingQuality)
        // Metadata in registry truthfully records actual STANDARD tier
        val meta = ResolvedStreamMetadataRegistry.get(trackB.id)
        assertNotNull(meta)
        assertEquals("STANDARD", meta?.qualityTier)
        assertEquals("youtube", meta?.provider)
        assertEquals(160, meta?.nominalBitrateKbps)
    }

    @Test
    fun `truthful metadata displays actual codec and bitrate and does not fabricate unknown bitrate`() {
        // Known bitrate: Opus 160
        val formatOpus = PlaybackAudioFormat(
            mediaId = "track1",
            averageBitrateBps = 160_000,
            sampleMimeType = MimeTypes.AUDIO_OPUS
        )
        val resolvedOpus = formatOpus.forMediaId("track1")
        assertNotNull(resolvedOpus)
        assertEquals("Opus", resolvedOpus?.codecLabel)
        assertEquals(160, resolvedOpus?.bitrateKbps)

        // Known bitrate: AAC 320
        val formatAac = PlaybackAudioFormat(
            mediaId = "track2",
            averageBitrateBps = 320_000,
            sampleMimeType = MimeTypes.AUDIO_AAC
        )
        val resolvedAac = formatAac.forMediaId("track2")
        assertNotNull(resolvedAac)
        assertEquals("AAC", resolvedAac?.codecLabel)
        assertEquals(320, resolvedAac?.bitrateKbps)

        // Unknown bitrate (0 bps), known codec
        val formatUnknownBitrate = PlaybackAudioFormat(
            mediaId = "track3",
            averageBitrateBps = 0,
            sampleMimeType = MimeTypes.AUDIO_OPUS
        )
        val resolvedUnknown = formatUnknownBitrate.forMediaId("track3")
        assertNotNull("Format with verified codec is retained", resolvedUnknown)
        assertEquals("Opus", resolvedUnknown?.codecLabel)
        assertEquals("Bitrate is 0 and not fabricated", 0, resolvedUnknown?.bitrateKbps)

        // Mismatched mediaId returns null
        assertNull(formatOpus.forMediaId("track_different"))
    }

    // =========================================================================
    // PRINCIPLE 3 — LIVE QUALITY SWITCHING & ROLLBACK TESTS
    // =========================================================================

    @Test
    fun `live quality switch preserves track, position, intent, and queue`() = scope.runTest {
        val highUrl = "https://stream/${trackA.id}?quality=HIGH"
        val veryHighUrl = "https://stream/${trackA.id}?quality=VERY_HIGH"

        val resolver = object : StreamResolverPort {
            override suspend fun resolveStream(
                trackId: String,
                quality: AudioQuality
            ): Result<StreamInfo> {
                val (tier, bitrate) = if (quality == AudioQuality.VERY_HIGH) "VERY_HIGH" to 320 else "HIGH" to 160
                val prov = if (quality == AudioQuality.VERY_HIGH) "jiosaavn" else "youtube"
                val url = if (quality == AudioQuality.VERY_HIGH) veryHighUrl else highUrl
                return Result.success(
                    StreamInfo(
                        trackId = trackId,
                        streamUrl = url,
                        expiresAt = Long.MAX_VALUE,
                        format = "audio/mp4",
                        codec = "aac",
                        bitrateKbps = bitrate,
                        qualityTier = tier,
                        provider = prov
                    )
                )
            }
            override fun clearCache() {}
        }

        val queue = PlaybackQueueEngine().apply { setContext(trackA, listOf(trackA, trackB), origin = PlaybackOrigin.PLAYLIST) }
        val timeline = Timeline(trackA, initialUrl = highUrl)
        timeline.position = 45_000L
        timeline.playing = true
        val generations = TransitionManager()

        val service = SonaraPlaybackService(
            SonaraPlaybackService.QueuePlaybackDependencies(
                player = timeline.player,
                queue = queue,
                resolver = resolver,
                scope = this,
                ioDispatcher = dispatcher,
                transitionManager = generations,
                publishError = {}
            )
        )
        service.activeStreamingQuality = AudioQuality.HIGH
        ResolvedStreamMetadataRegistry.register(trackA.id, "HIGH", "youtube", 160, streamUrl = highUrl)

        val listener = service.createPlayerListener()

        // User switches quality to VERY_HIGH
        service.handleLiveStreamingQualityChange(AudioQuality.VERY_HIGH)
        advanceUntilIdle()

        // Replacement item installed with position and intent preserved
        assertEquals(veryHighUrl, timeline.currentUri)
        assertEquals(45_000L, timeline.position)
        assertTrue(timeline.playing)
        assertEquals(trackA, queue.currentTrack)
        assertEquals(listOf(trackB), queue.upcomingQueue)

        // Pending switch exists before STATE_READY
        val pending = service.pendingQualitySwitch
        assertNotNull(pending)
        assertFalse(pending!!.hasEnteredBuffering)

        // ExoPlayer buffers then reaches STATE_READY
        listener.onPlaybackStateChanged(Player.STATE_BUFFERING)
        assertTrue(pending.hasEnteredBuffering)

        listener.onPlaybackStateChanged(Player.STATE_READY)

        // Quality switch committed!
        assertNull(service.pendingQualitySwitch)
        assertEquals(AudioQuality.VERY_HIGH, service.activeStreamingQuality)
    }

    @Test
    fun `failed quality replacement triggers rollback restoring previous stream and metadata`() = scope.runTest {
        val originalUrl = "https://stream/${trackA.id}?quality=HIGH"
        val failedReplacementUrl = "https://stream/${trackA.id}?quality=VERY_HIGH"

        val resolver = object : StreamResolverPort {
            override suspend fun resolveStream(
                trackId: String,
                quality: AudioQuality
            ): Result<StreamInfo> {
                return Result.success(
                    StreamInfo(
                        trackId = trackId,
                        streamUrl = failedReplacementUrl,
                        expiresAt = Long.MAX_VALUE,
                        format = "audio/mp4",
                        codec = "aac",
                        bitrateKbps = 320,
                        qualityTier = "VERY_HIGH",
                        provider = "jiosaavn"
                    )
                )
            }
            override fun clearCache() {}
        }

        val queue = PlaybackQueueEngine().apply { setContext(trackA, listOf(trackA), origin = PlaybackOrigin.PLAYLIST) }
        val timeline = Timeline(trackA, initialUrl = originalUrl)
        timeline.position = 60_000L
        timeline.playing = true
        val generations = TransitionManager()

        val service = SonaraPlaybackService(
            SonaraPlaybackService.QueuePlaybackDependencies(
                player = timeline.player,
                queue = queue,
                resolver = resolver,
                scope = this,
                ioDispatcher = dispatcher,
                transitionManager = generations,
                publishError = {}
            )
        )
        service.activeStreamingQuality = AudioQuality.HIGH
        ResolvedStreamMetadataRegistry.register(trackA.id, "HIGH", "jiosaavn", 160, streamUrl = originalUrl)

        // Trigger switch
        service.handleLiveStreamingQualityChange(AudioQuality.VERY_HIGH)
        advanceUntilIdle()

        val pending = service.pendingQualitySwitch
        assertNotNull(pending)

        // Replacement failed! Call executeRollback
        service.executeRollback(pending!!)
        advanceUntilIdle()

        // Previous stream and position restored
        assertEquals(originalUrl, timeline.currentUri)
        assertEquals(60_000L, timeline.position)
        assertTrue(timeline.playing)

        // Metadata registry restored with previous metadata
        val restoredMeta = ResolvedStreamMetadataRegistry.get(trackA.id)
        assertEquals("HIGH", restoredMeta?.qualityTier)
        assertEquals("jiosaavn", restoredMeta?.provider)
        assertEquals(160, restoredMeta?.nominalBitrateKbps)
    }

    // =========================================================================
    // TEST HELPER TIMELINE
    // =========================================================================

    private class Timeline(initial: Track, initialUrl: String = "https://stream/${initial.id}?quality=AUTO") {
        private val items = mutableListOf(buildItem(initial, initialUrl))
        private val listeners = mutableListOf<Player.Listener>()
        private var index = 0
        var playing = true
        var position = 0L
        private var state = Player.STATE_READY
        var onTransition: (String, Int) -> Unit = { _, _ -> }

        init {
            val hash = playbackUriHash(initialUrl)
            ResolvedStreamMetadataRegistry.register(
                mediaId = initial.id,
                qualityTier = "STANDARD",
                provider = "youtube",
                nominalBitrateKbps = 160,
                streamUrl = initialUrl
            )
        }

        val currentUri: String get() = items.getOrNull(index)?.let { item ->
            item.localConfiguration?.uri?.toString()
                ?: item.requestMetadata.mediaUri?.toString()
                ?: ResolvedStreamMetadataRegistry.get(item.mediaId)?.streamUrl
        } ?: ""

        private fun install(mediaItem: MediaItem) {
            items.clear()
            items.add(mediaItem)
            index = 0
            position = 0L
            transition(Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED)
        }

        private fun transition(reason: Int) {
            val current = items[index]
            onTransition(current.mediaId, reason)
            listeners.toList().forEach { it.onMediaItemTransition(current, reason) }
        }

        fun publishState() {
            listeners.toList().forEach { it.onPlaybackStateChanged(state) }
            listeners.toList().forEach { it.onIsPlayingChanged(playing) }
        }

        val player: Player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { proxy, method, args ->
            when (method.name) {
                "getCurrentMediaItem" -> items.getOrNull(index)
                "getCurrentMediaItemIndex" -> index
                "getMediaItemCount" -> items.size
                "getMediaItemAt" -> items[args!![0] as Int]
                "getCurrentPosition" -> position
                "getDuration" -> 180_000L
                "getPlaybackState" -> state
                "getPlayWhenReady", "isPlaying" -> playing
                "getCurrentTracks" -> Tracks.EMPTY
                "getVideoSize" -> VideoSize.UNKNOWN
                "getTrackSelectionParameters" -> TrackSelectionParameters.DEFAULT_WITHOUT_CONTEXT
                "getAvailableCommands" -> Player.Commands.EMPTY
                "isCommandAvailable" -> true
                "hasNextMediaItem" -> index + 1 < items.size
                "addListener" -> { listeners.add(args!![0] as Player.Listener); null }
                "removeListener" -> { listeners.remove(args!![0] as Player.Listener); null }
                "setMediaItem" -> {
                    val mediaItem = args!![0] as MediaItem
                    val startPos = if (args.size > 1 && args[1] is Long) args[1] as Long else 0L
                    items.clear()
                    items.add(mediaItem)
                    index = 0
                    position = startPos
                    null
                }
                "prepare" -> { state = Player.STATE_READY; null }
                "play" -> { playing = true; null }
                "pause" -> { playing = false; null }
                "setPlayWhenReady" -> { playing = args!![0] as Boolean; null }
                "seekTo" -> { position = args!!.last() as Long; null }
                "seekToNext", "seekToNextMediaItem" -> {
                    check(index + 1 < items.size)
                    index++
                    position = 0L
                    transition(Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
                    null
                }
                "removeMediaItem" -> {
                    val removed = args!![0] as Int
                    items.removeAt(removed)
                    if (removed < index) index--
                    null
                }
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.get(0)
                "toString" -> "TestTimelinePlayer"
                else -> when (method.returnType) {
                    java.lang.Boolean.TYPE -> false
                    java.lang.Integer.TYPE -> 0
                    java.lang.Long.TYPE -> 0L
                    java.lang.Float.TYPE -> 1f
                    else -> null
                }
            }
        } as Player

        companion object {
            private fun buildItem(track: Track, url: String): MediaItem {
                val hash = playbackUriHash(url)
                val extras = android.os.Bundle().apply {
                    putString(MediaControllerClient.EXTRA_PLAYBACK_URI_HASH, hash)
                    putString(MediaControllerClient.EXTRA_QUALITY_TIER, "STANDARD")
                    putString(MediaControllerClient.EXTRA_PROVIDER, "youtube")
                    putInt(MediaControllerClient.EXTRA_NOMINAL_BITRATE, 160)
                }
                return MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(url)
                    .setRequestMetadata(
                        MediaItem.RequestMetadata.Builder()
                            .setMediaUri(android.net.Uri.parse(url))
                            .setExtras(extras)
                            .build()
                    )
                    .setMediaMetadata(
                        androidx.media3.common.MediaMetadata.Builder()
                            .setExtras(extras)
                            .build()
                    )
                    .build()
            }
        }
    }
}
