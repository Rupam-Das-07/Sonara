package com.example.sonara.feature.player

import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import com.example.sonara.domain.model.*
import com.example.sonara.domain.ports.StreamResolverPort
import com.example.sonara.domain.repository.DiscoveryRepository
import com.example.sonara.playback.client.MediaControllerClient
import com.example.sonara.playback.client.MediaControllerState
import com.example.sonara.playback.client.PlaybackAudioFormat
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExpandedAudioFormatTest {
    private val dispatcher = StandardTestDispatcher()
    private val a = Track("a", "A", "Artist")
    private val b = Track("b", "B", "Artist")
    private val client = FormatClient()
    private val resolution = CompletableDeferred<Result<StreamInfo>>()
    private lateinit var viewModel: PlayerViewModel

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        client.publish(a, PlaybackAudioFormat(a.id, 320_000, MimeTypes.AUDIO_AAC))
        viewModel = PlayerViewModel(client, EmptyDiscovery, object : StreamResolverPort {
            override fun clearCache() = Unit
            override suspend fun resolveStream(trackId: String, quality: AudioQuality) = resolution.await()
        }, ioDispatcher = dispatcher)
    }

    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun `expanded flow observes format changes without changing shared MiniPlayer state`() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.expandedAudioFormat.collect {} }
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        val miniPlayerState = viewModel.uiState.value
        assertEquals(AudioQuality.VERY_HIGH, viewModel.expandedAudioFormat.value?.quality)
        client.publish(a, PlaybackAudioFormat(a.id, 128_000, MimeTypes.AUDIO_AAC))
        runCurrent()
        assertEquals(AudioQuality.HIGH, viewModel.expandedAudioFormat.value?.quality)
        assertEquals(128, viewModel.expandedAudioFormat.value?.bitrateKbps)
        assertEquals(miniPlayerState, viewModel.uiState.value)
    }

    @Test fun `new track clears old quality and resolved URL alone supplies no bitrate`() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.expandedAudioFormat.collect {} }
        runCurrent()
        assertNotNull(viewModel.expandedAudioFormat.value)
        viewModel.playTrack(b)
        runCurrent()
        assertNull(viewModel.expandedAudioFormat.value)
        resolution.complete(Result.success(StreamInfo(b.id, "https://example.test/b", bitrateKbps = 320)))
        runCurrent()
        assertNull(viewModel.expandedAudioFormat.value)
        client.publish(b, PlaybackAudioFormat(b.id, 160_000, MimeTypes.AUDIO_OPUS))
        runCurrent()
        assertEquals(AudioQuality.HIGH, viewModel.expandedAudioFormat.value?.quality)
        assertEquals(160, viewModel.expandedAudioFormat.value?.bitrateKbps)
    }

    @Test fun `failed resolution cannot leave previous track quality visible`() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.expandedAudioFormat.collect {} }
        runCurrent()
        viewModel.playTrack(b)
        runCurrent()
        resolution.complete(Result.failure(IllegalStateException("Resolution failed")))
        runCurrent()
        assertNull(viewModel.expandedAudioFormat.value)
        client.publish(a, PlaybackAudioFormat(a.id, 320_000, MimeTypes.AUDIO_AAC))
        runCurrent()
        assertNull(viewModel.expandedAudioFormat.value)
    }

    @Test fun `re-resolving same track hides its old format too`() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.expandedAudioFormat.collect {} }
        runCurrent()
        viewModel.playTrack(a)
        runCurrent()
        assertNull(viewModel.expandedAudioFormat.value)
        resolution.complete(Result.success(StreamInfo(a.id, "https://example.test/fresh")))
        runCurrent()
        assertNull(viewModel.expandedAudioFormat.value)
        client.publish(a, PlaybackAudioFormat(a.id, 128_000, MimeTypes.AUDIO_AAC))
        runCurrent()
        assertEquals(128, viewModel.expandedAudioFormat.value?.bitrateKbps)
    }

    @Test fun `stale format identity and disconnected state cannot leak bitrate`() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.expandedAudioFormat.collect {} }
        runCurrent()
        client.publish(b, PlaybackAudioFormat(a.id, 320_000, MimeTypes.AUDIO_AAC))
        runCurrent()
        assertNull(viewModel.expandedAudioFormat.value)
        client.publish(b, PlaybackAudioFormat(b.id, 160_000, MimeTypes.AUDIO_OPUS), connected = false)
        runCurrent()
        assertNull(viewModel.expandedAudioFormat.value)
    }

    @Test fun `restored selection has no quality until its active stream is known`() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.expandedAudioFormat.collect {} }
        runCurrent()
        viewModel.restoreTrack(b)
        runCurrent()
        assertNull(viewModel.expandedAudioFormat.value)
    }

    @Test fun `non-nominal bitrates expose technical telemetry with null quality tier`() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.expandedAudioFormat.collect {} }
        runCurrent()
        // 328 kbps AAC
        client.publish(a, PlaybackAudioFormat(a.id, 328_000, MimeTypes.AUDIO_AAC))
        runCurrent()
        val format328 = viewModel.expandedAudioFormat.value
        assertNotNull(format328)
        assertNull(format328?.quality)
        assertEquals(328, format328?.bitrateKbps)
        assertEquals("AAC", format328?.codecLabel)

        // 346 kbps AAC
        client.publish(a, PlaybackAudioFormat(a.id, 346_000, MimeTypes.AUDIO_AAC))
        runCurrent()
        val format346 = viewModel.expandedAudioFormat.value
        assertNotNull(format346)
        assertNull(format346?.quality)
        assertEquals(346, format346?.bitrateKbps)
        assertEquals("AAC", format346?.codecLabel)

        // 321 kbps AAC (within 320 +/- 1 kbps container rounding tolerance)
        client.publish(a, PlaybackAudioFormat(a.id, 320_800, MimeTypes.AUDIO_AAC))
        runCurrent()
        val format321 = viewModel.expandedAudioFormat.value
        assertNotNull(format321)
        assertEquals(AudioQuality.VERY_HIGH, format321?.quality)
        assertEquals(321, format321?.bitrateKbps)
        assertEquals("AAC", format321?.codecLabel)
    }

    @Test fun `authoritative selected-stream metadata propagates VERY_HIGH tier with measured 328 kbps`() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.expandedAudioFormat.collect {} }
        runCurrent()
        client.publish(
            a,
            PlaybackAudioFormat(
                mediaId = a.id,
                averageBitrateBps = 328_000,
                sampleMimeType = MimeTypes.AUDIO_AAC,
                resolvedTier = "VERY_HIGH",
                resolvedProvider = "jiosaavn",
                nominalBitrateKbps = 320
            )
        )
        runCurrent()
        val format = viewModel.expandedAudioFormat.value
        assertNotNull(format)
        assertEquals(AudioQuality.VERY_HIGH, format?.quality)
        assertEquals(328, format?.bitrateKbps)
        assertEquals("AAC", format?.codecLabel)
    }

    @Test fun `AUTO resolved bitrate survives view model projection without a Media3 average`() = runTest(dispatcher) {
        backgroundScope.launch { viewModel.expandedAudioFormat.collect {} }
        runCurrent()
        client.publish(a, PlaybackAudioFormat(a.id, -1, MimeTypes.AUDIO_OPUS, "STANDARD", "youtube", 137,
            com.example.sonara.playback.client.youtubeSelectedStream()))
        runCurrent()
        assertEquals(137, viewModel.expandedAudioFormat.value?.bitrateKbps)
        assertNull(viewModel.expandedAudioFormat.value?.quality)
    }

    private class FormatClient : MediaControllerClient() {
        fun publish(track: Track, format: PlaybackAudioFormat?, connected: Boolean = true) {
            _controllerState.value = MediaControllerState(
                isConnected = connected, currentMediaItem = MediaItem.Builder().setMediaId(track.id).build(),
                playbackState = Player.STATE_READY, audioFormat = format
            )
        }
        override fun playTrack(track: Track, streamUrl: String, generation: Long) = publish(track, null)
        override fun pause() = Unit
    }

    private object EmptyDiscovery : DiscoveryRepository {
        override suspend fun getFeaturedArtists() = Result.success(emptyList<FeaturedArtist>())
        override suspend fun getArtistCatalog(artistId: String, artistName: String) = Result.success(ArtistCatalog())
        override suspend fun getPlaylists() = Result.success(emptyList<PlaylistSummary>())
        override suspend fun getPlaylistDetail(playlistId: String): Result<PlaylistDetail> = Result.failure(Exception("unused"))
        override suspend fun getQuickPicks(refresh: Boolean) = Result.success(emptyList<Track>())
        override suspend fun getRelatedTracks(seedVideoId: String) = Result.success(emptyList<Track>())
    }
}
