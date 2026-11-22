package com.example.sonara.data.remote.extractor

import com.example.sonara.data.remote.backend.SonaraBackendClient
import com.example.sonara.data.repository.SearchRepositoryImpl
import com.example.sonara.domain.model.Track
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.stream.ContentAvailability
import org.schabi.newpipe.extractor.stream.StreamInfoItem

@OptIn(ExperimentalCoroutinesApi::class)
class SoundcloudSearchAvailabilityTest {
    @Before fun initializeFixtureRuntime() {
        if (runCatching { NewPipe.getDownloader() }.getOrNull() == null) {
            NewPipe.init(soundcloudFixtureDownloader { "" })
        }
    }

    private fun adapter(
        body: String,
        items: List<StreamInfoItem> = listOf(soundcloudSearchItem()),
        cache: SoundcloudMetadataCache = SoundcloudMetadataCache()
    ): SoundcloudSearchExtractorAdapter {
        val downloader = soundcloudFixtureDownloader(cache) { body }
        return SoundcloudSearchExtractorAdapter(
            downloader = downloader,
            initialize = { Result.success(Unit) },
            searchExtractorFactory = {
                SoundcloudFixtureSearchExtractor(items, fetch = {
                    downloader.execute(Request.newBuilder().get(SOUNDCLOUD_FIXTURE_API).build())
                })
            }
        )
    }

    @Test fun `raw full length metadata retains an UNKNOWN NewPipe search item`() = runTest {
        val tracks = adapter(soundcloudTrackJson()).searchSongs("remix").getOrThrow()
        assertEquals(listOf("sc:https://soundcloud.com/artist/track-7"), tracks.map { it.id })
        assertEquals("Community remix 7", tracks.single().title)
        assertEquals("Independent Artist", tracks.single().artist)
        assertEquals("", tracks.single().album)
    }

    @Test fun `preview unavailable unknown and missing metadata are hidden`() = runTest {
        for (facts in listOf(
            """"policy":"SNIP"""",
            """"policy":"ALLOW","snipped":true""",
            """"policy":"BLOCK"""",
            """"access":"unavailable"""",
            """"policy":"UNKNOWN","duration":600000,"full_duration":600000""",
            ""
        )) assertTrue(adapter(soundcloudTrackJson(facts = facts)).searchSongs("remix").getOrThrow().isEmpty())
    }

    @Test fun `short complete remixes covers and community uploads remain visible`() = runTest {
        for ((index, seconds) in listOf(30L, 35L, 45L, 60L).withIndex()) {
            val id = (index + 1).toString()
            val item = soundcloudSearchItem(id, seconds,
                title = listOf("NCS remix", "Short cover", "Slowed edit", "Independent upload")[index])
            val body = soundcloudTrackJson(id, facts =
                """"policy":"ALLOW","duration":${seconds * 1000},"full_duration":${seconds * 1000},"snipped":false""")
            val track = adapter(body, listOf(item)).searchSongs("music").getOrThrow().single()
            assertEquals(item.name, track.title)
            assertEquals(seconds * 1000, track.durationMs)
        }
    }

    @Test fun `mixed results retain eligible order and limit counts only retained tracks`() = runTest {
        val objects = listOf(
            soundcloudTrackJson("1", facts = """"policy":"SNIP""""),
            soundcloudTrackJson("2"),
            soundcloudTrackJson("3", facts = """"policy":"BLOCK""""),
            soundcloudTrackJson("4", facts = ""),
            soundcloudTrackJson("5")
        )
        val service = adapter("""{"collection":[${objects.joinToString(",")}]}""", (1..5).map { soundcloudSearchItem(it.toString()) })
        assertEquals(listOf("sc:https://soundcloud.com/artist/track-2"),
            service.searchSongs("music", 1).getOrThrow().map { it.id })
        assertEquals(listOf("sc:https://soundcloud.com/artist/track-2", "sc:https://soundcloud.com/artist/track-5"),
            service.searchSongs("music", 10).getOrThrow().map { it.id })
    }

    @Test fun `AVAILABLE abstraction alone and prior metadata cannot authorize a result`() = runTest {
        val cache = SoundcloudMetadataCache()
        cache.observeFixture(soundcloudTrackJson())
        val service = adapter("{}", listOf(soundcloudSearchItem(availability = ContentAvailability.AVAILABLE)), cache)
        assertTrue(service.searchSongs("music").getOrThrow().isEmpty())
    }

    @Test fun `existing next page and initial page request semantics are preserved`() = runTest {
        var fetches = 0
        val body = """{"collection":[${soundcloudTrackJson()}],"next_href":"https://api-v2.soundcloud.com/search/tracks?offset=50"}"""
        val downloader = soundcloudFixtureDownloader { fetches++; body }
        val next = Page("https://api-v2.soundcloud.com/search/tracks?offset=50")
        val extractor = SoundcloudFixtureSearchExtractor(
            listOf(soundcloudSearchItem()), fetch = {
                downloader.execute(Request.newBuilder().get(SOUNDCLOUD_FIXTURE_API).build())
            }, next = next
        )
        val service = SoundcloudSearchExtractorAdapter(
            downloader = downloader, initialize = { Result.success(Unit) }, searchExtractorFactory = { extractor }
        )
        assertEquals(1, service.searchSongs("music").getOrThrow().size)
        assertEquals(1, fetches)
        assertEquals(0, extractor.pageCalls)
        assertEquals(next.url, extractor.initialPage.nextPage?.url)
    }

    @Test fun `YouTube results and provider interleaving are unchanged by SoundCloud filtering`() = runTest {
        val yt = (1..4).map { Track(id = "yt_$it", title = "Official $it", artist = "Artist") }
        var backendCalls = 0
        val backend = object : SonaraBackendClient() {
            override suspend fun searchSongs(query: String): Result<List<Track>> {
                backendCalls++
                assertEquals("music", query)
                return Result.success(yt)
            }
        }
        val sc = adapter("""{"collection":[${soundcloudTrackJson("1", facts = """"policy":"SNIP"""")},${soundcloudTrackJson("2")}]}""",
            listOf(soundcloudSearchItem("1"), soundcloudSearchItem("2")))
        val repository = SearchRepositoryImpl(
            backendClient = backend, soundcloudSearchPort = sc, ioDispatcher = StandardTestDispatcher(testScheduler)
        )
        val results = repository.searchSongs("music").getOrThrow()
        assertEquals(listOf("yt_1", "yt_2", "sc:https://soundcloud.com/artist/track-2", "yt_3", "yt_4"), results.map { it.id })
        assertEquals(yt, results.filter { it.id.startsWith("yt_") })
        assertEquals(1, backendCalls)
    }
}
