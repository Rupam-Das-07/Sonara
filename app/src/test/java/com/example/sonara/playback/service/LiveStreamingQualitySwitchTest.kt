package com.example.sonara.playback.service

import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.session.SessionError
import com.example.sonara.domain.model.AppLanguage
import com.example.sonara.domain.model.AudioQuality
import com.example.sonara.domain.model.ColorPalette
import com.example.sonara.domain.model.DownloadFileFormat
import com.example.sonara.domain.model.DownloadLocationMode
import com.example.sonara.domain.model.PlaybackOrigin
import com.example.sonara.domain.model.PlaybackSessionSnapshot
import com.example.sonara.domain.model.SearchMode
import com.example.sonara.domain.model.StreamInfo
import com.example.sonara.domain.model.ThemeMode
import com.example.sonara.domain.model.Track
import com.example.sonara.domain.model.UserPreferences
import com.example.sonara.domain.model.video.VideoQuality
import com.example.sonara.domain.ports.StreamResolverPort
import com.example.sonara.domain.repository.SettingsRepository
import com.example.sonara.playback.client.MediaControllerClient
import com.example.sonara.playback.client.ResolvedStreamMetadataRegistry
import com.example.sonara.playback.client.playbackUriHash
import com.example.sonara.playback.controller.PlaybackQueueEngine
import com.example.sonara.playback.controller.TransitionManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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

