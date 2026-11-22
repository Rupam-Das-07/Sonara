package com.example.sonara.data.remote.extractor

import java.util.Locale

/** Option B: only an affirmative full-length playback decision may reach search/playback. */
enum class SoundcloudAvailability {
    FULL_LENGTH,
    PREVIEW_ONLY,
    UNAVAILABLE,
    UNKNOWN
}

/** Raw availability facts only. Missing fields stay missing; stream URLs are never evidence. */
internal data class SoundcloudTrackMetadata(
    val policy: String? = null,
    val access: String? = null,
    val snipped: Boolean? = null,
    val durationMs: Long? = null,
    val fullDurationMs: Long? = null,
    val monetizationModel: String? = null,
    val streamable: Boolean? = null,
    val hasShortTranscoding: Boolean = false,
    val malformed: Boolean = false
) {
    fun availability(): SoundcloudAvailability {
        val policy = policy?.uppercase(Locale.ROOT)
        val access = access?.lowercase(Locale.ROOT)
        val monetization = monetizationModel?.uppercase(Locale.ROOT)

        if (policy in setOf("BLOCK", "BLOCKED", "UNAVAILABLE") ||
            access in setOf("blocked", "unavailable", "unplayable", "denied") ||
            streamable == false
        ) return SoundcloudAvailability.UNAVAILABLE

        if (policy in setOf("SNIP", "SNIPPET", "PREVIEW") ||
            access in setOf("preview", "snippet") || snipped == true || hasShortTranscoding ||
            (durationMs != null && fullDurationMs != null && durationMs > 0 && durationMs < fullDurationMs)
        ) return SoundcloudAvailability.PREVIEW_ONLY

        if (malformed ||
            (policy != null && policy !in setOf("ALLOW", "MONETIZE")) ||
            (access != null && access != "playable") ||
            (monetization != null && monetization !in setOf(
                "NOT_APPLICABLE", "AD_SUPPORTED", "SUB_HIGH_TIER", "SUB_MID_TIER"
            )) ||
            (durationMs != null && durationMs <= 0) ||
            (fullDurationMs != null && fullDurationMs <= 0) ||
            (durationMs != null && fullDurationMs != null && durationMs > fullDurationMs)
        ) return SoundcloudAvailability.UNKNOWN

        // Subscription/ad models neither grant access nor establish a snippet on their own.
        // An explicit playable policy/access AND full-length evidence are both required.
        val playable = policy == "ALLOW" || policy == "MONETIZE" || access == "playable"
        val fullLength = snipped == false ||
            (durationMs != null && fullDurationMs != null && durationMs == fullDurationMs)
        return if (playable && fullLength) {
            SoundcloudAvailability.FULL_LENGTH
        } else {
            SoundcloudAvailability.UNKNOWN
        }
    }
}
