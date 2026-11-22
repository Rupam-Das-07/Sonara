package com.example.sonara.data.remote.extractor

import com.example.sonara.domain.model.soundcloud.SoundcloudAudioStream
import com.example.sonara.domain.model.soundcloud.SoundcloudDeliveryMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod

class SoundcloudBitrateNormalizationTest {

    private fun buildStream(
        id: String,
        content: String = "https://audio.sndcdn.com/media/stream",
        format: MediaFormat,
        deliveryMethod: DeliveryMethod,
        bitrate: Int,
        averageBitrate: Int = 0
    ): AudioStream {
        val stream = AudioStream.Builder()
            .setId(id)
            .setContent(content, true)
            .setMediaFormat(format)
            .setDeliveryMethod(deliveryMethod)
            .setAverageBitrate(averageBitrate)
            .build()
        if (bitrate != 0) {
            val field = AudioStream::class.java.getDeclaredField("bitrate")
            field.isAccessible = true
            field.setInt(stream, bitrate)
        }
        return stream
    }

    @Test
    fun `mapAudioStreams normalizes 128000 bps MP3 when averageBitrate is 0`() {
        val stream = buildStream(
            id = "mp3_128k_bps",
            format = MediaFormat.MP3,
            deliveryMethod = DeliveryMethod.PROGRESSIVE_HTTP,
            bitrate = 128_000,
            averageBitrate = 0
        )
        val mapped = SoundcloudTrackExtractor.mapAudioStreams(listOf(stream))
        assertEquals(1, mapped.size)
        assertEquals(128, mapped[0].bitrateKbps)
        assertEquals(SoundcloudAudioStream.FORMAT_MP3, mapped[0].mediaFormat)
        assertEquals(SoundcloudDeliveryMethod.PROGRESSIVE_HTTP, mapped[0].deliveryMethod)
    }

    @Test
    fun `mapAudioStreams normalizes 160000 bps AAC HLS when averageBitrate is negative`() {
        val stream = buildStream(
            id = "aac_160k_bps",
            content = "https://cf-hls-media.sndcdn.com/playlist.m3u8",
            format = MediaFormat.M4A,
            deliveryMethod = DeliveryMethod.HLS,
            bitrate = 160_000,
            averageBitrate = -1
        )
        val mapped = SoundcloudTrackExtractor.mapAudioStreams(listOf(stream))
        assertEquals(1, mapped.size)
        assertEquals(160, mapped[0].bitrateKbps)
        assertEquals(SoundcloudAudioStream.FORMAT_AAC, mapped[0].mediaFormat)
        assertEquals(SoundcloudDeliveryMethod.HLS, mapped[0].deliveryMethod)
    }

    @Test
    fun `mapAudioStreams normalizes 64000 bps Opus HLS when averageBitrate is 0`() {
        val stream = buildStream(
            id = "opus_64k_bps",
            content = "https://cf-hls-media.sndcdn.com/playlist.m3u8",
            format = MediaFormat.OPUS,
            deliveryMethod = DeliveryMethod.HLS,
            bitrate = 64_000,
            averageBitrate = 0
        )
        val mapped = SoundcloudTrackExtractor.mapAudioStreams(listOf(stream))
        assertEquals(1, mapped.size)
        assertEquals(64, mapped[0].bitrateKbps)
        assertEquals(SoundcloudAudioStream.FORMAT_OPUS, mapped[0].mediaFormat)
        assertEquals(SoundcloudDeliveryMethod.HLS, mapped[0].deliveryMethod)
    }

    @Test
    fun `mapAudioStreams prefers positive averageBitrate when both averageBitrate and bitrate are present in bps`() {
        val stream = buildStream(
            id = "mp3_both_bps",
            format = MediaFormat.MP3,
            deliveryMethod = DeliveryMethod.PROGRESSIVE_HTTP,
            bitrate = 128_000,
            averageBitrate = 128_000
        )
        val mapped = SoundcloudTrackExtractor.mapAudioStreams(listOf(stream))
        assertEquals(1, mapped.size)
        assertEquals(128, mapped[0].bitrateKbps)
    }

    @Test
    fun `mapAudioStreams preserves existing kbps test values without double division`() {
        val stream = buildStream(
            id = "aac_160k_legacy",
            content = "https://cf-hls-media.sndcdn.com/playlist.m3u8",
            format = MediaFormat.M4A,
            deliveryMethod = DeliveryMethod.HLS,
            bitrate = 160,
            averageBitrate = 160
        )
        val mapped = SoundcloudTrackExtractor.mapAudioStreams(listOf(stream))
        assertEquals(1, mapped.size)
        assertEquals(160, mapped[0].bitrateKbps)
    }

    @Test
    fun `mapAudioStreams rejects streams when both averageBitrate and bitrate are invalid`() {
        val stream = buildStream(
            id = "zero_bitrates",
            format = MediaFormat.MP3,
            deliveryMethod = DeliveryMethod.PROGRESSIVE_HTTP,
            bitrate = 0,
            averageBitrate = 0
        )
        val mapped = SoundcloudTrackExtractor.mapAudioStreams(listOf(stream))
        assertTrue(mapped.isEmpty())
    }

    @Test
    fun `mapAudioStreams rejects unapproved bitrate presets`() {
        val stream = buildStream(
            id = "mp3_320k",
            format = MediaFormat.MP3,
            deliveryMethod = DeliveryMethod.PROGRESSIVE_HTTP,
            bitrate = 320_000,
            averageBitrate = 0
        )
        val mapped = SoundcloudTrackExtractor.mapAudioStreams(listOf(stream))
        assertTrue(mapped.isEmpty())
    }

    @Test
    fun `mapAudioStreams rejects unsupported delivery method like DASH for SoundCloud`() {
        val stream = buildStream(
            id = "mp3_dash",
            format = MediaFormat.MP3,
            deliveryMethod = DeliveryMethod.DASH,
            bitrate = 128_000,
            averageBitrate = 0
        )
        val mapped = SoundcloudTrackExtractor.mapAudioStreams(listOf(stream))
        assertTrue(mapped.isEmpty())
    }

    @Test
    fun `selectPreferredStream picks AAC HLS 160k over MP3 128k when both normalized from bps`() {
        val aac = buildStream(
            id = "aac_160",
            content = "https://cf-hls-media.sndcdn.com/aac.m3u8",
            format = MediaFormat.M4A,
            deliveryMethod = DeliveryMethod.HLS,
            bitrate = 160_000,
            averageBitrate = 0
        )
        val mp3 = buildStream(
            id = "mp3_128",
            content = "https://audio.sndcdn.com/mp3.mp3",
            format = MediaFormat.MP3,
            deliveryMethod = DeliveryMethod.PROGRESSIVE_HTTP,
            bitrate = 128_000,
            averageBitrate = 0
        )
        val mapped = SoundcloudTrackExtractor.mapAudioStreams(listOf(mp3, aac))
        assertEquals(2, mapped.size)
        val preferred = SoundcloudTrackExtractor.selectPreferredStream(mapped)
        assertNotNull(preferred)
        assertEquals(SoundcloudAudioStream.FORMAT_AAC, preferred!!.mediaFormat)
        assertEquals(160, preferred.bitrateKbps)
    }
}
