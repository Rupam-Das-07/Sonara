package com.example.sonara.data.stream

import com.example.sonara.core.error.SonaraException
import com.example.sonara.data.remote.backend.SonaraBackendClient
import com.example.sonara.domain.model.AudioQuality
import com.example.sonara.domain.model.SelectedAudioStream
import com.example.sonara.domain.model.StreamInfo
import com.example.sonara.domain.ports.YoutubeAudioExtractionPort
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class StreamResolverImplHybridTest {

    private class MockBackendClient(
        var responseProducer: (String, AudioQuality) -> Result<StreamInfo>
    ) : SonaraBackendClient() {
        val callCount = AtomicInteger(0)

        override suspend fun getStreamUrl(
            videoId: String,
            quality: AudioQuality,
            title: String,
            artist: String,
            durationSeconds: Int
        ): Result<StreamInfo> {
            callCount.incrementAndGet()
            return responseProducer(videoId, quality)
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

    private fun mockNewPipeStreamInfo(videoId: String): StreamInfo {
        val identity = "a".repeat(64)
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

    private fun mockJioSaavnStreamInfo(videoId: String, qualityTier: String = "VERY_HIGH", bitrate: Int = 320): StreamInfo {
        return StreamInfo(
            trackId = videoId,
            streamUrl = "https://aac.saavn.cdn.jio.com/audio.mp4",
            expiresAt = System.currentTimeMillis() + 3600_000L,
            format = "audio/mp4",
            codec = "aac",
            bitrateKbps = bitrate,
            qualityTier = qualityTier,
            provider = "jiosaavn"
        )
    }

    @Test
    fun `STANDARD and AUTO use on-device NewPipe without calling backend`() = runBlocking {
        val mockBackend = MockBackendClient { id, q ->
            Result.failure(SonaraException.ProviderUnavailableException("Bad Gateway: 502"))
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.success(mockNewPipeStreamInfo(id))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream("track123", AudioQuality.AUTO)
        assertTrue(result.isSuccess)
        val stream = result.getOrThrow()

        assertEquals("STANDARD", stream.qualityTier)
        assertEquals("youtube", stream.provider)
        assertEquals(1, mockExtractor.callCount.get())
        assertEquals(0, mockBackend.callCount.get()) // Zero backend calls, no 6s delay!
    }

    @Test
    fun `HIGH preserves successful JioSaavn backend resolution`() = runBlocking {
        val mockBackend = MockBackendClient { id, q ->
            Result.success(mockJioSaavnStreamInfo(id, "HIGH", 160))
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.success(mockNewPipeStreamInfo(id))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream("track123", AudioQuality.HIGH)
        assertTrue(result.isSuccess)
        val stream = result.getOrThrow()

        assertEquals("HIGH", stream.qualityTier)
        assertEquals("jiosaavn", stream.provider)
        assertEquals(1, mockBackend.callCount.get())
        assertEquals(0, mockExtractor.callCount.get()) // JioSaavn matched, no need for on-device fallback!
    }

    @Test
    fun `VERY_HIGH preserves successful JioSaavn backend resolution`() = runBlocking {
        val mockBackend = MockBackendClient { id, q ->
            Result.success(mockJioSaavnStreamInfo(id, "VERY_HIGH", 320))
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.success(mockNewPipeStreamInfo(id))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream("track123", AudioQuality.VERY_HIGH)
        assertTrue(result.isSuccess)
        val stream = result.getOrThrow()

        assertEquals("VERY_HIGH", stream.qualityTier)
        assertEquals("jiosaavn", stream.provider)
        assertEquals(320, stream.bitrateKbps)
        assertEquals(1, mockBackend.callCount.get())
        assertEquals(0, mockExtractor.callCount.get())
    }

    @Test
    fun `HIGH falls back to on-device NewPipe when backend returns HTTP 502`() = runBlocking {
        val mockBackend = MockBackendClient { id, q ->
            Result.failure(SonaraException.ProviderUnavailableException("Bad Gateway: Sign in to confirm you're not a bot"))
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.success(mockNewPipeStreamInfo(id))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream("track123", AudioQuality.HIGH)
        assertTrue(result.isSuccess)
        val stream = result.getOrThrow()

        // Truthfully reports actual STANDARD quality from YouTube fallback
        assertEquals("STANDARD", stream.qualityTier)
        assertEquals("youtube", stream.provider)
        assertEquals(160, stream.bitrateKbps)
        assertEquals(1, mockBackend.callCount.get())
        assertEquals(1, mockExtractor.callCount.get())
    }

    @Test
    fun `VERY_HIGH falls back to on-device NewPipe when backend times out`() = runBlocking {
        val mockBackend = MockBackendClient { id, q ->
            Result.failure(SonaraException.NetworkException("Backend read timeout after 6000ms"))
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.success(mockNewPipeStreamInfo(id))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream("track123", AudioQuality.VERY_HIGH)
        assertTrue(result.isSuccess)
        val stream = result.getOrThrow()

        assertEquals("STANDARD", stream.qualityTier)
        assertEquals("youtube", stream.provider)
        assertEquals(1, mockBackend.callCount.get())
        assertEquals(1, mockExtractor.callCount.get())
    }

    @Test
    fun `HIGH falls back to on-device NewPipe when backend returns YouTube proxy instead of JioSaavn`() = runBlocking {
        val mockBackend = MockBackendClient { id, q ->
            Result.success(
                StreamInfo(
                    trackId = id,
                    streamUrl = "https://sonara.antideploy.com/api/v1/stream/play?video_id=$id",
                    expiresAt = System.currentTimeMillis() + 900_000L,
                    format = "audio/webm",
                    codec = "opus",
                    bitrateKbps = 160,
                    qualityTier = "STANDARD",
                    provider = "youtube"
                )
            )
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.success(mockNewPipeStreamInfo(id))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream("track123", AudioQuality.HIGH)
        assertTrue(result.isSuccess)
        val stream = result.getOrThrow()

        assertEquals("STANDARD", stream.qualityTier)
        assertEquals("youtube", stream.provider)
        assertTrue("Direct googlevideo URL selected", stream.streamUrl.contains("googlevideo.com"))
        assertEquals(1, mockBackend.callCount.get())
        assertEquals(1, mockExtractor.callCount.get())
    }

    @Test
    fun `invalid track with NotFoundException does NOT trigger fallback`() = runBlocking {
        val mockBackend = MockBackendClient { id, q ->
            Result.failure(SonaraException.NotFoundException("Track not found or blank videoId"))
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.success(mockNewPipeStreamInfo(id))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream("invalid_track", AudioQuality.HIGH)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SonaraException.NotFoundException)
        assertEquals(1, mockBackend.callCount.get())
        assertEquals(0, mockExtractor.callCount.get()) // Did NOT trigger inappropriate fallback!
    }

    @Test
    fun `both providers failing returns meaningful aggregate error`() = runBlocking {
        val mockBackend = MockBackendClient { id, q ->
            Result.failure(SonaraException.ProviderUnavailableException("Backend 502 Bad Gateway"))
        }
        val mockExtractor = MockYoutubeExtractor { id, q ->
            Result.failure(SonaraException.ProviderUnavailableException("No usable audio streams"))
        }
        val resolver = StreamResolverImpl(
            backendClient = mockBackend,
            youtubeAudioExtractor = mockExtractor
        )

        val result = resolver.resolveStream("track123", AudioQuality.HIGH)
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertTrue(error is SonaraException.ProviderUnavailableException)
        assertTrue(error?.message?.contains("Stream resolution failed across all providers") == true)
        assertTrue(error?.message?.contains("Backend 502 Bad Gateway") == true)
        assertTrue(error?.message?.contains("No usable audio streams") == true)
    }

    @Test
    fun `concurrent requests for same track share single in-flight resolution`() = runBlocking {
        val deferred = CompletableDeferred<Result<StreamInfo>>()
        val mockExtractor = MockYoutubeExtractor { id, q ->
            runBlocking { deferred.await() }
        }
        val resolver = StreamResolverImpl(
            backendClient = MockBackendClient { _, _ -> Result.failure(Exception()) },
            youtubeAudioExtractor = mockExtractor
        )

        val job1 = async { resolver.resolveStream("concurrent_track", AudioQuality.AUTO) }
        val job2 = async { resolver.resolveStream("concurrent_track", AudioQuality.AUTO) }

        // Complete the deferred resolution
        deferred.complete(Result.success(mockNewPipeStreamInfo("concurrent_track")))

        val res1 = job1.await()
        val res2 = job2.await()

        assertTrue(res1.isSuccess)
        assertTrue(res2.isSuccess)
        assertEquals(res1.getOrThrow().streamUrl, res2.getOrThrow().streamUrl)
        assertEquals("Only one extraction was executed", 1, mockExtractor.callCount.get())
    }

    @Test
    fun `refreshStream invalidates cache and triggers fresh extraction`() = runBlocking {
        val callIdx = AtomicInteger(0)
        val mockExtractor = MockYoutubeExtractor { id, q ->
            val idx = callIdx.incrementAndGet()
            val identity = idx.toString().padStart(64, '0')
            Result.success(
                StreamInfo(
                    trackId = id,
                    streamUrl = "https://rr$idx.googlevideo.com/videoplayback?expire=1731945600&stream_identity=$identity",
                    expiresAt = System.currentTimeMillis() + 3600_000L,
                    format = "audio/webm",
                    codec = "opus",
                    bitrateKbps = 160,
                    qualityTier = "STANDARD",
                    provider = "youtube",
                    selectedStream = SelectedAudioStream(identity, "251", "opus", "audio/webm", true, 160)
                )
            )
        }
        val resolver = StreamResolverImpl(
            backendClient = MockBackendClient { _, _ -> Result.failure(Exception()) },
            youtubeAudioExtractor = mockExtractor
        )

        // 1. Initial resolution -> extracted
        val res1 = resolver.resolveStream("trackA", AudioQuality.AUTO)
        assertTrue(res1.isSuccess)
        assertEquals(1, mockExtractor.callCount.get())
        assertTrue(res1.getOrThrow().streamUrl.contains("rr1"))

        // 2. Second call -> cache hit
        val res2 = resolver.resolveStream("trackA", AudioQuality.AUTO)
        assertTrue(res2.isSuccess)
        assertEquals(1, mockExtractor.callCount.get())

        // 3. refreshStream -> cache invalidated and re-extracted
        val res3 = resolver.refreshStream("trackA", AudioQuality.AUTO)
        assertTrue(res3.isSuccess)
        assertEquals(2, mockExtractor.callCount.get())
        assertTrue(res3.getOrThrow().streamUrl.contains("rr2"))
    }
}
