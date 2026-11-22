package com.example.sonara.playback.client

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import com.example.sonara.domain.model.AudioQuality
import org.junit.Assert.*
import org.junit.Test

class PlaybackAudioFormatTest {
    @Test fun `documented format profiles use existing labels and actual rates`() {
        listOf(
            Triple(MimeTypes.AUDIO_AAC, 320_000, AudioQuality.VERY_HIGH),
            Triple(MimeTypes.AUDIO_AAC, 128_000, AudioQuality.HIGH),
            Triple(MimeTypes.AUDIO_AAC, 160_000, AudioQuality.HIGH),
            Triple(MimeTypes.AUDIO_OPUS, 160_000, AudioQuality.HIGH),
            Triple(MimeTypes.AUDIO_OPUS, 64_000, AudioQuality.HIGH),
            Triple(MimeTypes.AUDIO_MPEG, 128_000, AudioQuality.HIGH)
        ).forEach { (mime, bitrate, quality) ->
            val actual = PlaybackAudioFormat.fromTracks("track", tracks(format(mime, bitrate)))!!
            assertEquals(quality, actual.quality)
            assertEquals(bitrate / 1000, actual.bitrateKbps)
            assertNotNull(actual.codecLabel)
        }
    }

    @Test fun `nominal profiles accept container rounding tolerance but exclude non-nominal bitrates`() {
        // Tolerated frame-quantization around nominal profiles
        assertEquals(AudioQuality.VERY_HIGH, PlaybackAudioFormat("t", 319_420, MimeTypes.AUDIO_AAC).quality)
        assertEquals(AudioQuality.VERY_HIGH, PlaybackAudioFormat("t", 320_800, MimeTypes.AUDIO_AAC).quality)
        assertEquals(AudioQuality.HIGH, PlaybackAudioFormat("t", 127_800, MimeTypes.AUDIO_AAC).quality)
        assertEquals(AudioQuality.HIGH, PlaybackAudioFormat("t", 160_400, MimeTypes.AUDIO_AAC).quality)
        assertEquals(AudioQuality.HIGH, PlaybackAudioFormat("t", 64_200, MimeTypes.AUDIO_OPUS).quality)
        assertEquals(AudioQuality.HIGH, PlaybackAudioFormat("t", 159_800, MimeTypes.AUDIO_OPUS).quality)
        assertEquals(AudioQuality.HIGH, PlaybackAudioFormat("t", 128_200, MimeTypes.AUDIO_MPEG).quality)

        // Non-nominal / unclassified bitrates must remain unclassified without an invented tier
        listOf(326_000, 328_000, 346_000, 192_000, 256_000).forEach { bps ->
            val format = PlaybackAudioFormat("t", bps, MimeTypes.AUDIO_AAC)
            assertNull(format.quality)
            assertEquals(bps / 1000, format.bitrateKbps)
            assertEquals("AAC", format.codecLabel)
        }
    }

