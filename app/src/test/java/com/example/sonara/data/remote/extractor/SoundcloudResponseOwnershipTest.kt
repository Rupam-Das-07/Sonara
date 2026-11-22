package com.example.sonara.data.remote.extractor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Request
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class SoundcloudResponseOwnershipTest {
    @Before fun initializeFixtureRuntime() {
        if (runCatching { NewPipe.getDownloader() }.getOrNull() == null) {
            NewPipe.init(soundcloudFixtureDownloader { "" })
        }
    }

    private fun CountDownLatch.awaitSignal() = assertTrue("Timed out waiting for controlled operation", await(5, TimeUnit.SECONDS))

    private fun search(cache: SoundcloudMetadataCache, facts: String, afterFetch: () -> Unit = {}): SoundcloudSearchExtractorAdapter {
        val downloader = soundcloudFixtureDownloader(cache) { soundcloudTrackJson(facts = facts) }
        return SoundcloudSearchExtractorAdapter(
            downloader = downloader, initialize = { Result.success(Unit) },
            searchExtractorFactory = {
                SoundcloudFixtureSearchExtractor(listOf(soundcloudSearchItem()), fetch = {
                    downloader.execute(Request.newBuilder().get(SOUNDCLOUD_FIXTURE_API).build())
                    afterFetch()
                })
            }
        )
    }

    @Test fun `preview extraction cannot borrow a concurrent full search response`() = runBlocking {
        val cache = SoundcloudMetadataCache()
        val captured = CountDownLatch(1)
        val release = CountDownLatch(1)
        val streamReads = AtomicInteger()
        val downloader = soundcloudFixtureDownloader(cache) { soundcloudTrackJson(facts = """"policy":"ALLOW","snipped":true""") }
        val extractor = SoundcloudTrackExtractor(
            downloader = downloader, initialize = { Result.success(Unit) }, extractorFactory = {
                SoundcloudFixtureStreamExtractor(fetch = {
                    downloader.execute(Request.newBuilder().get("https://api-v2.soundcloud.com/tracks/7").build())
                    captured.countDown()
                    release.awaitSignal()
                }, readStreams = { streamReads.incrementAndGet() })
            }
        )
        val pending = async(Dispatchers.IO) { extractor.extract("sc:7") }
        try {
            captured.awaitSignal()
            assertEquals(1, search(cache, FULL_SOUNDCLOUD_FACTS).searchSongs("full").getOrThrow().size)
        } finally {
            release.countDown()
        }
        assertTrue(pending.await().isFailure)
        assertEquals(0, streamReads.get())
    }

    @Test fun `search maps its own preview response after another search returns full metadata`() = runBlocking {
        val cache = SoundcloudMetadataCache()
        val captured = CountDownLatch(1)
        val release = CountDownLatch(1)
        val preview = search(cache, """"policy":"SNIP"""") { captured.countDown(); release.awaitSignal() }
        val pending = async(Dispatchers.IO) { preview.searchSongs("preview") }
        try {
            captured.awaitSignal()
            assertEquals(1, search(cache, FULL_SOUNDCLOUD_FACTS).searchSongs("full").getOrThrow().size)
        } finally {
            release.countDown()
        }
        assertTrue(pending.await().getOrThrow().isEmpty())
    }

    @Test fun `newer preview revokes an older full extraction before its final stream check`() = runBlocking {
        val cache = SoundcloudMetadataCache()
        val discovering = CountDownLatch(1)
        val release = CountDownLatch(1)
        val downloader = soundcloudFixtureDownloader(cache) { soundcloudTrackJson() }
        val extractor = SoundcloudTrackExtractor(
            downloader = downloader, initialize = { Result.success(Unit) }, extractorFactory = {
                SoundcloudFixtureStreamExtractor(fetch = {
                    downloader.execute(Request.newBuilder().get("https://api-v2.soundcloud.com/tracks/7").build())
                }, readStreams = { discovering.countDown(); release.awaitSignal() })
            }
        )
        val pending = async(Dispatchers.IO) { extractor.extract("sc:7") }
        try {
            discovering.awaitSignal() // The first check accepted A's own full response.
            assertTrue(search(cache, """"policy":"SNIP"""").searchSongs("preview").getOrThrow().isEmpty())
        } finally {
            release.countDown()
        }
        val error = pending.await().exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("could not be verified"))
    }

    @Test fun `delayed older response stays rejected after restrictive entry eviction`() {
        val cache = SoundcloudMetadataCache(maxEntries = 1)
        delayedAfterRestriction(cache) { newer ->
            observe(cache, soundcloudTrackJson("8")) { }
            assertEquals(SoundcloudAvailability.UNKNOWN, newer.availabilityForId("7"))
        }
    }

    @Test fun `delayed older response stays rejected after restrictive entry expiry and owner close`() {
        var now = 0L
        val cache = SoundcloudMetadataCache(ttlMs = 100, nowMs = { now })
        delayedAfterRestriction(cache) { newer ->
            now = 100
            assertEquals(SoundcloudAvailability.UNKNOWN, newer.availabilityForId("7"))
        }
    }

    private fun delayedAfterRestriction(cache: SoundcloudMetadataCache, evict: (SoundcloudMetadataCache.Operation) -> Unit) {
        cache.openOperation().use { older ->
            older.captureResponse {
                val request = cache.beginRequest()
                observe(cache, soundcloudTrackJson(facts = """"policy":"BLOCK"""")) { newer ->
                    assertEquals(SoundcloudAvailability.UNAVAILABLE, newer.availabilityForId("7"))
                    evict(newer)
                }
                // The newer operation is closed and its ordinary entry is gone, but A is active.
                cache.capture(request, SOUNDCLOUD_FIXTURE_API, SOUNDCLOUD_FIXTURE_API, 200, soundcloudTrackJson())
            }
            assertEquals(SoundcloudAvailability.UNKNOWN, older.availabilityForId("7"))
        }
        observe(cache, soundcloudTrackJson()) {
            // A genuinely later request can establish its own fresh permission.
            assertEquals(SoundcloudAvailability.FULL_LENGTH, it.availabilityForId("7"))
        }
    }

    @Test fun `same ID concurrent operations keep response identity under deterministic ordering`() {
        val cache = SoundcloudMetadataCache()
        val facts = listOf(""""policy":"SNIP"""", FULL_SOUNDCLOUD_FACTS, "", FULL_SOUNDCLOUD_FACTS)
        val started = List(4) { CountDownLatch(1) }
        val capture = List(4) { CountDownLatch(1) }
        val captured = List(4) { CountDownLatch(1) }
        val read = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(4)
        try {
            val jobs = facts.mapIndexed { index, value ->
                val job = executor.submit(Callable {
                    cache.openOperation().use { operation ->
                        operation.captureResponse {
                            val request = cache.beginRequest()
                            started[index].countDown()
                            capture[index].awaitSignal()
                            cache.capture(request, SOUNDCLOUD_FIXTURE_API, SOUNDCLOUD_FIXTURE_API, 200, soundcloudTrackJson(facts = value))
                            captured[index].countDown()
                        }
                        read.awaitSignal()
                        operation.availabilityForId("7")
                    }
                })
                started[index].awaitSignal() // Request revision order is explicit, independent of scheduling.
                job
            }
            for (index in facts.indices) {
                capture[index].countDown()
                captured[index].awaitSignal()
            }
            read.countDown()
            assertEquals(listOf(
                SoundcloudAvailability.PREVIEW_ONLY,
                SoundcloudAvailability.UNKNOWN, // Later UNKNOWN revoked A's formerly full evidence.
                SoundcloudAvailability.UNKNOWN,
                SoundcloudAvailability.FULL_LENGTH
            ), jobs.map { it.get(5, TimeUnit.SECONDS) })
        } finally {
            capture.forEach { it.countDown() }
            read.countDown()
            executor.shutdownNow()
        }
    }

    @Test fun `unrelated observations do not revoke a retained owned response`() {
        val cache = SoundcloudMetadataCache()
        observe(cache, soundcloudTrackJson()) { current ->
            observe(cache, soundcloudTrackJson("8", facts = """"policy":"BLOCK"""")) { }
            assertEquals(SoundcloudAvailability.FULL_LENGTH, current.availabilityForId("7"))
        }
    }

    @Test fun `ambiguous multiple metadata responses and closed operations cannot authorize`() {
        val cache = SoundcloudMetadataCache()
        val operation = cache.openOperation()
        operation.use {
            it.captureResponse {
                cache.observeFixture(soundcloudTrackJson(facts = """"policy":"SNIP""""))
                cache.observeFixture(soundcloudTrackJson())
            }
            assertEquals(SoundcloudAvailability.UNKNOWN, it.availabilityForId("7"))
        }
        assertEquals(SoundcloudAvailability.UNKNOWN, operation.availabilityForId("7"))
    }

    @Test fun `active operation limit fails closed and slots are released`() {
        val cache = SoundcloudMetadataCache(maxActiveOperations = 1)
        observe(cache, soundcloudTrackJson()) { first ->
            observe(cache, soundcloudTrackJson()) { overflow ->
                assertEquals(SoundcloudAvailability.UNKNOWN, overflow.availabilityForId("7"))
            }
            assertEquals(SoundcloudAvailability.FULL_LENGTH, first.availabilityForId("7"))
        }
        observe(cache, soundcloudTrackJson()) { assertEquals(SoundcloudAvailability.FULL_LENGTH, it.availabilityForId("7")) }
    }

    @Test fun `ordering marker overflow fails closed instead of forgetting restrictions`() {
        val cache = SoundcloudMetadataCache(maxEntries = 1)
        cache.openOperation().use { pending ->
            pending.captureResponse {
                val request = cache.beginRequest()
                for (id in listOf("8", "9")) observe(cache, soundcloudTrackJson(id, facts = """"policy":"BLOCK"""")) { }
                cache.capture(request, SOUNDCLOUD_FIXTURE_API, SOUNDCLOUD_FIXTURE_API, 200, soundcloudTrackJson())
            }
            assertEquals(SoundcloudAvailability.UNKNOWN, pending.availabilityForId("7"))
        }
        observe(cache, soundcloudTrackJson()) { assertEquals(SoundcloudAvailability.FULL_LENGTH, it.availabilityForId("7")) }
    }

    private fun <T> observe(cache: SoundcloudMetadataCache, body: String, check: (SoundcloudMetadataCache.Operation) -> T): T =
        cache.openOperation().use { operation ->
            operation.captureResponse { cache.observeFixture(body) }
            check(operation)
        }
}
