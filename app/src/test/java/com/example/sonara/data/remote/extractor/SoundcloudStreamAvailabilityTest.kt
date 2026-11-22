package com.example.sonara.data.remote.extractor

import com.example.sonara.core.error.SonaraException
import com.example.sonara.data.remote.backend.SonaraBackendClient
import com.example.sonara.data.stream.StreamResolverImpl
import com.example.sonara.domain.model.AudioQuality
import com.example.sonara.domain.model.StreamInfo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.exceptions.SoundCloudGoPlusContentException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class SoundcloudStreamAvailabilityTest {
    @Before fun initializeFixtureRuntime() {
        if (runCatching { NewPipe.getDownloader() }.getOrNull() == null) {
            NewPipe.init(soundcloudFixtureDownloader { "" })
        }
    }

    private class Fixture(
        initialBody: String = soundcloudTrackJson(),
        cache: SoundcloudMetadataCache = SoundcloudMetadataCache(),
        rawId: String = "7",
        val seconds: Long = 45,
        val afterFetch: () -> Unit = {},
        val beforeStreams: () -> Unit = {}
    ) {
        val body = AtomicReference(initialBody)
        val fetches = AtomicInteger()
        val streamReads = AtomicInteger()
        val backendCalls = AtomicInteger()
        val downloader = soundcloudFixtureDownloader(cache) { body.get() }
        val extractor = SoundcloudTrackExtractor(
            downloader = downloader,
            initialize = { Result.success(Unit) },
            extractorFactory = {
                SoundcloudFixtureStreamExtractor(
                    rawId = rawId,
                    seconds = seconds,
                    fetch = {
                        fetches.incrementAndGet()
                        downloader.execute(Request.newBuilder().get("https://api-v2.soundcloud.com/resolve?url=fixture").build())
                        afterFetch()
                    },
                    readStreams = { streamReads.incrementAndGet(); beforeStreams() }
                )
            }
        )
        val resolver = StreamResolverImpl(
            backendClient = object : SonaraBackendClient() {
                override suspend fun getStreamUrl(
                    videoId: String, quality: AudioQuality, title: String, artist: String, durationSeconds: Int
                ): Result<StreamInfo> {
                    backendCalls.incrementAndGet()
                    return Result.failure(AssertionError("SoundCloud must not fall back to YouTube"))
                }
            },
            soundcloudExtractor = extractor
        )
    }

    @Test fun `direct resolution rejects preview blocked unknown and absent availability`() = runBlocking {
        for (facts in listOf(
            """"policy":"SNIP"""",
            """"policy":"ALLOW","snipped":true""",
            """"policy":"BLOCK"""",
            """"access":"unavailable"""",
            """"policy":"UNKNOWN","snipped":false""",
            ""
        )) {
            val f = Fixture(soundcloudTrackJson(facts = facts))
            val result = f.resolver.resolveStream("sc:7")
            assertTrue("facts=$facts", result.isFailure)
            assertEquals(0, f.streamReads.get())
            assertEquals(0, f.backendCalls.get())
        }
    }

    @Test fun `direct ID legacy saved ID and permalink all pass through the same validation`() = runBlocking {
        for (input in listOf("sc:7", "soundcloud:7", "sc:https://soundcloud.com/artist/track-7")) {
            val f = Fixture(soundcloudTrackJson(facts = """"policy":"SNIP""""))
            assertTrue(f.resolver.resolveStream(input).isFailure)
            assertEquals(1, f.fetches.get())
            assertEquals(0, f.streamReads.get())
            assertEquals(0, f.backendCalls.get())
        }
    }

    @Test fun `direct extraction rejects preview URLs without returning an audio stream`() = runBlocking {
        val f = Fixture(soundcloudTrackJson(facts = """"policy":"ALLOW","snipped":true"""))
        val result = f.extractor.extract("https://soundcloud.com/artist/track-7")
        assertTrue(result.exceptionOrNull() is SonaraException.ProviderUnavailableException)
        assertEquals(0, f.streamReads.get())
    }

    @Test fun `verified full length resolution retains the existing AAC 160 HLS selection`() = runBlocking {
        val f = Fixture()
        val stream = f.resolver.resolveStream("sc:7").getOrThrow()
        assertEquals("soundcloud", stream.provider)
        assertEquals("application/x-mpegURL", stream.format)
        assertEquals("m4a", stream.codec)
        assertEquals(160, stream.bitrateKbps)
        assertEquals("https://cf-hls-media.sndcdn.com/fixture-full.m3u8", stream.streamUrl)
        assertEquals(0, f.backendCalls.get())
    }

    @Test fun `legitimate short full length tracks remain resolvable`() = runBlocking {
        for (seconds in listOf(30L, 35L, 45L, 60L)) {
            val f = Fixture(soundcloudTrackJson(facts =
                """"policy":"ALLOW","duration":${seconds * 1000},"full_duration":${seconds * 1000},"snipped":false"""),
                seconds = seconds)
            assertEquals(seconds * 1000, f.extractor.extract("7").getOrThrow().track.durationMs)
            assertTrue(f.resolver.resolveStream("sc:7").isSuccess)
        }
    }

    @Test fun `old search metadata cannot authorize a fetch with missing metadata`() = runBlocking {
        val cache = SoundcloudMetadataCache()
        cache.observeFixture(soundcloudTrackJson())
        val f = Fixture("{}", cache)
        assertTrue(f.resolver.resolveStream("sc:7").isFailure)
        assertEquals(0, f.streamReads.get())
    }

    @Test fun `a previously resolved stream cannot bypass a newly observed preview restriction`() = runBlocking {
        val f = Fixture()
        assertTrue(f.resolver.resolveStream("sc:7").isSuccess)
        f.body.set(soundcloudTrackJson(facts = """"policy":"SNIP""""))
        val denied = f.resolver.resolveStream("sc:7")
        assertTrue(denied.isFailure)
        assertEquals(2, f.fetches.get())
        assertEquals(1, f.streamReads.get())
        assertEquals(0, f.backendCalls.get())
    }

    @Test fun `metadata for a different numeric track ID never authorizes this track`() = runBlocking {
        val f = Fixture(soundcloudTrackJson("8"))
        assertTrue(f.resolver.resolveStream("sc:7").isFailure)
        assertEquals(0, f.streamReads.get())
    }

    @Test fun `metadata expired before stream discovery is rejected`() = runBlocking {
        var now = 0L
        val cache = SoundcloudMetadataCache(ttlMs = 10, nowMs = { now })
        val f = Fixture(cache = cache, afterFetch = { now = 10 })
        assertTrue(f.resolver.resolveStream("sc:7").isFailure)
        assertEquals(0, f.streamReads.get())
    }

    @Test fun `a full length response for another ID cannot substitute the requested track`() = runBlocking {
        val f = Fixture(soundcloudTrackJson("8"), rawId = "8")
        val result = f.resolver.resolveStream("sc:7")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("did not match"))
        assertEquals(0, f.streamReads.get())
        assertEquals(0, f.backendCalls.get())
    }

    @Test fun `metadata expiring during transcoding discovery cannot return a playable URL`() = runBlocking {
        var now = 0L
        val cache = SoundcloudMetadataCache(ttlMs = 10, nowMs = { now })
        val f = Fixture(cache = cache, beforeStreams = { now = 10 })
        assertTrue(f.resolver.resolveStream("sc:7").isFailure)
        assertEquals(1, f.streamReads.get())
    }

    @Test fun `existing Go plus exception mapping preserves the original cause`() = runBlocking {
        val goPlus = SoundCloudGoPlusContentException()
        val f = Fixture(afterFetch = { throw goPlus })
        val error = f.resolver.resolveStream("sc:7").exceptionOrNull()
        assertTrue(error is SonaraException.ProviderUnavailableException)
        assertTrue(error!!.message!!.contains("SoundCloud Go+"))
        assertSame(goPlus, error.cause)
        assertEquals(0, f.streamReads.get())
        assertEquals(0, f.backendCalls.get())
    }
}