    @Test fun `video playback tracks are strictly rejected from audio format extraction`() {
        // Combined audio and video tracks (standard video stream)
        val videoAndAudio = Tracks(listOf(
            Tracks.Group(TrackGroup(format(MimeTypes.AUDIO_AAC, 320_000)), false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true)),
            Tracks.Group(TrackGroup(format(MimeTypes.VIDEO_H264, 2_000_000)), false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true))
        ))
        assertNull(PlaybackAudioFormat.fromTracks("video_track", videoAndAudio))

        // Video only track
        val videoOnly = tracks(format(MimeTypes.VIDEO_H264, 2_000_000))
        assertNull(PlaybackAudioFormat.fromTracks("video_track", videoOnly))
    }

    @Test fun `selected lower format wins over available very high format`() {
        val actual = PlaybackAudioFormat.fromTracks("track", Tracks(listOf(Tracks.Group(
            TrackGroup(format(MimeTypes.AUDIO_AAC, 320_000), format(MimeTypes.AUDIO_AAC, 128_000)),
            false, intArrayOf(C.FORMAT_HANDLED, C.FORMAT_HANDLED), booleanArrayOf(false, true)
        ))))!!
        assertEquals(AudioQuality.HIGH, actual.quality)
        assertEquals(128, actual.bitrateKbps)
    }

    @Test fun `missing average bitrate never falls back to peak or format defaults`() {
        listOf(Format.NO_VALUE, 0, -10).forEach { bitrate ->
            val format = format(MimeTypes.AUDIO_AAC, bitrate).buildUpon().setPeakBitrate(320_000).build()
            assertNull(PlaybackAudioFormat.fromTracks("track", tracks(format)))
        }
    }

    @Test fun `bitrate alone cannot establish quality`() {
        val unsupported = PlaybackAudioFormat("track", 320_000, MimeTypes.AUDIO_FLAC)
        assertNull(unsupported.quality)
        assertNull(unsupported.codecLabel)
        val unclassifiedAac = PlaybackAudioFormat("track", 192_000, MimeTypes.AUDIO_AAC)
        assertNull(unclassifiedAac.quality)
        assertEquals(192, unclassifiedAac.bitrateKbps)
        assertNull(PlaybackAudioFormat("track", 320_000, MimeTypes.AUDIO_OPUS).quality)
    }

    @Test fun `ambiguous adaptive selection and video bitrate are unavailable`() {
        val adaptive = Tracks(listOf(Tracks.Group(
            TrackGroup(format(MimeTypes.AUDIO_AAC, 128_000), format(MimeTypes.AUDIO_AAC, 320_000)),
            true, intArrayOf(C.FORMAT_HANDLED, C.FORMAT_HANDLED), booleanArrayOf(true, true)
        )))
        assertNull(PlaybackAudioFormat.fromTracks("track", adaptive))
        assertNull(PlaybackAudioFormat.fromTracks("track", tracks(format(MimeTypes.VIDEO_H264, 320_000))))
        assertNull(PlaybackAudioFormat.fromTracks("track", Tracks.EMPTY))
    }

    @Test fun `missing identity or mismatched active track cannot expose metadata`() {
        val actual = PlaybackAudioFormat("a", 160_000, MimeTypes.AUDIO_OPUS)
        assertNull(actual.forMediaId("b"))
        assertNull(actual.forMediaId(null))
        assertNull(PlaybackAudioFormat.fromTracks("", tracks(format(MimeTypes.AUDIO_OPUS, 160_000))))
        assertEquals(actual, actual.forMediaId("a"))
    }

    @Test fun `units are decimal kbps rounded for an approximate average display`() {
        assertEquals(160, PlaybackAudioFormat("track", 159_950, MimeTypes.AUDIO_OPUS).bitrateKbps)
    }

    @Test fun `authoritative VERY_HIGH metadata propagates quality tier across measured rates 319, 328, 334, 346 kbps AAC`() {
        listOf(319_000, 328_000, 334_000, 346_000).forEach { bps ->
            val format = PlaybackAudioFormat(
                mediaId = "track_vh",
                averageBitrateBps = bps,
                sampleMimeType = MimeTypes.AUDIO_AAC,
                resolvedTier = "VERY_HIGH",
                resolvedProvider = "jiosaavn",
                nominalBitrateKbps = 320
            )
            assertEquals(AudioQuality.VERY_HIGH, format.quality)
            assertEquals(bps / 1000, format.bitrateKbps)
            assertEquals("AAC", format.codecLabel)
            assertEquals("VERY_HIGH", format.resolvedTier)
            assertEquals("jiosaavn", format.resolvedProvider)
        }
    }

    @Test fun `authoritative HIGH metadata propagates quality tier with measured 161 kbps AAC`() {
        val format = PlaybackAudioFormat(
            mediaId = "track_h",
            averageBitrateBps = 161_200,
            sampleMimeType = MimeTypes.AUDIO_AAC,
            resolvedTier = "HIGH",
            resolvedProvider = "jiosaavn",
            nominalBitrateKbps = 160
        )
        assertEquals(AudioQuality.HIGH, format.quality)
        assertEquals(161, format.bitrateKbps)
        assertEquals("AAC", format.codecLabel)
    }

    @Test fun `authoritative STANDARD tier suppresses tier label and displays honest technical telemetry`() {
        val format = PlaybackAudioFormat(
            mediaId = "track_std",
            averageBitrateBps = 160_000,
            sampleMimeType = MimeTypes.AUDIO_OPUS,
            resolvedTier = "STANDARD",
            resolvedProvider = "youtube",
            nominalBitrateKbps = 160
        )
        // Must be null so UI renders honest technical format "~160 kbps Opus" rather than claiming VERY_HIGH / HIGH
        assertNull(format.quality)
        assertEquals(160, format.bitrateKbps)
        assertEquals("Opus", format.codecLabel)
    }

    @Test fun `conflicting stream metadata rejects invalid claims and suppresses tier label`() {
        // YouTube claiming VERY_HIGH must be rejected
        val ytFakeVeryHigh = PlaybackAudioFormat(
            mediaId = "track_yt_vh",
            averageBitrateBps = 160_000,
            sampleMimeType = MimeTypes.AUDIO_OPUS,
            resolvedTier = "VERY_HIGH",
            resolvedProvider = "youtube"
        )
        assertNull("YouTube stream cannot claim VERY_HIGH", ytFakeVeryHigh.quality)
        assertEquals(160, ytFakeVeryHigh.bitrateKbps)
        assertEquals("Opus", ytFakeVeryHigh.codecLabel)

        // SoundCloud claiming VERY_HIGH must be rejected
        val scFakeVeryHigh = PlaybackAudioFormat(
            mediaId = "track_sc_vh",
            averageBitrateBps = 160_000,
            sampleMimeType = MimeTypes.AUDIO_OPUS,
            resolvedTier = "VERY_HIGH",
            resolvedProvider = "soundcloud"
        )
        assertNull("SoundCloud stream cannot claim VERY_HIGH", scFakeVeryHigh.quality)

        // YouTube claiming HIGH must be rejected
        val ytFakeHigh = PlaybackAudioFormat(
            mediaId = "track_yt_h",
            averageBitrateBps = 160_000,
            sampleMimeType = MimeTypes.AUDIO_OPUS,
            resolvedTier = "HIGH",
            resolvedProvider = "youtube"
        )
        assertNull("YouTube stream cannot claim HIGH", ytFakeHigh.quality)
    }

    @Test fun `offline provider with VERY_HIGH and HIGH is validated and propagated`() {
        val offlineVeryHigh = PlaybackAudioFormat(
            mediaId = "offline_vh",
            averageBitrateBps = 328_000,
            sampleMimeType = MimeTypes.AUDIO_AAC,
            resolvedTier = "VERY_HIGH",
            resolvedProvider = "offline",
            nominalBitrateKbps = 320
        )
        assertEquals(AudioQuality.VERY_HIGH, offlineVeryHigh.quality)

        val offlineHigh = PlaybackAudioFormat(
            mediaId = "offline_h",
            averageBitrateBps = 161_000,
            sampleMimeType = MimeTypes.AUDIO_AAC,
            resolvedTier = "HIGH",
            resolvedProvider = "offline",
            nominalBitrateKbps = 160
        )
        assertEquals(AudioQuality.HIGH, offlineHigh.quality)
    }

    @Test fun `registry stores, isolates per track, and clears metadata properly`() {
        ResolvedStreamMetadataRegistry.clear()
        ResolvedStreamMetadataRegistry.register("track_1", "VERY_HIGH", "jiosaavn", 320)
        val meta1 = ResolvedStreamMetadataRegistry.get("track_1")
        assertNotNull(meta1)
        assertEquals("VERY_HIGH", meta1?.qualityTier)
        assertEquals("jiosaavn", meta1?.provider)
        assertEquals(320, meta1?.nominalBitrateKbps)

        // Independent track cannot see track_1 metadata
        assertNull(ResolvedStreamMetadataRegistry.get("track_2"))

        // Clear removes all
        ResolvedStreamMetadataRegistry.clear()
        assertNull(ResolvedStreamMetadataRegistry.get("track_1"))
    }

    @Test fun `AUTO progressive Opus without Media3 average uses resolved bitrate without a tier`() {
        val actual = PlaybackAudioFormat.fromTracks(
            "auto", tracks(format(MimeTypes.AUDIO_OPUS, Format.NO_VALUE)),
            resolvedTier = "STANDARD", resolvedProvider = "youtube", nominalBitrateKbps = 137,
            selectedStream = youtubeSelectedStream()
        )
        assertNotNull(actual)
        assertEquals(137, actual?.bitrateKbps)
        assertEquals("Opus", actual?.codecLabel)
        assertNull(actual?.quality)
        assertNotNull(actual?.forMediaId("auto"))
        assertNull(actual?.forMediaId("other"))
    }

    @Test fun `measured bitrate outranks nominal profile without snapping to a preset`() {
        val actual = PlaybackAudioFormat.fromTracks(
            "jio", tracks(format(MimeTypes.AUDIO_AAC, 346_000)),
            "VERY_HIGH", "jiosaavn", 320
        )!!
        assertEquals(346, actual.bitrateKbps)
        assertEquals(AudioQuality.VERY_HIGH, actual.quality)
    }

    @Test fun `offline quality-derived nominal and conflicting metadata cannot fill missing average`() {
        val missing = tracks(format(MimeTypes.AUDIO_AAC, Format.NO_VALUE))
        assertNull(PlaybackAudioFormat.fromTracks("offline", missing, "AUTO", "offline", 160))
        assertNull(PlaybackAudioFormat.fromTracks("offline", missing, "VERY_HIGH", "offline", 320))
        assertNull(PlaybackAudioFormat.fromTracks("bad", missing, "VERY_HIGH", "youtube", 320))
        assertNull(PlaybackAudioFormat.fromTracks("bad", missing, "VERY_HIGH", "jiosaavn", 160))
        assertNull(PlaybackAudioFormat.fromTracks("unknown", missing, null, null, 160))
    }

    @Test fun `verified provider profiles can fill missing averages without changing selection`() {
        listOf(
            Triple("jiosaavn", "HIGH", 160), Triple("jiosaavn", "VERY_HIGH", 320),
            Triple("soundcloud", "STANDARD", 160)
        ).forEach { (provider, tier, nominal) ->
            val actual = PlaybackAudioFormat.fromTracks(
                "track", tracks(format(MimeTypes.AUDIO_AAC, Format.NO_VALUE)), tier, provider, nominal
            )
            assertEquals(nominal, actual?.bitrateKbps)
        }
    }

    @Test fun `resolved bitrate does not bypass ambiguous selection or missing codec`() {
        val candidates = Tracks(listOf(Tracks.Group(
            TrackGroup(format(MimeTypes.AUDIO_OPUS, Format.NO_VALUE), format(MimeTypes.AUDIO_OPUS, 160_000)),
            true, intArrayOf(C.FORMAT_HANDLED, C.FORMAT_HANDLED), booleanArrayOf(true, true)
        )))
        assertNull(PlaybackAudioFormat.fromTracks("auto", candidates, "STANDARD", "youtube", 137))
        assertNull(PlaybackAudioFormat.fromTracks("auto", Tracks.EMPTY, "STANDARD", "youtube", 137))
        assertNull(PlaybackAudioFormat.fromTracks("auto", tracks(Format.Builder().build()), "STANDARD", "youtube", 137))
        assertNull(PlaybackAudioFormat.fromTracks("auto", tracks(format(MimeTypes.AUDIO_OPUS, Format.NO_VALUE)), "STANDARD", "youtube", 0))
    }

    @Test fun `YouTube fallback rejects unbound muxed codec mismatch and conflicting bitrate`() {
        val missing = tracks(format(MimeTypes.AUDIO_OPUS, Format.NO_VALUE))
        listOf(null, youtubeSelectedStream().copy(isAudioOnly = false),
            youtubeSelectedStream().copy(codec = "aac"), youtubeSelectedStream().copy(bitrateKbps = 999)
        ).forEach { descriptor ->
            assertNull(PlaybackAudioFormat.fromTracks("auto", missing, "STANDARD", "youtube", 137, descriptor))
        }
    }

    private fun format(mime: String, bitrate: Int) = Format.Builder()
        .setSampleMimeType(mime).setAverageBitrate(bitrate).build()

    private fun tracks(format: Format) = Tracks(listOf(Tracks.Group(
        TrackGroup(format), false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true)
    )))
}
