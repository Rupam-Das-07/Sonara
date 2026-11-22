package com.example.sonara.data.remote.extractor

import org.junit.Assert.assertEquals
import org.junit.Test

class SoundcloudAvailabilityTest {
    private fun full(duration: Long = 180_000L) = SoundcloudTrackMetadata(
        policy = "ALLOW", durationMs = duration, fullDurationMs = duration, snipped = false,
        monetizationModel = "NOT_APPLICABLE"
    )

    @Test fun `explicit full length playable metadata is eligible`() {
        assertEquals(SoundcloudAvailability.FULL_LENGTH, full().availability())
    }

    @Test fun `legitimate short full length uploads have no duration cutoff`() {
        for (duration in listOf(1_000L, 30_000L, 35_000L, 45_000L, 60_000L)) {
            assertEquals("duration=$duration", SoundcloudAvailability.FULL_LENGTH, full(duration).availability())
        }
    }

    @Test fun `policy snip and explicit snippet flags reject even with an allow signal`() {
        assertEquals(SoundcloudAvailability.PREVIEW_ONLY, full().copy(policy = "SNIP").availability())
        assertEquals(SoundcloudAvailability.PREVIEW_ONLY, full().copy(snipped = true).availability())
        assertEquals(SoundcloudAvailability.PREVIEW_ONLY, full().copy(access = "preview").availability())
    }

    @Test fun `truncated provider duration rejects even a long preview`() {
        assertEquals(SoundcloudAvailability.PREVIEW_ONLY, full().copy(fullDurationMs = 600_000L).availability())
        assertEquals(SoundcloudAvailability.PREVIEW_ONLY, full().copy(hasShortTranscoding = true).availability())
    }

    @Test fun `explicit blocking overrides apparently full length metadata`() {
        assertEquals(SoundcloudAvailability.UNAVAILABLE, full().copy(policy = "BLOCK").availability())
        for (access in listOf("blocked", "unavailable", "unplayable", "denied")) {
            assertEquals(SoundcloudAvailability.UNAVAILABLE, full().copy(access = access).availability())
        }
        assertEquals(SoundcloudAvailability.UNAVAILABLE, full().copy(streamable = false).availability())
    }

    @Test fun `missing and unknown metadata never establish availability`() {
        assertEquals(SoundcloudAvailability.UNKNOWN, SoundcloudTrackMetadata().availability())
        assertEquals(SoundcloudAvailability.UNKNOWN, full().copy(policy = null).availability())
        assertEquals(SoundcloudAvailability.UNKNOWN, full().copy(policy = "UNKNOWN").availability())
        assertEquals(SoundcloudAvailability.UNKNOWN, full().copy(access = "unknown").availability())
    }

    @Test fun `duration or non snippet evidence alone cannot grant playback`() {
        assertEquals(SoundcloudAvailability.UNKNOWN, full().copy(policy = null, access = null).availability())
        assertEquals(SoundcloudAvailability.UNKNOWN, SoundcloudTrackMetadata(durationMs = 600_000L).availability())
    }

    @Test fun `allow status requires full length evidence`() {
        assertEquals(SoundcloudAvailability.UNKNOWN, SoundcloudTrackMetadata(policy = "ALLOW").availability())
        assertEquals(SoundcloudAvailability.UNKNOWN,
            SoundcloudTrackMetadata(policy = "MONETIZE", durationMs = 180_000L).availability())
    }

    @Test fun `playable access can confirm full playback without a policy field`() {
        assertEquals(SoundcloudAvailability.FULL_LENGTH, full().copy(policy = null, access = "playable").availability())
    }

    @Test fun `matching full duration is authoritative without a snipped field`() {
        assertEquals(SoundcloudAvailability.FULL_LENGTH, full(35_000L).copy(snipped = null).availability())
    }

    @Test fun `explicit non snippet with playable policy needs no guessed duration`() {
        assertEquals(SoundcloudAvailability.FULL_LENGTH,
            SoundcloudTrackMetadata(policy = "ALLOW", snipped = false).availability())
    }

    @Test fun `monetization does not grant access or imply a preview by itself`() {
        assertEquals(SoundcloudAvailability.FULL_LENGTH,
            full().copy(policy = "MONETIZE", monetizationModel = "AD_SUPPORTED").availability())
        assertEquals(SoundcloudAvailability.UNKNOWN,
            full().copy(policy = null, monetizationModel = "SUB_HIGH_TIER").availability())
        assertEquals(SoundcloudAvailability.FULL_LENGTH,
            full().copy(monetizationModel = "SUB_HIGH_TIER").availability())
    }

    @Test fun `conflicting malformed and unrecognized facts reject conservatively`() {
        for (metadata in listOf(
            full().copy(fullDurationMs = 1_000L),
            full().copy(durationMs = 0),
            full().copy(fullDurationMs = -1),
            full().copy(malformed = true),
            full().copy(monetizationModel = "NEW_UNKNOWN_MODEL"),
            full().copy(policy = "NEW_UNKNOWN_POLICY")
        )) assertEquals(SoundcloudAvailability.UNKNOWN, metadata.availability())
    }
}
