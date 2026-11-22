package com.example.sonara.playback.client

import androidx.media3.common.*
import com.example.sonara.domain.model.*
import com.example.sonara.domain.ports.StreamResolverPort
import com.example.sonara.domain.repository.DiscoveryRepository
import com.example.sonara.feature.player.PlayerViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class AudioQualityNextTransitionAdversarialTest {

    private class TestStreamUri(private val value: String) : android.net.TestUri() {
        override fun toString() = value
    }

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        ResolvedStreamMetadataRegistry.clear()
    }

    @After
    fun tearDown() {
        ResolvedStreamMetadataRegistry.clear()
        Dispatchers.resetMain()
    }

    // =========================================================================
    // Test A — Metadata refresh on tracksChanged
    // =========================================================================
    @Test
    fun `Test A - tracksChanged refreshes audioFormat for new track and never reuses previous format`() = runTest {
        ResolvedStreamMetadataRegistry.register(
            mediaId = "track_a",
            qualityTier = "STANDARD",
            provider = "youtube",
            nominalBitrateKbps = 160,
            selectedStream = youtubeSelectedStream(160),
            streamUrl = "https://audio.sonara/stream_a"
        )

        val player = AdversarialFakePlayer().apply {
            item = MediaItem.Builder().setMediaId("track_a").setUri(TestStreamUri("https://audio.sonara/stream_a")).build()
            tracks = AdversarialFakePlayer.audioTracks(Format.NO_VALUE, MimeTypes.AUDIO_OPUS)
        }
        val client = MediaControllerClient(scope = backgroundScope)
        try {
            client.handleConnectionSuccess(player.proxy)
            assertEquals("track_a", client.controllerState.value.audioFormat?.mediaId)
            assertEquals(160, client.controllerState.value.audioFormat?.bitrateKbps)

            // Step 1: Transition to Track B begins. Tracks not yet resolved for B.
            player.item = MediaItem.Builder().setMediaId("track_b").setUri(TestStreamUri("https://audio.sonara/stream_b")).build()
            player.fireMediaItemTransition(player.item, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)

            // Format must be cleared during transition to avoid leaking Track A's metadata.
            assertNull(client.controllerState.value.audioFormat)

            // Step 2: Metadata for Track B becomes available and ExoPlayer dispatches onTracksChanged.
            ResolvedStreamMetadataRegistry.register(
                mediaId = "track_b",
                qualityTier = "STANDARD",
                provider = "youtube",
                nominalBitrateKbps = 137,
                selectedStream = youtubeSelectedStream(137),
                streamUrl = "https://audio.sonara/stream_b"
            )
            player.fireTracksChanged(AdversarialFakePlayer.audioTracks(Format.NO_VALUE, MimeTypes.AUDIO_OPUS))

            // Step 3: Track B's format is published with its own identity and bitrate.
            assertNotNull(client.controllerState.value.audioFormat)
            assertEquals("track_b", client.controllerState.value.audioFormat?.mediaId)
            assertEquals(137, client.controllerState.value.audioFormat?.bitrateKbps)
        } finally {
            client.disconnect()
        }
    }

    // =========================================================================
    // Test B — STATE_READY recovery (Preloaded / Gapless)
    // =========================================================================
    @Test
    fun `Test B - gapless transition recovers format at STATE_READY even without another onTracksChanged`() = runTest {
        val player = AdversarialFakePlayer().apply {
            item = MediaItem.Builder().setMediaId("track_a").setUri(TestStreamUri("https://audio.sonara/stream_a")).build()
            tracks = AdversarialFakePlayer.audioTracks(Format.NO_VALUE, MimeTypes.AUDIO_OPUS)
        }
        val client = MediaControllerClient(scope = backgroundScope)
        try {
            client.handleConnectionSuccess(player.proxy)

            // Transition to Track B: onMediaItemTransition clears previous format
            player.item = MediaItem.Builder().setMediaId("track_b").setUri(TestStreamUri("https://audio.sonara/stream_b")).build()
            player.fireMediaItemTransition(player.item, Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
            assertNull(client.controllerState.value.audioFormat)

            // Register Track B metadata
            ResolvedStreamMetadataRegistry.register(
                mediaId = "track_b",
                qualityTier = "STANDARD",
                provider = "youtube",
                nominalBitrateKbps = 160,
                selectedStream = youtubeSelectedStream(160),
                streamUrl = "https://audio.sonara/stream_b"
            )

            // Simulate gapless: DO NOT fire onTracksChanged. Player enters STATE_READY.
            player.playbackState = Player.STATE_READY
            player.firePlaybackStateChanged(Player.STATE_READY)

            // Format must be successfully recovered at STATE_READY
            assertNotNull(client.controllerState.value.audioFormat)
            assertEquals("track_b", client.controllerState.value.audioFormat?.mediaId)
            assertEquals(160, client.controllerState.value.audioFormat?.bitrateKbps)
        } finally {
            client.disconnect()
        }
    }

    // =========================================================================
    // Test C — Late metadata registration
    // =========================================================================
    @Test
    fun `Test C - late metadata registration automatically updates active format without user intervention`() = runTest {
        val player = AdversarialFakePlayer().apply {
            item = MediaItem.Builder().setMediaId("track_late").setUri(TestStreamUri("https://audio.sonara/stream_late")).build()
            tracks = AdversarialFakePlayer.audioTracks(Format.NO_VALUE, MimeTypes.AUDIO_OPUS)
            playbackState = Player.STATE_READY
        }
        val client = MediaControllerClient(scope = backgroundScope)
        try {
            client.handleConnectionSuccess(player.proxy)

            // Initially, registry has NO metadata for track_late -> format is null ("Quality unavailable")
            assertNull(client.controllerState.value.audioFormat)

            // Background resolution completes shortly afterwards and registers metadata
            ResolvedStreamMetadataRegistry.register(
                mediaId = "track_late",
                qualityTier = "STANDARD",
                provider = "youtube",
                nominalBitrateKbps = 160,
                selectedStream = youtubeSelectedStream(160),
                streamUrl = "https://audio.sonara/stream_late"
            )

            // Client must have automatically observed the registration and updated format
            assertNotNull(client.controllerState.value.audioFormat)
            assertEquals("track_late", client.controllerState.value.audioFormat?.mediaId)
            assertEquals(160, client.controllerState.value.audioFormat?.bitrateKbps)
        } finally {
            client.disconnect()
        }
    }

    // =========================================================================
    // Test D — PlayerViewModel propagation
    // =========================================================================
    @Test
    fun `Test D - PlayerViewModel expandedAudioFormat emits correct format for new track and blocks stale leakage`() = runTest(testDispatcher) {
        val formatClient = object : MediaControllerClient() {
            fun publish(track: Track, format: PlaybackAudioFormat?, connected: Boolean = true) {
                _controllerState.value = MediaControllerState(
                    isConnected = connected,
                    currentMediaItem = MediaItem.Builder().setMediaId(track.id).build(),
                    playbackState = Player.STATE_READY,
                    audioFormat = format
                )
            }
            override fun playTrack(track: Track, streamUrl: String, generation: Long) = publish(track, null)
            override fun pause() = Unit
        }

        val trackA = Track("track_a", "Song A", "Artist")
        val trackB = Track("track_b", "Song B", "Artist")
        val resolver = object : StreamResolverPort {
            override fun clearCache() = Unit
            override suspend fun resolveStream(trackId: String, quality: AudioQuality): Result<StreamInfo> =
                Result.success(StreamInfo(trackId, "https://stream/$trackId", bitrateKbps = 160))
        }
        val emptyDiscovery = object : DiscoveryRepository {
            override suspend fun getFeaturedArtists() = Result.success(emptyList<FeaturedArtist>())
            override suspend fun getArtistCatalog(artistId: String, artistName: String) = Result.success(ArtistCatalog())
            override suspend fun getPlaylists() = Result.success(emptyList<PlaylistSummary>())
            override suspend fun getPlaylistDetail(playlistId: String): Result<PlaylistDetail> = Result.failure(Exception("unused"))
            override suspend fun getQuickPicks(refresh: Boolean) = Result.success(emptyList<Track>())
            override suspend fun getRelatedTracks(seedVideoId: String) = Result.success(emptyList<Track>())
        }

        val viewModel = PlayerViewModel(
            client = formatClient,
            discoveryRepository = emptyDiscovery,
            streamResolverPort = resolver,
            ioDispatcher = testDispatcher
        )

        backgroundScope.launch(testDispatcher) { viewModel.expandedAudioFormat.collect {} }

        // Initial Track A state
        formatClient.publish(trackA, PlaybackAudioFormat(trackA.id, 320_000, MimeTypes.AUDIO_AAC))
        testScheduler.runCurrent()
        assertEquals("track_a", viewModel.expandedAudioFormat.value?.mediaId)
        assertEquals(320, viewModel.expandedAudioFormat.value?.bitrateKbps)

        // Advance to Track B: transitional state active
        viewModel.playTrack(trackB)
        testScheduler.runCurrent()
        // During transition to Track B, stale Track A format must NEVER leak
        assertNull(viewModel.expandedAudioFormat.value)

        // Controller publishes Track B format
        formatClient.publish(trackB, PlaybackAudioFormat(trackB.id, 160_000, MimeTypes.AUDIO_OPUS))
        testScheduler.runCurrent()

        assertEquals("track_b", viewModel.expandedAudioFormat.value?.mediaId)
        assertEquals(160, viewModel.expandedAudioFormat.value?.bitrateKbps)
    }

    // =========================================================================
    // Test E — Registry lookup without selectedStream (SoundCloud / JioSaavn)
    // =========================================================================
    @Test
    fun `Test E - SoundCloud and JioSaavn registry lookup succeeds when selectedStream is null`() {
        val streamUrl = "https://cf-media.sndcdn.com/stream/track_sc"
        val expectedHash = playbackUriHash(streamUrl)

        ResolvedStreamMetadataRegistry.register(
            mediaId = "track_sc",
            qualityTier = "STANDARD",
            provider = "soundcloud",
            nominalBitrateKbps = 160,
            selectedStream = null,
            streamUrl = streamUrl
        )

        // Lookup with matching URI hash must succeed
        val metadata = ResolvedStreamMetadataRegistry.forPlayback("track_sc", expectedHash)
        assertNotNull(metadata)
        assertEquals("track_sc", metadata?.mediaId)
        assertEquals("STANDARD", metadata?.qualityTier)
        assertEquals("soundcloud", metadata?.provider)
        assertEquals(160, metadata?.nominalBitrateKbps)
        assertNull(metadata?.selectedStream)

        // Verify PlaybackAudioFormat recognizes SoundCloud trusted nominal bitrate from this metadata
        val tracks = AdversarialFakePlayer.audioTracks(Format.NO_VALUE, MimeTypes.AUDIO_AAC)
        val format = PlaybackAudioFormat.fromTracks(
            mediaId = "track_sc",
            tracks = tracks,
            resolvedTier = metadata?.qualityTier,
            resolvedProvider = metadata?.provider,
            nominalBitrateKbps = metadata?.nominalBitrateKbps,
            selectedStream = metadata?.selectedStream
        )
        assertNotNull(format)
        assertEquals(160, format?.bitrateKbps)
        assertEquals("AAC", format?.codecLabel)
    }

    // =========================================================================
    // Test F — Rapid Next
    // =========================================================================
    @Test
    fun `Test F - rapid Next transitions drop late metadata registrations for previous tracks`() = runTest {
        val player = AdversarialFakePlayer().apply {
            item = MediaItem.Builder().setMediaId("track_c").setUri(TestStreamUri("https://audio.sonara/stream_c")).build()
            tracks = AdversarialFakePlayer.audioTracks(Format.NO_VALUE, MimeTypes.AUDIO_OPUS)
            playbackState = Player.STATE_READY
        }
        val client = MediaControllerClient(scope = backgroundScope)
        try {
            client.handleConnectionSuccess(player.proxy)

            // Register metadata for Track C
            ResolvedStreamMetadataRegistry.register(
                mediaId = "track_c",
                qualityTier = "STANDARD",
                provider = "youtube",
                nominalBitrateKbps = 160,
                selectedStream = youtubeSelectedStream(160),
                streamUrl = "https://audio.sonara/stream_c"
            )
            assertEquals("track_c", client.controllerState.value.audioFormat?.mediaId)

            // Adversarial condition: late registration arrives for superseded Track B
            ResolvedStreamMetadataRegistry.register(
                mediaId = "track_b",
                qualityTier = "STANDARD",
                provider = "youtube",
                nominalBitrateKbps = 137,
                selectedStream = youtubeSelectedStream(137),
                streamUrl = "https://audio.sonara/stream_b"
            )

            // Track C must NOT be overwritten by late Track B
            assertEquals("track_c", client.controllerState.value.audioFormat?.mediaId)
            assertEquals(160, client.controllerState.value.audioFormat?.bitrateKbps)
        } finally {
            client.disconnect()
        }
    }

    // =========================================================================
    // Test G — Natural auto-advance
    // =========================================================================
    @Test
    fun `Test G - natural completion and auto-advance recovers format for next track`() = runTest {
        ResolvedStreamMetadataRegistry.register(
            mediaId = "track_next",
            qualityTier = "STANDARD",
            provider = "youtube",
            nominalBitrateKbps = 160,
            selectedStream = youtubeSelectedStream(160),
            streamUrl = "https://audio.sonara/stream_next"
        )

        val player = AdversarialFakePlayer().apply {
            item = MediaItem.Builder().setMediaId("track_first").setUri(TestStreamUri("https://audio.sonara/stream_first")).build()
            tracks = AdversarialFakePlayer.audioTracks(Format.NO_VALUE, MimeTypes.AUDIO_OPUS)
        }
        val client = MediaControllerClient(scope = backgroundScope)
        try {
            client.handleConnectionSuccess(player.proxy)

            // Song completes naturally -> MEDIA_ITEM_TRANSITION_REASON_AUTO
            player.item = MediaItem.Builder().setMediaId("track_next").setUri(TestStreamUri("https://audio.sonara/stream_next")).build()
            player.fireMediaItemTransition(player.item, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            player.fireTracksChanged(AdversarialFakePlayer.audioTracks(Format.NO_VALUE, MimeTypes.AUDIO_OPUS))

            assertEquals("track_next", client.controllerState.value.audioFormat?.mediaId)
            assertEquals(160, client.controllerState.value.audioFormat?.bitrateKbps)
        } finally {
            client.disconnect()
        }
    }

    // =========================================================================
    // Test H — Stream refresh
    // =========================================================================
    @Test
    fun `Test H - refreshed stream URL cannot reuse old stream descriptor when hash mismatches`() {
        val oldUrl = "https://audio.sonara/old_url"
        val newUrl = "https://audio.sonara/new_url"

        ResolvedStreamMetadataRegistry.register(
            mediaId = "track_refresh",
            qualityTier = "STANDARD",
            provider = "youtube",
            nominalBitrateKbps = 160,
            selectedStream = youtubeSelectedStream(160),
            streamUrl = oldUrl
        )

        // Lookup with new URL hash must return null (cannot reuse old stream descriptor)
        val lookupWithNewHash = ResolvedStreamMetadataRegistry.forPlayback("track_refresh", playbackUriHash(newUrl))
        assertNull(lookupWithNewHash)

        // Once new URL is registered, lookup with new hash succeeds
        ResolvedStreamMetadataRegistry.register(
            mediaId = "track_refresh",
            qualityTier = "STANDARD",
            provider = "youtube",
            nominalBitrateKbps = 137,
            selectedStream = youtubeSelectedStream(137),
            streamUrl = newUrl
        )
        val refreshedLookup = ResolvedStreamMetadataRegistry.forPlayback("track_refresh", playbackUriHash(newUrl))
        assertNotNull(refreshedLookup)
        assertEquals(137, refreshedLookup?.nominalBitrateKbps)
    }

    // =========================================================================
    // Test I — Honest missing metadata
    // =========================================================================
    @Test
    fun `Test I - genuinely missing or zero bitrate metadata fails closed without fabricating values`() = runTest {
        val player = AdversarialFakePlayer().apply {
            item = MediaItem.Builder().setMediaId("track_missing").setUri(TestStreamUri("https://audio.sonara/stream_missing")).build()
            // Track with missing average bitrate and no registry entry
            tracks = AdversarialFakePlayer.audioTracks(Format.NO_VALUE, MimeTypes.AUDIO_OPUS)
            playbackState = Player.STATE_READY
        }
        val client = MediaControllerClient(scope = backgroundScope)
        try {
            client.handleConnectionSuccess(player.proxy)
            assertNull(client.controllerState.value.audioFormat)

            // Register with 0 / negative bitrate
            ResolvedStreamMetadataRegistry.register(
                mediaId = "track_missing",
                qualityTier = "STANDARD",
                provider = "youtube",
                nominalBitrateKbps = 0,
                selectedStream = null,
                streamUrl = "https://audio.sonara/stream_missing"
            )

            // Must still fail closed to null (honest presentation: "Quality unavailable")
            assertNull(client.controllerState.value.audioFormat)
        } finally {
            client.disconnect()
        }
    }

    // =========================================================================
    // Property Test — Invariant: format mediaId strictly equals currentMediaItem
    // =========================================================================
    @Test
    fun `Property Test - controllerState audioFormat always strictly matches currentMediaItem mediaId`() = runTest {
        val player = AdversarialFakePlayer()
        val client = MediaControllerClient(scope = backgroundScope)
        try {
            client.handleConnectionSuccess(player.proxy)

            val trackIds = (1..20).map { "prop_track_$it" }
            for (id in trackIds) {
                val streamUrl = "https://audio.sonara/$id"
                ResolvedStreamMetadataRegistry.register(
                    mediaId = id,
                    qualityTier = "STANDARD",
                    provider = "youtube",
                    nominalBitrateKbps = 160,
                    selectedStream = youtubeSelectedStream(160),
                    streamUrl = streamUrl
                )
                player.item = MediaItem.Builder().setMediaId(id).setUri(TestStreamUri(streamUrl)).build()
                player.fireMediaItemTransition(player.item, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
                player.fireTracksChanged(AdversarialFakePlayer.audioTracks(Format.NO_VALUE, MimeTypes.AUDIO_OPUS))

                val format = client.controllerState.value.audioFormat
                val currentId = client.controllerState.value.currentMediaItem?.mediaId
                if (format != null) {
                    assertEquals("Invariant violation: format.mediaId must match currentMediaItem.mediaId", currentId, format.mediaId)
                    assertTrue("Invariant violation: bitrateKbps must be positive", format.bitrateKbps > 0)
                }
            }
        } finally {
            client.disconnect()
        }
    }

    // =========================================================================
    // Helper FakePlayer for adversarial testing
    // =========================================================================
    private class AdversarialFakePlayer {
        var item: MediaItem? = MediaItem.Builder().setMediaId("initial").build()
        var tracks = audioTracks(320_000)
        var playbackState = Player.STATE_READY
        var isPlaying = true
        var error: PlaybackException? = null
        val listeners = mutableListOf<Player.Listener>()

        val proxy: Player = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java)
        ) { _, method, args ->
            when (method.name) {
                "addListener" -> { listeners.add(args!![0] as Player.Listener); null }
                "getCurrentMediaItem" -> item
                "getCurrentTracks" -> tracks
                "getPlaybackState" -> playbackState
                "isPlaying" -> isPlaying
                "getPlayerError" -> error
                "getVideoSize" -> VideoSize.UNKNOWN
                "getDuration" -> 180_000L
                "getCurrentPosition" -> 5000L
                "getTrackSelectionParameters" -> TrackSelectionParameters.DEFAULT_WITHOUT_CONTEXT
                "setTrackSelectionParameters" -> null
                else -> when (method.returnType) {
                    Boolean::class.javaPrimitiveType -> false
                    Int::class.javaPrimitiveType -> 0
                    Long::class.javaPrimitiveType -> 0L
                    Float::class.javaPrimitiveType -> 0f
                    else -> null
                }
            }
        } as Player

        fun fireMediaItemTransition(newItem: MediaItem?, reason: Int) {
            listeners.forEach { it.onMediaItemTransition(newItem, reason) }
            fireEvents(Player.EVENT_MEDIA_ITEM_TRANSITION)
        }

        fun fireTracksChanged(newTracks: Tracks) {
            tracks = newTracks
            listeners.forEach { it.onTracksChanged(newTracks) }
            fireEvents(Player.EVENT_TRACKS_CHANGED)
        }

        fun firePlaybackStateChanged(state: Int) {
            playbackState = state
            listeners.forEach { it.onPlaybackStateChanged(state) }
            fireEvents(Player.EVENT_PLAYBACK_STATE_CHANGED)
        }

        fun fireEvents(vararg eventFlags: Int) {
            val builder = FlagSet.Builder()
            eventFlags.forEach { builder.add(it) }
            val events = Player.Events(builder.build())
            listeners.forEach { it.onEvents(proxy, events) }
        }

        companion object {
            fun audioTracks(bitrate: Int, mime: String = MimeTypes.AUDIO_AAC) = Tracks(
                listOf(
                    Tracks.Group(
                        TrackGroup(Format.Builder().setSampleMimeType(mime).setAverageBitrate(bitrate).build()),
                        false,
                        intArrayOf(C.FORMAT_HANDLED),
                        booleanArrayOf(true)
                    )
                )
            )
        }
    }
}
