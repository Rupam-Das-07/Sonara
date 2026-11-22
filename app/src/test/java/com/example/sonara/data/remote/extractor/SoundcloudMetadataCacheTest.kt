package com.example.sonara.data.remote.extractor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.downloader.Request
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class SoundcloudMetadataCacheTest {
    private fun <T> observed(
        cache: SoundcloudMetadataCache = SoundcloudMetadataCache(),
        body: String,
        check: (SoundcloudMetadataCache.Operation) -> T
    ): T = cache.openOperation().use { operation ->
        operation.captureResponse { cache.observeFixture(body) }
        check(operation)
    }

    @Test fun `numeric ID and exact permalink associate each track independently`() {
        observed(body = """{"collection":[${soundcloudTrackJson("7")},${soundcloudTrackJson("8", facts = """"policy":"SNIP"""")}]}""") { observation ->
            assertEquals(SoundcloudAvailability.FULL_LENGTH, observation.availabilityForId("7"))
            assertEquals(SoundcloudAvailability.PREVIEW_ONLY, observation.availabilityForId("8"))
            assertEquals(SoundcloudAvailability.FULL_LENGTH, observation.availabilityForUrl("http://soundcloud.com/artist/track-7/"))
            assertEquals(SoundcloudAvailability.PREVIEW_ONLY, observation.availabilityForUrl("https://soundcloud.com/artist/track-8"))
            assertEquals(SoundcloudAvailability.UNKNOWN, observation.availabilityForId("9"))
            assertEquals(SoundcloudAvailability.UNKNOWN, observation.availabilityForUrl("https://soundcloud.com/other/track-7"))
        }
    }

    @Test fun `a new extraction cannot reuse another operation's search metadata`() {
        val cache = SoundcloudMetadataCache()
        observed(cache, soundcloudTrackJson()) { previous ->
            cache.openOperation().use { current ->
                assertEquals(SoundcloudAvailability.UNKNOWN, current.availabilityForId("7"))
                current.captureResponse { cache.observeFixture(soundcloudTrackJson()) }
                assertEquals(SoundcloudAvailability.FULL_LENGTH, current.availabilityForId("7"))
                assertEquals(SoundcloudAvailability.FULL_LENGTH, previous.availabilityForId("7"))
            }
        }
    }

    @Test fun `expired observations cannot authorize tracks and are evicted`() {
        var now = 0L
        val cache = SoundcloudMetadataCache(ttlMs = 100, nowMs = { now })
        observed(cache, soundcloudTrackJson()) { observation ->
            now = 99
            assertEquals(SoundcloudAvailability.FULL_LENGTH, observation.availabilityForId("7"))
            now = 100
            assertEquals(SoundcloudAvailability.UNKNOWN, observation.availabilityForId("7"))
            now = 0
            assertEquals(SoundcloudAvailability.UNKNOWN, observation.availabilityForId("7"))
        }
    }

    @Test fun `cache capacity bounds both ID and permalink retention`() {
        val cache = SoundcloudMetadataCache(maxEntries = 2)
        observed(cache, (1..3).joinToString(",", "[", "]") { soundcloudTrackJson(it.toString()) }) { observation ->
            assertEquals(SoundcloudAvailability.UNKNOWN, observation.availabilityForId("1"))
            assertEquals(SoundcloudAvailability.UNKNOWN, observation.availabilityForUrl("https://soundcloud.com/artist/track-1"))
            assertEquals(SoundcloudAvailability.FULL_LENGTH, observation.availabilityForId("2"))
            assertEquals(SoundcloudAvailability.FULL_LENGTH, observation.availabilityForId("3"))
        }
    }

    @Test fun `incomplete fresh metadata cannot borrow a previous full length decision`() {
        val cache = SoundcloudMetadataCache()
        observed(cache, soundcloudTrackJson()) { previous ->
            observed(cache, soundcloudTrackJson(facts = "")) { current ->
                assertEquals(SoundcloudAvailability.UNKNOWN, current.availabilityForId("7"))
                assertEquals(SoundcloudAvailability.UNKNOWN, previous.availabilityForId("7"))
            }
        }
    }

    @Test fun `older concurrent response cannot overwrite a newer restriction`() {
        val cache = SoundcloudMetadataCache()
        cache.openOperation().use { older ->
            older.captureResponse {
                val request = cache.beginRequest()
                observed(cache, soundcloudTrackJson(facts = """"policy":"BLOCK"""")) { newer ->
                    cache.capture(request, SOUNDCLOUD_FIXTURE_API, SOUNDCLOUD_FIXTURE_API, 200, soundcloudTrackJson())
                    assertEquals(SoundcloudAvailability.UNAVAILABLE, newer.availabilityForId("7"))
                    assertEquals(SoundcloudAvailability.UNKNOWN, older.availabilityForId("7"))
                }
            }
        }
    }

    @Test fun `concurrent downloader requests never leak another track's metadata`() {
        val cache = SoundcloudMetadataCache(maxEntries = 64)
        val downloader = soundcloudFixtureDownloader(cache) { url ->
            val id = url.substringAfterLast('/')
            soundcloudTrackJson(id, facts = if (id.toInt() % 2 == 0) FULL_SOUNDCLOUD_FACTS else """"policy":"SNIP"""")
        }
        val executor = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        try {
            val jobs = (1..32).map { id -> executor.submit(Callable {
                assertTrue(start.await(5, TimeUnit.SECONDS))
                cache.openOperation().use { observation ->
                    observation.captureResponse {
                        downloader.execute(Request.newBuilder().get("https://api-v2.soundcloud.com/tracks/$id").build())
                    }
                    val expected = if (id % 2 == 0) SoundcloudAvailability.FULL_LENGTH else SoundcloudAvailability.PREVIEW_ONLY
                    assertEquals("track $id", expected, observation.availabilityForId(id.toString()))
                }
            }) }
            start.countDown()
            jobs.forEach { it.get(5, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
        }
    }

    @Test fun `downloader preserves original response headers body and pagination`() {
        val body = """{"collection":[${soundcloudTrackJson()},${soundcloudTrackJson("8", facts = """"policy":"SNIP"""")}],"next_href":"https://api-v2.soundcloud.com/search/tracks?offset=50","total_results":2}"""
        val downloader = soundcloudFixtureDownloader { body }
        downloader.soundcloudMetadata.openOperation().use { observation ->
            val response = observation.captureResponse {
                downloader.execute(Request.newBuilder().get(SOUNDCLOUD_FIXTURE_API).build())
            }
            assertEquals(200, response.responseCode())
            assertEquals("OK", response.responseMessage())
            assertEquals(body, response.responseBody())
            assertEquals(SOUNDCLOUD_FIXTURE_API, response.latestUrl())
            assertEquals(listOf("unchanged"), response.responseHeaders()["X-Fixture"])
            assertEquals(SoundcloudAvailability.PREVIEW_ONLY, observation.availabilityForId("8"))
        }
    }

    @Test fun `untrusted hosts redirects HTTP failures and media endpoints are ignored`() {
        val cache = SoundcloudMetadataCache()
        for (url in listOf(
            "https://api-v2.soundcloud.com.evil.org/search/tracks",
            "https://soundcloud.com/search/tracks",
            "http://api-v2.soundcloud.com/search/tracks",
            "https://api-v2.soundcloud.com:444/search/tracks",
            "https://youtube.com/search/tracks",
            "https://api-v2.soundcloud.com/media/7/stream"
        )) cache.openOperation().use { observation ->
            observation.captureResponse { cache.observeFixture(soundcloudTrackJson(), url) }
            assertEquals(SoundcloudAvailability.UNKNOWN, observation.availabilityForId("7"))
        }
        for ((responseUrl, code) in listOf("https://attacker.example/resolve" to 200, SOUNDCLOUD_FIXTURE_API to 403)) {
            cache.openOperation().use { observation ->
                observation.captureResponse { cache.observeFixture(soundcloudTrackJson(), responseUrl = responseUrl, code = code) }
                assertEquals(SoundcloudAvailability.UNKNOWN, observation.availabilityForId("7"))
            }
        }
    }

    @Test fun `malformed absent oversized and unrelated JSON is not fabricated into metadata`() {
        for (body in listOf("", "{broken", """{"url":"https://cf-media.sndcdn.com/stream"}""",
            """{"kind":"user","id":7,"policy":"ALLOW","snipped":false}""",
            soundcloudTrackJson() + " ".repeat(2_000_001))) {
            observed(body = body) {
                assertEquals(SoundcloudAvailability.UNKNOWN, it.availabilityForId("7"))
            }
        }
    }

    @Test fun `transcoding snippet and duration facts are captured without retaining URLs`() {
        observed(body = soundcloudTrackJson(facts = """"policy":"ALLOW","duration":180000,"full_duration":180000,"media":{"transcodings":[{"snipped":true,"duration":30000,"url":"https://api-v2.soundcloud.com/media/sensitive"}]}""")) {
            assertEquals(SoundcloudAvailability.PREVIEW_ONLY, it.availabilityForId("7"))
        }
        observed(body = soundcloudTrackJson(facts = """"policy":"ALLOW","media":{"transcodings":[{"snipped":false}]}""")) {
            assertEquals(SoundcloudAvailability.FULL_LENGTH, it.availabilityForId("7"))
        }
    }

    @Test fun `wrong metadata field types and ambiguous identities fail closed`() {
        observed(body = soundcloudTrackJson(facts = """"policy":"ALLOW","snipped":"false","duration":45000,"full_duration":45000""")) {
            assertEquals(SoundcloudAvailability.UNKNOWN, it.availabilityForId("7"))
        }
        observed(body = """[${soundcloudTrackJson("7")},${soundcloudTrackJson("8", url = "https://soundcloud.com/artist/track-7")}]""") {
            assertEquals(SoundcloudAvailability.UNKNOWN, it.availabilityForUrl("https://soundcloud.com/artist/track-7"))
        }
        observed(body = """[${soundcloudTrackJson("7")},${soundcloudTrackJson("7", facts = """"policy":"BLOCK"""")}]""") {
            assertEquals(SoundcloudAvailability.UNKNOWN, it.availabilityForId("7"))
        }
    }
}
