package com.example.sonara.data.remote.extractor

import org.schabi.newpipe.extractor.ListExtractor
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.MetaInfo
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.linkhandler.LinkHandler
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.ContentAvailability
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamExtractor
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import org.schabi.newpipe.extractor.MediaFormat
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

internal const val SOUNDCLOUD_FIXTURE_API = "https://api-v2.soundcloud.com/search/tracks"
internal const val FULL_SOUNDCLOUD_FACTS =
    """"policy":"ALLOW","duration":45000,"full_duration":45000,"snipped":false,"monetization_model":"NOT_APPLICABLE""""

internal fun soundcloudTrackJson(
    id: String = "7",
    url: String = "https://soundcloud.com/artist/track-$id",
    facts: String = FULL_SOUNDCLOUD_FACTS
): String = """{"kind":"track","id":$id,"permalink_url":"$url"${if (facts.isBlank()) "" else ",$facts"}}"""

internal fun SoundcloudMetadataCache.observeFixture(
    body: String,
    url: String = SOUNDCLOUD_FIXTURE_API,
    responseUrl: String = url,
    code: Int = 200
) {
    capture(beginRequest(), url, responseUrl, code, body)
}

internal fun soundcloudFixtureDownloader(
    cache: SoundcloudMetadataCache = SoundcloudMetadataCache(),
    body: (String) -> String
): NewPipeDownloader = NewPipeDownloader(
    soundcloudMetadata = cache,
    connectionFactory = { url ->
        object : HttpURLConnection(URL(url)) {
            override fun connect() {}
            override fun disconnect() {}
            override fun usingProxy(): Boolean = false
            override fun getResponseCode(): Int = 200
            override fun getResponseMessage(): String = "OK"
            override fun getHeaderFields(): Map<String, List<String>> =
                mapOf("Content-Type" to listOf("application/json"), "X-Fixture" to listOf("unchanged"))
            override fun getInputStream() = ByteArrayInputStream(body(url).toByteArray(Charsets.UTF_8))
        }
    }
)

internal fun soundcloudSearchItem(
    id: String = "7",
    seconds: Long = 45,
    availability: ContentAvailability = ContentAvailability.UNKNOWN,
    title: String = "Community remix $id"
): StreamInfoItem = StreamInfoItem(
    ServiceList.SoundCloud.serviceId, "https://soundcloud.com/artist/track-$id",
    title, StreamType.AUDIO_STREAM
).apply {
    duration = seconds
    uploaderName = "Independent Artist"
    contentAvailability = availability
}

internal class SoundcloudFixtureSearchExtractor(
    private val items: List<InfoItem>,
    private val fetch: () -> Unit,
    val next: Page? = null
) : SearchExtractor(
    ServiceList.SoundCloud,
    SearchQueryHandler(SOUNDCLOUD_FIXTURE_API, SOUNDCLOUD_FIXTURE_API, "fixture", listOf("tracks"), "")
) {
    var pageCalls = 0
    override fun onFetchPage(downloader: Downloader) = fetch()
    override fun getSearchSuggestion() = ""
    override fun isCorrectedSearch() = false
    override fun getMetaInfo(): List<MetaInfo> = emptyList()
    override fun getInitialPage(): ListExtractor.InfoItemsPage<InfoItem> =
        ListExtractor.InfoItemsPage(items, next, emptyList())
    override fun getPage(page: Page?): ListExtractor.InfoItemsPage<InfoItem> {
        pageCalls++
        return initialPage
    }
}

internal class SoundcloudFixtureStreamExtractor(
    private val rawId: String = "7",
    private val seconds: Long = 45,
    private val fetch: () -> Unit,
    private val readStreams: () -> Unit = {}
) : StreamExtractor(
    ServiceList.SoundCloud,
    LinkHandler("https://soundcloud.com/artist/track-$rawId", "https://soundcloud.com/artist/track-$rawId", rawId)
) {
    override fun onFetchPage(downloader: Downloader) = fetch()
    override fun getId() = rawId
    override fun getName() = "Community remix"
    override fun getUploaderName() = "Independent Artist"
    override fun getUploaderUrl() = "https://soundcloud.com/artist"
    override fun getLength() = seconds
    override fun getThumbnails() = emptyList<org.schabi.newpipe.extractor.Image>()
    override fun getStreamType() = StreamType.AUDIO_STREAM
    override fun getVideoStreams() = emptyList<VideoStream>()
    override fun getVideoOnlyStreams() = emptyList<VideoStream>()
    override fun getAudioStreams(): List<AudioStream> {
        readStreams()
        return listOf(AudioStream.Builder()
            .setId("hls_aac_160k")
            .setContent("https://cf-hls-media.sndcdn.com/fixture-full.m3u8", true)
            .setMediaFormat(MediaFormat.M4A)
            .setDeliveryMethod(DeliveryMethod.HLS)
            .setAverageBitrate(160)
            .build())
    }
}