/**
 * Comprehensive test suite verifying Sonara's live streaming quality switching,
 * seamless in-place stream replacement, lookahead preload invalidation, and strict fail-open error attribution.
 *
 * Implements all 22 required architectural scenarios.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveStreamingQualitySwitchTest {

    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)

    private val trackA = Track("track_A", "Title A", "Artist A", durationMs = 180_000L)
    private val trackB = Track("track_B", "Title B", "Artist B", durationMs = 210_000L)
    private val trackC = Track("track_C", "Title C", "Artist C", durationMs = 240_000L)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        ResolvedStreamMetadataRegistry.remove(trackA.id)
        ResolvedStreamMetadataRegistry.remove(trackB.id)
        ResolvedStreamMetadataRegistry.remove(trackC.id)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        ResolvedStreamMetadataRegistry.remove(trackA.id)
        ResolvedStreamMetadataRegistry.remove(trackB.id)
        ResolvedStreamMetadataRegistry.remove(trackC.id)
    }

    // ─── SCENARIO 1 ─────────────────────────────────────────────────────────
    @Test
    fun `1 reactive streaming-quality preference observation`() = scope.runTest {
        val f = fixture()
        assertEquals(AudioQuality.AUTO, f.service.activeStreamingQuality)

        f.updateSettingsQuality(AudioQuality.VERY_HIGH)
        assertEquals(AudioQuality.VERY_HIGH, f.service.activeStreamingQuality)
    }

    // ─── SCENARIO 2 ─────────────────────────────────────────────────────────
    @Test
    fun `2 immediate current-stream replacement on active track`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        assertEquals("https://stream/track_A?quality=AUTO", f.timeline.currentUri)

        f.updateSettingsQuality(AudioQuality.VERY_HIGH)
        advanceUntilIdle()

        assertEquals("https://stream/track_A?quality=VERY_HIGH", f.timeline.currentUri)
        assertEquals(trackA.id, f.timeline.currentId)
    }

    // ─── SCENARIO 3 ─────────────────────────────────────────────────────────
    @Test
    fun `3 playback position preservation during replacement`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        f.timeline.position = 45_230L

        f.updateSettingsQuality(AudioQuality.HIGH)
        advanceUntilIdle()

        assertEquals(45_230L, f.timeline.position)
        assertEquals("https://stream/track_A?quality=HIGH", f.timeline.currentUri)
    }

    // ─── SCENARIO 4 ─────────────────────────────────────────────────────────
    @Test
    fun `4 paused-state preservation (playWhenReady == false)`() = scope.runTest {
        val f = fixture(initialPlaying = false)
        advanceUntilIdle()
        assertFalse(f.timeline.playing)

        f.updateSettingsQuality(AudioQuality.HIGH)
        advanceUntilIdle()

        assertFalse("Player must remain paused across stream replacement", f.timeline.playing)
        assertEquals("https://stream/track_A?quality=HIGH", f.timeline.currentUri)
    }

    // ─── SCENARIO 5 ─────────────────────────────────────────────────────────
    @Test
    fun `5 playing-state preservation (playWhenReady == true)`() = scope.runTest {
        val f = fixture(initialPlaying = true)
        advanceUntilIdle()
        assertTrue(f.timeline.playing)

        f.updateSettingsQuality(AudioQuality.VERY_HIGH)
        advanceUntilIdle()

        assertTrue("Player must remain playing across stream replacement", f.timeline.playing)
        assertEquals("https://stream/track_A?quality=VERY_HIGH", f.timeline.currentUri)
    }

    // ─── SCENARIO 6 ─────────────────────────────────────────────────────────
    @Test
    fun `6 logical queue preservation in PlaybackQueueEngine`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        val initialQueue = f.queue.upcomingQueue.toList()
        val initialCurrent = f.queue.currentTrack

        f.updateSettingsQuality(AudioQuality.HIGH)
        advanceUntilIdle()

        assertEquals(initialCurrent, f.queue.currentTrack)
        assertEquals(initialQueue, f.queue.upcomingQueue)
        assertTrue(f.queue.sessionBackStack.isEmpty())
    }

    // ─── SCENARIO 7 ─────────────────────────────────────────────────────────
    @Test
    fun `7 MediaSession continuity`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        f.updateSettingsQuality(AudioQuality.VERY_HIGH)
        advanceUntilIdle()

        assertEquals(trackA.id, f.timeline.currentId)
        assertTrue(f.errors.isEmpty())
    }

    // ─── SCENARIO 8 ─────────────────────────────────────────────────────────
    @Test
    fun `8 next-track preload invalidation and re-resolution at new quality`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        f.timeline.append(trackB)
        assertEquals(2, f.timeline.items.size)

        f.updateSettingsQuality(AudioQuality.VERY_HIGH)
        advanceUntilIdle()

        assertEquals(1, f.timeline.items.size)
        assertEquals(AudioQuality.VERY_HIGH, f.service.activeStreamingQuality)
    }

    // ─── SCENARIO 9 ─────────────────────────────────────────────────────────
    @Test
    fun `9 rapid quality-switch generation isolation (VERY_HIGH to HIGH to VERY_HIGH)`() = scope.runTest {
        val slowHighLatch = CompletableDeferred<Unit>()
        val f = fixture(beforeResolve = { trackId, quality ->
            if (quality == AudioQuality.HIGH && !slowHighLatch.isCompleted) {
                slowHighLatch.await()
            }
        })
        advanceUntilIdle()

        // Switch 1: HIGH
        f.updateSettingsQuality(AudioQuality.HIGH)
        runCurrent()
        val gen1 = f.service.qualitySwitchGeneration.get()

        // Switch 2: VERY_HIGH
        f.updateSettingsQuality(AudioQuality.VERY_HIGH)
        runCurrent()
        val gen2 = f.service.qualitySwitchGeneration.get()
        assertTrue(gen2 > gen1)

        // Release switch 1
        slowHighLatch.complete(Unit)
        advanceUntilIdle()

        assertEquals(AudioQuality.VERY_HIGH, f.service.activeStreamingQuality)
        assertEquals("https://stream/track_A?quality=VERY_HIGH", f.timeline.currentUri)
    }

    // ─── SCENARIO 10 ────────────────────────────────────────────────────────
    @Test
    fun `10 track-skip race during stream resolution`() = scope.runTest {
        val slowResolutionLatch = CompletableDeferred<Unit>()
        val f = fixture(beforeResolve = { trackId, quality ->
            if (trackId == trackA.id && quality == AudioQuality.VERY_HIGH) {
                slowResolutionLatch.await()
            }
        })
        advanceUntilIdle()

        // Start quality switch on Track A
        f.updateSettingsQuality(AudioQuality.VERY_HIGH)
        runCurrent()

        // User skips to Track B
        f.generations.nextGeneration()
        f.queue.setContext(trackB, listOf(trackB, trackC))
        f.timeline.install(trackB)
        runCurrent()
        assertEquals(trackB.id, f.timeline.currentId)

        // Release Track A resolution
        slowResolutionLatch.complete(Unit)
        advanceUntilIdle()

        // Player must remain on Track B
        assertEquals(trackB.id, f.timeline.currentId)
    }

    // ─── SCENARIO 11 ────────────────────────────────────────────────────────
    @Test
    fun `11 replacement failure and non-recursive rollback`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        val rollbackUri = f.timeline.currentUri
        f.timeline.position = 33_000L

        f.updateSettingsQuality(AudioQuality.VERY_HIGH)
        advanceUntilIdle()

        val pending = f.service.pendingQualitySwitch
        assertNotNull("PendingQualitySwitch must be active during buffering", pending)

        val error = PlaybackException("Decoder error on replacement", null, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)
        f.service.dispatchPlaybackError(producingTrackId = trackA.id, error = error)
        advanceUntilIdle()

        assertNull("PendingQualitySwitch must be disarmed", f.service.pendingQualitySwitch)
        assertEquals("Rollback must restore original stream URI", rollbackUri, f.timeline.currentUri)
        assertEquals("Rollback must restore original position", 33_000L, f.timeline.position)
    }

    // ─── SCENARIO 12 ────────────────────────────────────────────────────────
    @Test
    fun `12 rollback failure handling`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        f.updateSettingsQuality(AudioQuality.HIGH)
        advanceUntilIdle()

        val pending = f.service.pendingQualitySwitch!!
        f.service.pendingQualitySwitch = null

        f.timeline.onSetMediaItemThrow = true
        f.service.executeRollback(pending)
        advanceUntilIdle()

        assertEquals(1, f.errors.size)
        assertTrue(f.errors.single().message.contains("Rollback failed"))
    }

    // ─── SCENARIO 13 ────────────────────────────────────────────────────────
    @Test
    fun `13 active base-stream error dispatch`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        f.service.pendingQualitySwitch = PendingQualitySwitch(
            generation = f.service.qualitySwitchGeneration.get(),
            capturedTrackGen = f.generations.currentGeneration(),
            targetTrackId = trackA.id,
            targetQuality = AudioQuality.VERY_HIGH,
            targetUriHash = "mismatched_target_hash",
            targetStreamIdentity = null,
            rollbackMediaItem = f.timeline.items.first(),
            rollbackStreamUrl = f.timeline.currentUri,
            rollbackPositionMs = 0L,
            rollbackPlayWhenReady = true,
            rollbackMetadata = null
        )

        val error = PlaybackException("Active base-stream network error", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        f.service.dispatchPlaybackError(producingTrackId = trackA.id, error = error)
        advanceUntilIdle()

        assertNull("PendingQualitySwitch must be cleared", f.service.pendingQualitySwitch)
        assertEquals(1, f.errors.size)
        assertTrue(f.errors.single().message.contains("Playback error"))
    }

    // ─── SCENARIO 14 ────────────────────────────────────────────────────────
    @Test
    fun `14 active replacement-stream error dispatch`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        val originalUri = f.timeline.currentUri
        f.updateSettingsQuality(AudioQuality.VERY_HIGH)
        advanceUntilIdle()

        val pending = f.service.pendingQualitySwitch
        assertNotNull(pending)
        assertEquals(pending!!.targetUriHash, playbackUriHash(f.timeline.currentUri))

        val error = PlaybackException("Replacement stream error", null, PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED)
        f.service.dispatchPlaybackError(producingTrackId = trackA.id, error = error)
        advanceUntilIdle()

        assertEquals(originalUri, f.timeline.currentUri)
    }

    // ─── SCENARIO 15 ────────────────────────────────────────────────────────
    @Test
    fun `15 delayed obsolete Track A error after switching to Track B (discarded)`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        f.updateSettingsQuality(AudioQuality.HIGH)
        advanceUntilIdle()

        f.generations.nextGeneration()
        f.queue.setContext(trackB, listOf(trackB, trackC))
        f.timeline.install(trackB)
        f.service.retireActiveQualitySwitch()
        advanceUntilIdle()

        assertEquals(1, f.service.retiredQualitySwitches.size)
        assertEquals(trackA.id, f.service.retiredQualitySwitches.first().trackId)

        val delayedError = PlaybackException("Track A delayed timeout", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT)
        f.service.dispatchPlaybackError(producingTrackId = trackA.id, error = delayedError)
        advanceUntilIdle()

        assertTrue("Delayed obsolete error must be discarded without publishing error", f.errors.isEmpty())
        assertEquals("Track B must remain active", trackB.id, f.timeline.currentId)
    }

    // ─── SCENARIO 16 ────────────────────────────────────────────────────────
    @Test
    fun `16 genuine Track B failure with known producing identity (routed to general recovery)`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        f.updateSettingsQuality(AudioQuality.HIGH)
        advanceUntilIdle()
        f.generations.nextGeneration()
        f.queue.setContext(trackB, listOf(trackB, trackC))
        f.timeline.install(trackB)
        f.service.retireActiveQualitySwitch()

        val genuineError = PlaybackException("Track B 404", null, PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
        f.service.dispatchPlaybackError(producingTrackId = trackB.id, error = genuineError)
        advanceUntilIdle()

        assertEquals(1, f.errors.size)
        assertTrue(f.errors.single().message.contains("Playback error"))
    }

    // ─── SCENARIO 17 ────────────────────────────────────────────────────────
    @Test
    fun `17 genuine Track B failure with unknown producing identity (routed to general recovery - fail open)`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        f.updateSettingsQuality(AudioQuality.HIGH)
        advanceUntilIdle()
        f.generations.nextGeneration()
        f.queue.setContext(trackB, listOf(trackB, trackC))
        f.timeline.install(trackB)
        f.service.retireActiveQualitySwitch()

        val genuineError = PlaybackException("Track B failure unknown timeline", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        f.service.dispatchPlaybackError(producingTrackId = null, error = genuineError)
        advanceUntilIdle()

        assertEquals(1, f.errors.size)
        assertTrue(f.errors.single().message.contains("Playback error"))
    }

    // ─── SCENARIO 18 ────────────────────────────────────────────────────────
    @Test
    fun `18 same-track replay after retirement (never suppressed)`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        f.updateSettingsQuality(AudioQuality.HIGH)
        advanceUntilIdle()
        f.service.retireActiveQualitySwitch()

        f.generations.nextGeneration()
        f.queue.setContext(trackA, listOf(trackA, trackB))
        f.timeline.install(trackA)

        val error = PlaybackException("Track A gen 2 error", null, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)
        f.service.dispatchPlaybackError(producingTrackId = trackA.id, error = error)
        advanceUntilIdle()

        assertEquals(1, f.errors.size)
        assertTrue(f.errors.single().message.contains("Playback error"))
    }

    // ─── SCENARIO 19 ────────────────────────────────────────────────────────
    @Test
    fun `19 superseded quality-switch error isolation (discarded without touching newer pending state)`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        f.service.pendingQualitySwitch = PendingQualitySwitch(
            generation = 1L,
            capturedTrackGen = f.generations.currentGeneration(),
            targetTrackId = trackA.id,
            targetQuality = AudioQuality.HIGH,
            targetUriHash = "hash_q1",
            targetStreamIdentity = null,
            rollbackMediaItem = f.timeline.items.first(),
            rollbackStreamUrl = f.timeline.currentUri,
            rollbackPositionMs = 0L,
            rollbackPlayWhenReady = true,
            rollbackMetadata = null
        )

        f.service.qualitySwitchGeneration.set(2L)

        val error = PlaybackException("Error from Q1", null, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)
        f.service.dispatchPlaybackError(producingTrackId = trackA.id, error = error)
        advanceUntilIdle()

        assertTrue(f.errors.isEmpty())
    }

    // ─── SCENARIO 20 ────────────────────────────────────────────────────────
    @Test
    fun `20 ordinary playback error regression`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        assertNull(f.service.pendingQualitySwitch)
        assertTrue(f.service.retiredQualitySwitches.isEmpty())

        val error = PlaybackException("Baseline IO error", null, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
        f.service.dispatchPlaybackError(producingTrackId = trackA.id, error = error)
        advanceUntilIdle()

        assertEquals(1, f.errors.size)
        assertTrue(f.errors.single().message.contains("Playback error"))
    }

    // ─── SCENARIO 21 ────────────────────────────────────────────────────────
    @Test
    fun `21 retired-ledger capacity (max 4) and expiry (5s TTL)`() = scope.runTest {
        val f = fixture()

        for (i in 1..5) {
            f.service.pendingQualitySwitch = PendingQualitySwitch(
                generation = i.toLong(),
                capturedTrackGen = i.toLong(),
                targetTrackId = "track_$i",
                targetQuality = AudioQuality.HIGH,
                targetUriHash = "hash_$i",
                targetStreamIdentity = null,
                rollbackMediaItem = f.timeline.items.first(),
                rollbackStreamUrl = "url",
                rollbackPositionMs = 0L,
                rollbackPlayWhenReady = true,
                rollbackMetadata = null
            )
            f.service.retireActiveQualitySwitch()
        }

        assertEquals(4, f.service.retiredQualitySwitches.size)
        assertEquals("track_2", f.service.retiredQualitySwitches.first().trackId)
        assertEquals("track_5", f.service.retiredQualitySwitches.last().trackId)

        f.service.retiredQualitySwitches.clear()
        f.service.retiredQualitySwitches.add(
            RetiredQualitySwitch("expired_track", 1L, 1L, "hash", System.currentTimeMillis() - 6000L)
        )
        f.service.pendingQualitySwitch = PendingQualitySwitch(
            generation = 10L,
            capturedTrackGen = 10L,
            targetTrackId = "fresh_track",
            targetQuality = AudioQuality.HIGH,
            targetUriHash = "hash_fresh",
            targetStreamIdentity = null,
            rollbackMediaItem = f.timeline.items.first(),
            rollbackStreamUrl = "url",
            rollbackPositionMs = 0L,
            rollbackPlayWhenReady = true,
            rollbackMetadata = null
        )
        f.service.retireActiveQualitySwitch()

        assertEquals(1, f.service.retiredQualitySwitches.size)
        assertEquals("fresh_track", f.service.retiredQualitySwitches.first().trackId)
    }

    // ─── SCENARIO 22 ────────────────────────────────────────────────────────
    @Test
    fun `22 no duplicate error dispatch (single authoritative dispatch path)`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        val listener = f.service.createPlayerListener()
        val error = PlaybackException("Duplicate error instance", null, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)

        f.service.dispatchPlaybackError(producingTrackId = null, error = error)
        listener.onPlayerError(error)
        advanceUntilIdle()

        assertEquals(1, f.errors.size)
    }

    // ─── Commitment Gate at STATE_READY Test ─────────────────────────────────
    @Test
    fun `commitment gating at STATE_READY commits only when buffering handshake and URI hash match`() = scope.runTest {
        val f = fixture()
        advanceUntilIdle()

        val listener = f.service.createPlayerListener()

        f.updateSettingsQuality(AudioQuality.HIGH)
        advanceUntilIdle()

        val pending = f.service.pendingQualitySwitch
        assertNotNull(pending)
        assertFalse(pending!!.hasEnteredBuffering)

        listener.onPlaybackStateChanged(Player.STATE_BUFFERING)
        assertTrue(pending.hasEnteredBuffering)

        listener.onPlaybackStateChanged(Player.STATE_READY)
        assertNull("PendingQualitySwitch must be committed and cleared at STATE_READY", f.service.pendingQualitySwitch)
        assertEquals(AudioQuality.HIGH, f.service.activeStreamingQuality)
    }

    // ─── Test Fixture & Support ──────────────────────────────────────────────
    private data class Fixture(
        val service: SonaraPlaybackService,
        val timeline: Timeline,
        val queue: PlaybackQueueEngine,
        val generations: TransitionManager,
        val settingsRepo: FakeSettingsRepository,
        val errors: MutableList<SessionError>,
        val testScheduler: kotlinx.coroutines.test.TestCoroutineScheduler
    ) {
        fun updateSettingsQuality(quality: AudioQuality) {
            settingsRepo.setQuality(quality)
            testScheduler.runCurrent()
        }
    }

    private class FakeSettingsRepository(initialQuality: AudioQuality = AudioQuality.AUTO) : SettingsRepository {
        val prefsFlow = MutableStateFlow(UserPreferences(streamingQuality = initialQuality))
        override fun getUserPreferences(): Flow<UserPreferences> = prefsFlow
        fun setQuality(quality: AudioQuality) {
            prefsFlow.value = prefsFlow.value.copy(streamingQuality = quality)
        }
        override suspend fun setThemeMode(mode: ThemeMode) {}
        override suspend fun setSelectedPalette(palette: ColorPalette) {}
        override suspend fun setShowRomanized(show: Boolean) {}
        override suspend fun setRestorePlaybackSession(enabled: Boolean) {}
        override suspend fun setDefaultSearchMode(mode: SearchMode) {}
        override suspend fun setReduceMotion(enabled: Boolean) {}
        override suspend fun setHapticFeedbackEnabled(enabled: Boolean) {}
        override suspend fun setStreamingQuality(quality: AudioQuality) { setQuality(quality) }
        override suspend fun setDownloadQuality(quality: AudioQuality) {}
        override suspend fun setDownloadOverWifiOnly(wifiOnly: Boolean) {}
        override suspend fun setDefaultVideoQuality(quality: VideoQuality) {}
        override suspend fun resetSettings() {}
        override suspend fun setAppLanguage(language: AppLanguage) {}
        override suspend fun setEqualizerEnabled(enabled: Boolean) {}
        override suspend fun setEqualizerBandGains(gains: List<Int>) {}
        override suspend fun setStopMusicOnTaskClear(enabled: Boolean) {}
        override suspend fun setDownloadFileFormat(format: DownloadFileFormat) {}
        override suspend fun setDownloadLocationMode(mode: DownloadLocationMode) {}
        override suspend fun setDownloadLocationUri(uri: String?) {}
        override suspend fun savePlaybackSession(snapshot: PlaybackSessionSnapshot) {}
        override suspend fun getPlaybackSession(): PlaybackSessionSnapshot? = null
    }

    private fun TestScope.fixture(
        initialPlaying: Boolean = true,
        beforeResolve: suspend (trackId: String, quality: AudioQuality) -> Unit = { _, _ -> }
    ): Fixture {
        val queue = PlaybackQueueEngine().apply {
            setContext(trackA, listOf(trackA, trackB, trackC), origin = PlaybackOrigin.PLAYLIST)
        }
        val timeline = Timeline(trackA, initialPlaying)
        val errors = mutableListOf<SessionError>()
        val generations = TransitionManager()
        val settingsRepo = FakeSettingsRepository()

        val resolver = object : StreamResolverPort {
            override suspend fun resolveStream(trackId: String, quality: AudioQuality): Result<StreamInfo> {
                beforeResolve(trackId, quality)
                val url = "https://stream/$trackId?quality=${quality.name}"
                return Result.success(
                    StreamInfo(
                        trackId = trackId,
                        streamUrl = url,
                        expiresAt = Long.MAX_VALUE,
                        qualityTier = quality.name,
                        provider = "youtube",
                        bitrateKbps = if (quality == AudioQuality.VERY_HIGH) 320 else 160
                    )
                )
            }
            override fun clearCache() {}
        }

        val service = SonaraPlaybackService(
            SonaraPlaybackService.QueuePlaybackDependencies(
                player = timeline.player,
                queue = queue,
                resolver = resolver,
                scope = backgroundScope,
                ioDispatcher = dispatcher,
                transitionManager = generations,
                publishError = { errors.add(it) },
                settingsRepository = settingsRepo
            )
        )

        testScheduler.runCurrent()
        return Fixture(service, timeline, queue, generations, settingsRepo, errors, testScheduler)
    }

    private class Timeline(initial: Track, var playing: Boolean = true) {
        val items = mutableListOf(buildInitialItem(initial))
        private val listeners = mutableListOf<Player.Listener>()
        var index = 0
        var position = 0L
        var state = Player.STATE_READY
        var onSetMediaItemThrow = false
        var onSetMediaItem: (MediaItem, Long) -> Unit = { _, _ -> }

        init {
            val initialUrl = "https://stream/${initial.id}?quality=AUTO"
            ResolvedStreamMetadataRegistry.register(
                mediaId = initial.id,
                qualityTier = "AUTO",
                provider = "youtube",
                nominalBitrateKbps = 160,
                streamUrl = initialUrl
            )
        }

        val currentId: String get() = items[index].mediaId
        val currentUri: String get() = items.getOrNull(index)?.let { item ->
            item.localConfiguration?.uri?.toString()
                ?: item.requestMetadata.mediaUri?.toString()
                ?: ResolvedStreamMetadataRegistry.get(item.mediaId)?.streamUrl
        } ?: ""

        fun append(track: Track) {
            items.add(buildInitialItem(track))
        }

        fun install(track: Track) {
            val item = buildInitialItem(track)
            items.clear()
            items.add(item)
            index = 0
            position = 0L
            val url = "https://stream/${track.id}?quality=AUTO"
            ResolvedStreamMetadataRegistry.register(
                mediaId = track.id,
                qualityTier = "AUTO",
                provider = "youtube",
                nominalBitrateKbps = 160,
                streamUrl = url
            )
        }

        val player: Player = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java)
        ) { proxy, method, args ->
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
                "addListener" -> {
                    listeners.add(args!![0] as Player.Listener)
                    null
                }
                "removeListener" -> {
                    listeners.remove(args!![0] as Player.Listener)
                    null
                }
                "setMediaItem" -> {
                    if (onSetMediaItemThrow) throw RuntimeException("Simulated player.setMediaItem crash")
                    val item = args!![0] as MediaItem
                    val startPos = if (args.size > 1) args[1] as Long else 0L
                    items.clear()
                    items.add(item)
                    index = 0
                    position = startPos
                    onSetMediaItem(item, startPos)
                    null
                }
                "prepare" -> {
                    state = Player.STATE_READY
                    null
                }
                "play" -> {
                    playing = true
                    null
                }
                "pause" -> {
                    playing = false
                    null
                }
                "setPlayWhenReady" -> {
                    playing = args!![0] as Boolean
                    null
                }
                "seekTo" -> {
                    position = args!!.last() as Long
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
            private fun buildInitialItem(track: Track): MediaItem {
                val url = "https://stream/${track.id}?quality=AUTO"
                val hash = playbackUriHash(url)
                val extras = android.os.Bundle().apply {
                    putString(MediaControllerClient.EXTRA_PLAYBACK_URI_HASH, hash)
                    putString(MediaControllerClient.EXTRA_QUALITY_TIER, "AUTO")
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
