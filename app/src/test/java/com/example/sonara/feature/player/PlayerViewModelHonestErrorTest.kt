package com.example.sonara.feature.player

import androidx.media3.common.Player
import com.example.sonara.core.error.SonaraException
import com.example.sonara.domain.model.AudioQuality
import com.example.sonara.domain.model.DownloadInfo
import com.example.sonara.domain.model.DownloadWithTrack
import com.example.sonara.domain.model.PlaybackOrigin
import com.example.sonara.domain.model.StreamInfo
import com.example.sonara.domain.model.Track
import com.example.sonara.domain.ports.StreamResolverPort
import com.example.sonara.domain.repository.DiscoveryRepository
import com.example.sonara.domain.repository.DownloadRepository
import com.example.sonara.domain.model.ArtistCatalog
import com.example.sonara.domain.model.FeaturedArtist
import com.example.sonara.domain.model.PlaylistDetail
import com.example.sonara.domain.model.PlaylistSummary
import com.example.sonara.playback.client.MediaControllerClient
import com.example.sonara.playback.client.MediaControllerState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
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

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelHonestErrorTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private lateinit var fakeClient: FakeControllerClient
    private lateinit var fakeDiscovery: FakeDiscoveryRepo
    private lateinit var fakeResolver: ControllableStreamResolver

    private val song1 = Track(id = "song1", title = "Tum Hi Ho", artist = "Arijit Singh", album = "Aashiqui 2", artworkUrl = "https://art/1.jpg")
    private val song2 = Track(id = "song2", title = "Channa Mereya", artist = "Arijit Singh", album = "ADHM", artworkUrl = "https://art/2.jpg")

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeClient = FakeControllerClient()
        fakeDiscovery = FakeDiscoveryRepo()
        fakeResolver = ControllableStreamResolver()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): PlayerViewModel {
        return PlayerViewModel(
            client = fakeClient,
            discoveryRepository = fakeDiscovery,
            streamResolverPort = fakeResolver,
            ioDispatcher = testDispatcher
        )
    }

    @Test
    fun `resolution failure leaves truthful idle error state with formatted message and isPlaying false`() = testScope.runTest {
        fakeResolver.resultForId["song1"] = Result.failure(
            SonaraException.ProviderUnavailableException("Stream resolution failed across all providers: HTTP 502")
        )
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.playTrack(song1)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("song1", state.trackId)
        assertEquals("Tum Hi Ho", state.trackTitle)
        assertEquals("Arijit Singh", state.artistName)
        assertEquals("https://art/1.jpg", state.artworkUrl)
        assertFalse(state.isPlaying)
        assertFalse(state.isBuffering)
        assertEquals(Player.STATE_IDLE, state.playbackState)
        assertNotNull(state.errorMessage)
        assertEquals("Stream resolution failed across all providers: HTTP 502", state.errorMessage)
        assertEquals(0, fakeClient.playTrackCount)
    }

    @Test
    fun `selected track metadata remains visible during resolution failure without falsely projecting STATE_READY`() = testScope.runTest {
        fakeResolver.resultForId["song1"] = Result.failure(
            SonaraException.NetworkException("Read timeout after 6000ms")
        )
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.playTrack(song1)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Tum Hi Ho", state.effectiveTitle)
        assertEquals(Player.STATE_IDLE, state.playbackState)
        assertFalse(state.isPlaying)
        assertNotNull(state.errorMessage)
        assertEquals("Read timeout after 6000ms", state.errorMessage)
    }

    @Test
    fun `new track selection immediately clears previous error message`() = testScope.runTest {
        fakeResolver.resultForId["song1"] = Result.failure(SonaraException.NotFoundException("Track not found"))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.playTrack(song1)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.errorMessage)

        fakeResolver.resultForId["song2"] = Result.success(
            StreamInfo("song2", "https://stream/2", 0L, "audio/webm", "opus", 160, "STANDARD", "youtube")
        )
        viewModel.playTrack(song2)
        testScheduler.runCurrent()

        // Error message must be cleared immediately upon new selection
        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals("song2", viewModel.uiState.value.trackId)

        advanceUntilIdle()
        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals(1, fakeClient.playTrackCount)
    }

    @Test
    fun `play initiates fresh retry when in error state clearing error and requesting resolution`() = testScope.runTest {
        fakeResolver.resultForId["song1"] = Result.failure(
            SonaraException.ProviderUnavailableException("Temporary extractor failure")
        )
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.playTrack(song1)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.errorMessage)
        assertEquals(0, fakeClient.playTrackCount)

        // Fix resolution for the retry attempt
        fakeResolver.resultForId["song1"] = Result.success(
            StreamInfo("song1", "https://stream/1", 0L, "audio/webm", "opus", 160, "STANDARD", "youtube")
        )

        // User taps Play to retry
        viewModel.play()
        testScheduler.runCurrent()
        assertNull(viewModel.uiState.value.errorMessage)

        advanceUntilIdle()
        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals(1, fakeClient.playTrackCount)
        assertEquals("song1", fakeClient.lastPlayedTrack?.id)
    }

    @Test
    fun `stale failed callback from older generation cannot overwrite newer selection`() = testScope.runTest {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        // Select song1, but resolver takes long
        fakeResolver.resultForId["song2"] = Result.success(
            StreamInfo("song2", "https://stream/2", 0L, "audio/webm", "opus", 160, "STANDARD", "youtube")
        )

        viewModel.playTrack(song1)
        // Before song1 resolves, user switches to song2
        viewModel.playTrack(song2)
        advanceUntilIdle()

        assertEquals("song2", viewModel.uiState.value.trackId)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun `formatUserFacingErrorMessage formats network not-found and provider errors accurately`() {
        val viewModel = createViewModel()
        val netErr = viewModel.formatUserFacingErrorMessage("Song", SonaraException.NetworkException("Timeout"))
        assertEquals("Timeout", netErr)

        val notFoundErr = viewModel.formatUserFacingErrorMessage("Song", SonaraException.NotFoundException("Missing"))
        assertEquals("Missing", notFoundErr)

        val providerErr = viewModel.formatUserFacingErrorMessage("Song", SonaraException.ProviderUnavailableException("502"))
        assertEquals("502", providerErr)

        val fallbackErr = viewModel.formatUserFacingErrorMessage("Song", RuntimeException())
        assertEquals("Failed to resolve stream for Song", fallbackErr)
    }

    @Test
    fun `playlist queue is fully preserved in exact order and size during failed-track retry`() = testScope.runTest {
        val songA = Track(id = "songA", title = "Track A", artist = "Artist", album = "Album")
        val songB = Track(id = "songB", title = "Track B", artist = "Artist", album = "Album")
        val songC = Track(id = "songC", title = "Track C", artist = "Artist", album = "Album")
        val songD = Track(id = "songD", title = "Track D", artist = "Artist", album = "Album")
        val playlist = listOf(songA, songB, songC, songD)

        fakeResolver.resultForId["songA"] = Result.failure(SonaraException.NetworkException("Timeout"))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        // Start playback with playlist queue from PLAYLIST origin
        viewModel.playTrack(songA, playlist, origin = PlaybackOrigin.PLAYLIST)
        advanceUntilIdle()

        // Verify resolution failed on Track A, but queue is intact
        assertNotNull(viewModel.uiState.value.errorMessage)
        assertEquals("songA", viewModel.queueEngine.currentTrack?.id)
        assertEquals(listOf("songB", "songC", "songD"), viewModel.queueEngine.upcomingQueue.map { it.id })
        assertEquals(listOf("songA", "songB", "songC", "songD"), viewModel.queueEngine.sessionSnapshot.map { it.id })
        assertEquals(PlaybackOrigin.PLAYLIST, viewModel.queueEngine.currentOrigin)

        // Fix Track A resolution for successful retry
        fakeResolver.resultForId["songA"] = Result.success(
            StreamInfo("songA", "https://stream/a", 0L, "audio/webm", "opus", 160, "STANDARD", "youtube")
        )

        // Press Play/Retry
        viewModel.play()
        advanceUntilIdle()

        // Verify Track A succeeded and error is cleared
        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals("songA", viewModel.uiState.value.trackId)
        assertEquals(1, fakeClient.playTrackCount)
        assertEquals("songA", fakeClient.lastPlayedTrack?.id)

        // VERIFY: Upcoming queue, session snapshot, and origin remain 100% UNCHANGED
        assertEquals(listOf("songB", "songC", "songD"), viewModel.queueEngine.upcomingQueue.map { it.id })
        assertEquals(listOf("songA", "songB", "songC", "songD"), viewModel.queueEngine.sessionSnapshot.map { it.id })
        assertEquals(PlaybackOrigin.PLAYLIST, viewModel.queueEngine.currentOrigin)
        assertEquals(3, viewModel.queueEngine.upcomingQueue.size)
    }

    @Test
    fun `playback origin is preserved across retry for distinct origins`() = testScope.runTest {
        val songA = Track(id = "songA", title = "Track A", artist = "Artist", album = "Album")
        val songB = Track(id = "songB", title = "Track B", artist = "Artist", album = "Album")

        val originsToTest = listOf(PlaybackOrigin.PLAYLIST, PlaybackOrigin.SEARCH_SONGS, PlaybackOrigin.LIKED_SONGS)
        for (testOrigin in originsToTest) {
            fakeResolver.resultForId["songA"] = Result.failure(SonaraException.ProviderUnavailableException("503"))
            val viewModel = createViewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }

            viewModel.playTrack(songA, listOf(songA, songB), origin = testOrigin)
            advanceUntilIdle()

            assertEquals(testOrigin, viewModel.queueEngine.currentOrigin)

            viewModel.play()
            testScheduler.runCurrent()

            assertEquals(testOrigin, viewModel.queueEngine.currentOrigin)
            assertEquals(listOf("songB"), viewModel.queueEngine.upcomingQueue.map { it.id })
        }
    }

    @Test
    fun `successful retry allows Next to advance to correct upcoming track without loss or duplication`() = testScope.runTest {
        val songA = Track(id = "songA", title = "Track A", artist = "Artist", album = "Album")
        val songB = Track(id = "songB", title = "Track B", artist = "Artist", album = "Album")
        val songC = Track(id = "songC", title = "Track C", artist = "Artist", album = "Album")
        val playlist = listOf(songA, songB, songC)

        // First attempt fails
        fakeResolver.resultForId["songA"] = Result.failure(SonaraException.NetworkException("Timeout"))
        fakeResolver.resultForId["songB"] = Result.success(
            StreamInfo("songB", "https://stream/b", 0L, "audio/webm", "opus", 160, "STANDARD", "youtube")
        )

        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.playTrack(songA, playlist, origin = PlaybackOrigin.PLAYLIST)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.errorMessage)

        // Fix Track A resolution for retry
        fakeResolver.resultForId["songA"] = Result.success(
            StreamInfo("songA", "https://stream/a", 0L, "audio/webm", "opus", 160, "STANDARD", "youtube")
        )

        // Retry Track A
        viewModel.play()
        advanceUntilIdle()

        // Track A is playing
        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals(1, fakeClient.playTrackCount)
        assertEquals("songA", fakeClient.lastPlayedTrack?.id)
        assertEquals(listOf("songB", "songC"), viewModel.queueEngine.upcomingQueue.map { it.id })

        // Press Next -> should advance to Track B
        viewModel.skipToNext()
        advanceUntilIdle()

        assertEquals(2, fakeClient.playTrackCount)
        assertEquals("songB", fakeClient.lastPlayedTrack?.id)
        assertEquals(listOf("songC"), viewModel.queueEngine.upcomingQueue.map { it.id })
        assertEquals("songA", viewModel.queueEngine.sessionBackStack.lastOrNull()?.id)
    }

    @Test
    fun `repeated failed retries preserve queue stability and session snapshot without duplicate entries`() = testScope.runTest {
        val songA = Track(id = "songA", title = "Track A", artist = "Artist", album = "Album")
        val songB = Track(id = "songB", title = "Track B", artist = "Artist", album = "Album")
        val playlist = listOf(songA, songB)

        fakeResolver.resultForId["songA"] = Result.failure(SonaraException.NetworkException("Connection reset"))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.playTrack(songA, playlist, origin = PlaybackOrigin.SEARCH_SONGS)
        advanceUntilIdle()

        // Repeat retry 4 times
        repeat(4) { attempt ->
            viewModel.play()
            advanceUntilIdle()

            assertNotNull(viewModel.uiState.value.errorMessage)
            assertEquals("songA", viewModel.queueEngine.currentTrack?.id)
            assertEquals(listOf("songB"), viewModel.queueEngine.upcomingQueue.map { it.id })
            assertEquals(listOf("songA", "songB"), viewModel.queueEngine.sessionSnapshot.map { it.id })
            assertEquals(PlaybackOrigin.SEARCH_SONGS, viewModel.queueEngine.currentOrigin)
            assertEquals(0, fakeClient.playTrackCount)
        }
    }

    @Test
    fun `standalone track retry works without manufacturing queue or corrupting state`() = testScope.runTest {
        val standalone = Track(id = "solo", title = "Single Track", artist = "Solo Artist", album = "")
        fakeResolver.resultForId["solo"] = Result.failure(SonaraException.NotFoundException("Not found"))

        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.playTrack(standalone, contextQueue = emptyList(), origin = PlaybackOrigin.SEARCH_SONGS)
        advanceUntilIdle()

        assertTrue(viewModel.queueEngine.upcomingQueue.isEmpty())
        assertEquals(listOf("solo"), viewModel.queueEngine.sessionSnapshot.map { it.id })
        assertEquals(PlaybackOrigin.SEARCH_SONGS, viewModel.queueEngine.currentOrigin)

        // Fix resolution and retry
        fakeResolver.resultForId["solo"] = Result.success(
            StreamInfo("solo", "https://stream/solo", 0L, "audio/webm", "opus", 160, "STANDARD", "youtube")
        )
        viewModel.play()
        advanceUntilIdle()

        assertEquals(1, fakeClient.playTrackCount)
        assertEquals("solo", fakeClient.lastPlayedTrack?.id)
        assertTrue(viewModel.queueEngine.upcomingQueue.isEmpty())
        assertEquals(listOf("solo"), viewModel.queueEngine.sessionSnapshot.map { it.id })
        assertEquals(PlaybackOrigin.SEARCH_SONGS, viewModel.queueEngine.currentOrigin)
    }

    @Test
    fun `selecting different track during in-flight retry prevents stale retry from overwriting newer track`() = testScope.runTest {
        val songA = Track(id = "songA", title = "Track A", artist = "Artist", album = "Album")
        val songB = Track(id = "songB", title = "Track B", artist = "Artist", album = "Album")

        fakeResolver.resultForId["songA"] = Result.failure(SonaraException.NetworkException("Timeout"))
        fakeResolver.resultForId["songB"] = Result.success(
            StreamInfo("songB", "https://stream/b", 0L, "audio/webm", "opus", 160, "STANDARD", "youtube")
        )

        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.playTrack(songA, listOf(songA, songB), origin = PlaybackOrigin.PLAYLIST)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.errorMessage)

        // Set songA to suspend on retry until explicitly completed
        val songADeferred = CompletableDeferred<Result<StreamInfo>>()
        fakeResolver.deferredForId["songA"] = songADeferred

        // User taps Play to retry songA
        viewModel.play()
        testScheduler.runCurrent()
        // songA is now in-flight buffering/resolving
        assertEquals("songA", viewModel.uiState.value.trackId)
        assertTrue(viewModel.uiState.value.isBuffering)
        assertEquals(0, fakeClient.playTrackCount)

        // Before songA finishes, user selects songB explicitly
        viewModel.playTrack(songB, listOf(songB), origin = PlaybackOrigin.SEARCH_SONGS)

        // Complete songA's deferred stream resolution in the background
        songADeferred.complete(Result.success(
            StreamInfo("songA", "https://stream/a", 0L, "audio/webm", "opus", 160, "STANDARD", "youtube")
        ))
        advanceUntilIdle()

        // Active track must be songB, and songB was played
        assertEquals("songB", viewModel.uiState.value.trackId)
        assertEquals("songB", fakeClient.lastPlayedTrack?.id)
        assertEquals(1, fakeClient.playTrackCount)
        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals(PlaybackOrigin.SEARCH_SONGS, viewModel.queueEngine.currentOrigin)
    }

    private class FakeControllerClient : MediaControllerClient(null) {
        val _state = MutableStateFlow(MediaControllerState(isConnected = true))
        override val controllerState: StateFlow<MediaControllerState> = _state.asStateFlow()

        var playTrackCount = 0
        var lastPlayedTrack: Track? = null
        var lastPlayedUrl: String? = null

        override fun playTrack(
            track: Track,
            streamUrl: String,
            generation: Long,
            mimeType: String?,
            qualityTier: String?,
            provider: String?,
            nominalBitrateKbps: Int?,
            selectedStream: com.example.sonara.domain.model.SelectedAudioStream?
        ) {
            playTrackCount++
            lastPlayedTrack = track
            lastPlayedUrl = streamUrl
            _state.value = _state.value.copy(
                currentMediaItem = androidx.media3.common.MediaItem.Builder()
                    .setMediaId(track.id)
                    .setMediaMetadata(
                        androidx.media3.common.MediaMetadata.Builder()
                            .setTitle(track.title)
                            .setArtist(track.artist)
                            .setArtworkUri(track.artworkUrl?.let { android.net.Uri.parse(it) })
                            .build()
                    )
                    .build(),
                playbackState = Player.STATE_READY,
                isPlaying = true
            )
        }

        override fun pause() {
            _state.value = _state.value.copy(isPlaying = false)
        }

        override fun play() {
            _state.value = _state.value.copy(isPlaying = true)
        }

        override fun currentMediaId(): String? = _state.value.currentMediaItem?.mediaId
    }

    private class ControllableStreamResolver : StreamResolverPort {
        val resultForId = mutableMapOf<String, Result<StreamInfo>>()
        val deferredForId = mutableMapOf<String, CompletableDeferred<Result<StreamInfo>>>()

        override fun clearCache() {}
        override suspend fun resolveStream(trackId: String, quality: AudioQuality): Result<StreamInfo> {
            val deferred = deferredForId[trackId]
            if (deferred != null) {
                return deferred.await()
            }
            return resultForId[trackId] ?: Result.failure(SonaraException.NotFoundException("Not found"))
        }

        override suspend fun resolveStream(
            trackId: String,
            quality: AudioQuality,
            title: String,
            artist: String,
            durationSeconds: Int
        ): Result<StreamInfo> = resolveStream(trackId, quality)
    }

    private class FakeDiscoveryRepo : DiscoveryRepository {
        override suspend fun getFeaturedArtists(): Result<List<FeaturedArtist>> = Result.success(emptyList())
        override suspend fun getArtistCatalog(artistId: String, artistName: String): Result<ArtistCatalog> = Result.success(ArtistCatalog())
        override suspend fun getPlaylists(): Result<List<PlaylistSummary>> = Result.success(emptyList())
        override suspend fun getPlaylistDetail(playlistId: String): Result<PlaylistDetail> = Result.failure(Exception("Not implemented"))
        override suspend fun getQuickPicks(refresh: Boolean): Result<List<Track>> = Result.success(emptyList())
        override suspend fun getRelatedTracks(seedVideoId: String): Result<List<Track>> = Result.success(emptyList())
    }
}
