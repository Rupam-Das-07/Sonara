package com.example.sonara.data.remote.extractor

import com.example.sonara.core.error.SonaraException
import com.example.sonara.domain.model.AudioQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.services.youtube.ItagItem
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.ContentAvailability
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamExtractor
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class NewPipeAudioExtractorTest {

    private class TestDownloader : Downloader() {
        override fun execute(request: Request): Response =
            Response(200, "OK", emptyMap(), "", request.url())
    }

    private fun createMockStreamInfo(
        videoId: String = "dQw4w9WgXcQ",
        audioStreams: List<AudioStream> = emptyList(),
        contentAvailability: ContentAvailability = ContentAvailability.AVAILABLE,
        privacy: StreamExtractor.Privacy = StreamExtractor.Privacy.PUBLIC,
        ageLimit: Int = 0
    ): StreamInfo {
        return StreamInfo(
            0,
            "https://www.youtube.com/watch?v=$videoId",
            "https://youtu.be/$videoId",
            StreamType.VIDEO_STREAM,
            videoId,
            "Synthetic Title",
            0
        ).apply {
            this.audioStreams = audioStreams
            this.contentAvailability = contentAvailability
            this.privacy = privacy
            this.ageLimit = ageLimit
        }
    }

    private fun buildAudioStream(
        itag: Int,
        url: String,
        mediaFormat: MediaFormat,
        bitrate: Int
    ): AudioStream {
        val itagItem = runCatching { ItagItem.getItag(itag) }.getOrNull()
            ?: ItagItem(itag, ItagItem.ItagType.AUDIO, mediaFormat, bitrate)
        return AudioStream.Builder()
            .setId(itag.toString())
            .setContent(url, true)
            .setMediaFormat(mediaFormat)
            .setDeliveryMethod(DeliveryMethod.DASH)
            .setAverageBitrate(bitrate)
            .setItagItem(itagItem)
            .build()
    }

    private fun createExtractor(
        loadInfo: (String) -> StreamInfo,
        initialize: (Downloader) -> Result<Unit> = { Result.success(Unit) }
    ) = NewPipeAudioExtractor(
        downloader = TestDownloader(),
        initialize = initialize,
        loadInfo = loadInfo
    )

    @Test
    fun `extractAudioStream selects Opus stream and sets accurate metadata and identity`() = runTest {
        val opusStream = buildAudioStream(
            itag = 251,
            url = "https://rr1---sn-test.googlevideo.com/videoplayback?expire=1731945600&itag=251",
            mediaFormat = MediaFormat.WEBMA,
            bitrate = 160_000
        )
        val aacStream = buildAudioStream(
            itag = 140,
            url = "https://rr1---sn-test.googlevideo.com/videoplayback?expire=1731945600&itag=140",
            mediaFormat = MediaFormat.M4A,
            bitrate = 128_000
        )
        val info = createMockStreamInfo(audioStreams = listOf(aacStream, opusStream))

        val extractor = createExtractor(loadInfo = { info })

        val result = extractor.extractAudioStream("dQw4w9WgXcQ")
        assertTrue(result.isSuccess)
        val streamInfo = result.getOrThrow()

        assertEquals("dQw4w9WgXcQ", streamInfo.trackId)
        assertEquals("STANDARD", streamInfo.qualityTier)
        assertEquals("youtube", streamInfo.provider)
        assertEquals("audio/webm", streamInfo.format)
        assertEquals("opus", streamInfo.codec)
        assertEquals(160, streamInfo.bitrateKbps)
        assertEquals(1731945600000L, streamInfo.expiresAt)

        val selected = streamInfo.selectedStream
        assertNotNull(selected)
        assertEquals("251", selected?.formatId)
        assertEquals("opus", selected?.codec)
        assertEquals("audio/webm", selected?.mimeType)
        assertEquals(true, selected?.isAudioOnly)
        assertEquals(160, selected?.bitrateKbps)
        assertTrue(selected?.identity?.matches(Regex("[a-f0-9]{64}")) == true)
        assertTrue(streamInfo.streamUrl.contains("stream_identity=${selected?.identity}"))
    }

    @Test
    fun `extractAudioStream selects AAC stream when Opus is absent`() = runTest {
        val aacStream = buildAudioStream(
            itag = 140,
            url = "https://rr1---sn-test.googlevideo.com/videoplayback?expire=1731945600&itag=140",
            mediaFormat = MediaFormat.M4A,
            bitrate = 128_000
        )
        val info = createMockStreamInfo(audioStreams = listOf(aacStream))

        val extractor = createExtractor(loadInfo = { info })

        val result = extractor.extractAudioStream("dQw4w9WgXcQ")
        assertTrue(result.isSuccess)
        val streamInfo = result.getOrThrow()

        assertEquals("audio/mp4", streamInfo.format)
        assertEquals("aac", streamInfo.codec)
        assertEquals(128, streamInfo.bitrateKbps)
        assertEquals("140", streamInfo.selectedStream?.formatId)
    }

    @Test
    fun `extractAudioStream ranks multiple streams by bitrate descending`() = runTest {
        val lowOpus = buildAudioStream(
            itag = 249,
            url = "https://rr1---sn-test.googlevideo.com/videoplayback?itag=249",
            mediaFormat = MediaFormat.WEBMA,
            bitrate = 50_000
        )
        val medOpus = buildAudioStream(
            itag = 250,
            url = "https://rr1---sn-test.googlevideo.com/videoplayback?itag=250",
            mediaFormat = MediaFormat.WEBMA,
            bitrate = 70_000
        )
        val aacStream = buildAudioStream(
            itag = 140,
            url = "https://rr1---sn-test.googlevideo.com/videoplayback?itag=140",
            mediaFormat = MediaFormat.M4A,
            bitrate = 128_000
        )
        val highOpus = buildAudioStream(
            itag = 251,
            url = "https://rr1---sn-test.googlevideo.com/videoplayback?itag=251",
            mediaFormat = MediaFormat.WEBMA,
            bitrate = 160_000
        )
        val info = createMockStreamInfo(audioStreams = listOf(lowOpus, medOpus, aacStream, highOpus))

        val extractor = createExtractor(loadInfo = { info })

        val result = extractor.extractAudioStream("dQw4w9WgXcQ")
        assertTrue(result.isSuccess)
        assertEquals("251", result.getOrThrow().selectedStream?.formatId)
    }

    @Test
    fun `extractAudioStream fails when audioStreams list is empty`() = runTest {
        val info = createMockStreamInfo(audioStreams = emptyList())

        val extractor = createExtractor(loadInfo = { info })

        val result = extractor.extractAudioStream("dQw4w9WgXcQ")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SonaraException.ProviderUnavailableException)
    }

    @Test
    fun `extractAudioStream filters out blank or non-http URLs`() = runTest {
        val invalidStream1 = buildAudioStream(
            itag = 251,
            url = "   ",
            mediaFormat = MediaFormat.WEBMA,
            bitrate = 160_000
        )
        val invalidStream2 = buildAudioStream(
            itag = 140,
            url = "ftp://invalid.stream/audio",
            mediaFormat = MediaFormat.M4A,
            bitrate = 128_000
        )
        val validStream = buildAudioStream(
            itag = 250,
            url = "https://valid.googlevideo.com/audio",
            mediaFormat = MediaFormat.WEBMA,
            bitrate = 70_000
        )
        val info = createMockStreamInfo(audioStreams = listOf(invalidStream1, invalidStream2, validStream))

        val extractor = createExtractor(loadInfo = { info })

        val result = extractor.extractAudioStream("dQw4w9WgXcQ")
        assertTrue(result.isSuccess)
        assertEquals("250", result.getOrThrow().selectedStream?.formatId)
    }

    @Test
    fun `extractAudioStream rejects blank videoId with NotFoundException`() = runTest {
        val extractor = createExtractor(loadInfo = { createMockStreamInfo() })

        val result = extractor.extractAudioStream("   ")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SonaraException.NotFoundException)
    }

    @Test
    fun `extractAudioStream rejects invalid video identifier with ParsingException`() = runTest {
        val extractor = createExtractor(loadInfo = { createMockStreamInfo() })

        val result = extractor.extractAudioStream("invalid_length_id")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SonaraException.ParsingException)
    }

    @Test
    fun `extractAudioStream normalizes yt- prefix and YouTube URLs`() = runTest {
        var requestedUrl: String? = null
        val stream = buildAudioStream(
            itag = 251,
            url = "https://rr1.googlevideo.com/videoplayback",
            mediaFormat = MediaFormat.WEBMA,
            bitrate = 160_000
        )
        val extractor = createExtractor(
            loadInfo = { url ->
                requestedUrl = url
                createMockStreamInfo("dQw4w9WgXcQ", audioStreams = listOf(stream))
            }
        )

        // Test yt- prefix
        val res1 = extractor.extractAudioStream("yt-dQw4w9WgXcQ")
        assertTrue(res1.isSuccess)
        assertEquals("dQw4w9WgXcQ", res1.getOrThrow().trackId)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", requestedUrl)

        // Test watch URL
        val res2 = extractor.extractAudioStream("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertTrue(res2.isSuccess)
        assertEquals("dQw4w9WgXcQ", res2.getOrThrow().trackId)

        // Test youtu.be URL
        val res3 = extractor.extractAudioStream("https://youtu.be/dQw4w9WgXcQ")
        assertTrue(res3.isSuccess)
        assertEquals("dQw4w9WgXcQ", res3.getOrThrow().trackId)
    }

    @Test
    fun `extractAudioStream rejects private or age-restricted content`() = runTest {
        val stream = buildAudioStream(251, "https://rr1.googlevideo.com", MediaFormat.WEBMA, 160_000)
        val privateInfo = createMockStreamInfo(
            audioStreams = listOf(stream),
            privacy = StreamExtractor.Privacy.PRIVATE
        )
        val extractor = createExtractor(loadInfo = { privateInfo })

        val result = extractor.extractAudioStream("dQw4w9WgXcQ")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SonaraException.ProviderUnavailableException)
    }

    @Test
    fun `extractAudioStream maps IOException to NetworkException`() = runTest {
        val extractor = createExtractor(
            loadInfo = { throw IOException("Connection refused") }
        )

        val result = extractor.extractAudioStream("dQw4w9WgXcQ")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SonaraException.NetworkException)
    }

    @Test
    fun `extractAudioStream rethrows CancellationException`() = runTest {
        val extractor = createExtractor(
            loadInfo = { throw CancellationException("Cancelled") }
        )

        var caughtCancellation = false
        try {
            extractor.extractAudioStream("dQw4w9WgXcQ")
        } catch (_: CancellationException) {
            caughtCancellation = true
        }

        assertTrue(caughtCancellation)
    }
}
