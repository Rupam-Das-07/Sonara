package com.example.sonara.data.stream

import com.example.sonara.core.error.SonaraException
import com.example.sonara.data.remote.backend.SonaraBackendClient
import com.example.sonara.domain.model.AudioQuality
import com.example.sonara.domain.model.SelectedAudioStream
import com.example.sonara.domain.model.StreamInfo
import com.example.sonara.domain.ports.YoutubeAudioExtractionPort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class StreamResolverImplAutoFallbackTest {

    private class MockBackendClient(
        var responseProducer: (String, AudioQuality, String, String, Int) -> Result<StreamInfo>
    ) : SonaraBackendClient() {
        val callCount = AtomicInteger(0)
        var lastTitle: String? = null
        var lastArtist: String? = null
        var lastDuration: Int? = null

        override suspend fun getStreamUrl(
            videoId: String,
            quality: AudioQuality,
            title: String,
            artist: String,
            durationSeconds: Int
        ): Result<StreamInfo> {
            callCount.incrementAndGet()
            lastTitle = title
            lastArtist = artist
            lastDuration = durationSeconds
            return responseProducer(videoId, quality, title, artist, durationSeconds)
        }
    }

    private class MockYoutubeExtractor(
        var responseProducer: (String, AudioQuality) -> Result<StreamInfo>
    ) : YoutubeAudioExtractionPort {
        val callCount = AtomicInteger(0)

        override suspend fun extractAudioStream(
            videoId: String,
            quality: AudioQuality
        ): Result<StreamInfo> {
            callCount.incrementAndGet()
            return responseProducer(videoId, quality)
        }
    }

    private fun mockNewPipeStream(videoId: String): StreamInfo {
        val identity = "1".repeat(64)
        return StreamInfo(
            trackId = videoId,
            streamUrl = "https://rr1.googlevideo.com/videoplayback?expire=1731945600&stream_identity=$identity",
            expiresAt = System.currentTimeMillis() + 3600_000L,
            format = "audio/webm",
            codec = "opus",
            bitrateKbps = 160,
            qualityTier = "STANDARD",
            provider = "youtube",
            selectedStream = SelectedAudioStream(
                identity = identity,
                formatId = "251",
                codec = "opus",
                mimeType = "audio/webm",
                isAudioOnly = true,
                bitrateKbps = 160
            )
        )
    }

    private fun mockBackendStream(videoId: String): StreamInfo {
        return StreamInfo(
            trackId = videoId,
            streamUrl = "https://backend.sonara.example/api/v1/stream/play?video_id=$videoId",
            expiresAt = System.currentTimeMillis() + 3600_000L,
            format = "audio/webm",
            codec = "opus",
            bitrateKbps = 160,
            qualityTier = "STANDARD",
            provider = "youtube"
        )
    }

    @Test
    fun `AUTO with NewPipe success returns on-device result and avoids backend call`() = runBlocking {
        val mockBackend = MockBackendClient { id, q, t, a, d ->
            Result.success(mockBackendStream(id))
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.success(mockNewPipeStream(id))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream("trackA", AudioQuality.AUTO, "Song Title", "Artist", 200)
        assertTrue(result.isSuccess)
        val stream = result.getOrThrow()
        assertEquals(1, mockExtractor.callCount.get())
        assertEquals(0, mockBackend.callCount.get())
        assertTrue(stream.streamUrl.contains("googlevideo.com"))
    }

    @Test
    fun `AUTO with NewPipe failure falls back to backend and returns backend stream`() = runBlocking {
        val mockBackend = MockBackendClient { id, q, t, a, d ->
            Result.success(mockBackendStream(id))
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.failure(SonaraException.ProviderUnavailableException("YouTube bot challenge 403"))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream("trackA", AudioQuality.AUTO, "Song Title", "Artist", 200)
        assertTrue(result.isSuccess)
        val stream = result.getOrThrow()
        assertEquals(1, mockExtractor.callCount.get())
        assertEquals(1, mockBackend.callCount.get())
        assertEquals("Song Title", mockBackend.lastTitle)
        assertEquals("Artist", mockBackend.lastArtist)
        assertEquals(200, mockBackend.lastDuration)
        assertTrue(stream.streamUrl.contains("backend.sonara.example"))
    }

    @Test
    fun `AUTO with NewPipe and backend failure returns meaningful combined error`() = runBlocking {
        val mockBackend = MockBackendClient { id, q, t, a, d ->
            Result.failure(SonaraException.NetworkException("Backend 502 Bad Gateway"))
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.failure(SonaraException.ProviderUnavailableException("Bot challenge HTTP 429"))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream("trackA", AudioQuality.AUTO)
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertNotNull(error)
        assertTrue(error is SonaraException.ProviderUnavailableException)
        assertTrue(error!!.message!!.contains("Bot challenge HTTP 429"))
        assertTrue(error.message!!.contains("Backend 502 Bad Gateway"))
        assertEquals(1, mockExtractor.callCount.get())
        assertEquals(1, mockBackend.callCount.get())
    }

    @Test
    fun `AUTO without injected extractor delegates directly to backend`() = runBlocking {
        val mockBackend = MockBackendClient { id, q, t, a, d ->
            Result.success(mockBackendStream(id))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = null
        )

        val result = resolver.resolveStream("trackA", AudioQuality.AUTO, "Song Title", "Artist", 180)
        assertTrue(result.isSuccess)
        assertEquals(1, mockBackend.callCount.get())
    }

    @Test
    fun `AUTO with NewPipe cancellation propagates without calling backend`() = runBlocking {
        val mockBackend = MockBackendClient { id, q, t, a, d ->
            Result.success(mockBackendStream(id))
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            throw CancellationException("Scope cancelled")
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        try {
            resolver.resolveStream("trackA", AudioQuality.AUTO)
            fail("Expected CancellationException")
        } catch (e: CancellationException) {
            assertEquals("Scope cancelled", e.message)
        }
        assertEquals(0, mockBackend.callCount.get())
    }

    @Test
    fun `AUTO with backend cancellation propagates immediately`() = runBlocking {
        val mockBackend = MockBackendClient { id, q, t, a, d ->
            throw CancellationException("Backend request cancelled")
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.failure(SonaraException.NetworkException("Extractor failed"))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        try {
            resolver.resolveStream("trackA", AudioQuality.AUTO)
            fail("Expected CancellationException")
        } catch (e: CancellationException) {
            assertEquals("Backend request cancelled", e.message)
        }
        assertEquals(1, mockExtractor.callCount.get())
        assertEquals(1, mockBackend.callCount.get())
    }

    @Test
    fun `concurrent identical AUTO requests perform in-flight deduplication`() = runBlocking {
        val mockBackend = MockBackendClient { id, q, t, a, d ->
            Result.success(mockBackendStream(id))
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.failure(SonaraException.NetworkException("Extractor failed"))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val deferreds = (1..5).map {
            async {
                resolver.resolveStream("trackConcurrent", AudioQuality.AUTO, "Title", "Artist", 120)
            }
        }
        val results = deferreds.awaitAll()
        results.forEach {
            assertTrue(it.isSuccess)
        }
        // Deduplicated: only 1 extractor call and 1 backend fallback call
        assertEquals(1, mockExtractor.callCount.get())
        assertEquals(1, mockBackend.callCount.get())
    }
}
