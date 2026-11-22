package com.example.sonara.playback.client

import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import com.example.sonara.domain.model.AudioQuality
import com.example.sonara.domain.model.SelectedAudioStream
import kotlin.math.roundToInt

/** Selected format plus verified resolved metadata for one active Media3 item; never a preference. */
data class PlaybackAudioFormat(
    val mediaId: String,
    val averageBitrateBps: Int,
    val sampleMimeType: String,
    val resolvedTier: String? = null,
    val resolvedProvider: String? = null,
    val nominalBitrateKbps: Int? = null,
    val selectedStream: SelectedAudioStream? = null
) {
    /**
     * Prefer Media3's selected average, preserving container rates such as AAC 346/161.
     * Progressive WebM often omits it: use the resolved stream's declared bitrate then.
     * Conversion to whole decimal Kbps is display precision, never snapping to a preset.
     * Zero means neither source supplied a trustworthy bitrate; peak bitrate is not used.
     */
    val bitrateKbps: Int
        get() = if (averageBitrateBps >= 1000) (averageBitrateBps / 1000.0).roundToInt()
            else trustedNominalBitrateKbps ?: 0

    private val trustedNominalBitrateKbps: Int?
        get() {
            val nominal = nominalBitrateKbps?.takeIf { it > 0 } ?: return null
            val tier = resolvedTier?.trim()?.uppercase()
            val trusted = when (resolvedProvider?.trim()?.lowercase()) {
                // SonaraBackendClient accepts only the explicit selected-format field,
                // never the old YouTube 160 kbps default. STANDARD is not a quality tier.
                "youtube" -> tier == "STANDARD" && selectedStream?.let { selected ->
                    selected.isAudioOnly && selected.identity.matches(Regex("[a-f0-9]{64}")) &&
                        nominal == selected.bitrateKbps && when (sampleMimeType) {
                            MimeTypes.AUDIO_OPUS -> selected.codec == "opus" && selected.mimeType == "audio/webm"
                            MimeTypes.AUDIO_AAC -> selected.codec == "aac" && selected.mimeType == "audio/mp4"
                            MimeTypes.AUDIO_MPEG -> selected.codec == "mp3" && selected.mimeType == "audio/mpeg"
                            else -> false
                        }
                } == true
                "jiosaavn" -> sampleMimeType == MimeTypes.AUDIO_AAC &&
                    ((tier == "HIGH" && nominal == 160) || (tier == "VERY_HIGH" && nominal == 320))
                // Existing Phase 2A verifies these exact provider profiles during extraction.
                "soundcloud" -> tier == "STANDARD" && when (sampleMimeType) {
                    MimeTypes.AUDIO_AAC -> nominal == 160
                    MimeTypes.AUDIO_MPEG -> nominal == 128
                    MimeTypes.AUDIO_OPUS -> nominal == 64
                    else -> false
                }
                // Offline nominal values are reconstructed from the saved quality enum,
                // not file telemetry. Require the actual Media3 average for those files.
                else -> false
            }
            return nominal.takeIf { trusted }
        }

    val codecLabel: String?
        get() = when (sampleMimeType) {
            MimeTypes.AUDIO_AAC -> "AAC"
            MimeTypes.AUDIO_OPUS -> "Opus"
            MimeTypes.AUDIO_MPEG -> "MP3"
            else -> null
        }

    /**
     * Strict nominal codec/rate profile classification.
     * Preserved without modification to exclude unclassified bitrates when resolved tier is absent.
     */
    val nominalBitrateQuality: AudioQuality?
        get() = when (sampleMimeType) {
            MimeTypes.AUDIO_AAC -> when (bitrateKbps) {
                in 127..129, in 159..161 -> AudioQuality.HIGH
                in 319..321 -> AudioQuality.VERY_HIGH
                else -> null
            }
            MimeTypes.AUDIO_OPUS -> when (bitrateKbps) {
                in 63..65, in 159..161 -> AudioQuality.HIGH
                else -> null
            }
            MimeTypes.AUDIO_MPEG -> when (bitrateKbps) {
                in 127..129 -> AudioQuality.HIGH
                else -> null
            }
            else -> null
        }

    /**
     * Authoritative playback quality tier:
     * 1. If authoritative resolved metadata is present, the quality tier is determined
     *    by the verified resolver profile, preventing measured container frame-quantization
     *    variances (e.g. 328, 334, 346 kbps) from dropping the tier label.
     * 2. Conflicting metadata (e.g. YouTube or SoundCloud claiming VERY_HIGH) is rejected
     *    and fails safe to null (neutral technical display).
     * 3. If resolved metadata is missing, falls back strictly to [nominalBitrateQuality]
     *    without manufacturing an inferred tier.
     */
    val quality: AudioQuality?
        get() {
            if (resolvedTier != null) {
                val tier = resolvedTier.trim().uppercase()
                val prov = resolvedProvider?.trim()?.lowercase()

                return when (tier) {
                    "VERY_HIGH" -> {
                        // Conflict check: Only verified JioSaavn or verified offline delivery supports VERY_HIGH.
                        if (prov != null && prov != "jiosaavn" && prov != "offline") {
                            Log.w(TAG, "Conflicting metadata: tier=VERY_HIGH but provider=$prov for mediaId=$mediaId")
                            null
                        } else {
                            AudioQuality.VERY_HIGH
                        }
                    }
                    "HIGH" -> {
                        // Conflict check: YouTube is baseline STANDARD in Sonara
                        if (prov == "youtube") {
                            null
                        } else {
                            AudioQuality.HIGH
                        }
                    }
                    "STANDARD" -> {
                        // Standard baseline stream -> no tier prefix, honest technical display
                        null
                    }
                    else -> {
                        Log.w(TAG, "Unknown resolvedTier=$resolvedTier for mediaId=$mediaId")
                        null
                    }
                }
            }
            return nominalBitrateQuality
        }

    fun forMediaId(activeMediaId: String?): PlaybackAudioFormat? =
        takeIf { !activeMediaId.isNullOrBlank() && mediaId == activeMediaId && (bitrateKbps > 0 || codecLabel != null) }

    companion object {
        private const val TAG = "PlaybackAudioFormat"

        internal fun read(player: Player): PlaybackAudioFormat? {
            if (player.playerError != null || player.playbackState !in listOf(Player.STATE_READY, Player.STATE_BUFFERING)) return null
            val mediaItem = player.currentMediaItem ?: return null
            val mediaId = mediaItem.mediaId
            if (mediaId.isBlank()) return null

            val extras = mediaItem.mediaMetadata.extras
            val tierFromExtras = extras?.getString(MediaControllerClient.EXTRA_QUALITY_TIER)
            val providerFromExtras = extras?.getString(MediaControllerClient.EXTRA_PROVIDER)
            val nominalFromExtras = extras?.getInt(MediaControllerClient.EXTRA_NOMINAL_BITRATE, 0)?.takeIf { it > 0 }

            val uri = mediaItem.localConfiguration?.uri ?: mediaItem.requestMetadata.mediaUri
            val uriHash = uri?.toString()?.let(::playbackUriHash)
                ?: extras?.getString(MediaControllerClient.EXTRA_PLAYBACK_URI_HASH)
            val registryMeta = ResolvedStreamMetadataRegistry.forPlayback(mediaId, uriHash)
            // Read one descriptor atomically. A refresh can supersede old MediaItem extras,
            // but only for the same playback URI; a later resolution for this track cannot.
            val resolvedTier = if (registryMeta != null) registryMeta.qualityTier else tierFromExtras
            val resolvedProvider = if (registryMeta != null) registryMeta.provider else providerFromExtras
            val nominalBitrateKbps = if (registryMeta != null) registryMeta.nominalBitrateKbps else nominalFromExtras
            val selectedStream = if (registryMeta != null) registryMeta.selectedStream else
                selectedStreamFromBundle(extras?.getBundle(MediaControllerClient.EXTRA_SELECTED_STREAM))

            return fromTracks(
                mediaId = mediaId,
                tracks = player.currentTracks,
                resolvedTier = resolvedTier,
                resolvedProvider = resolvedProvider,
                nominalBitrateKbps = nominalBitrateKbps,
                selectedStream = selectedStream
            )
        }

        internal fun fromTracks(
            mediaId: String?,
            tracks: Tracks,
            resolvedTier: String? = null,
            resolvedProvider: String? = null,
            nominalBitrateKbps: Int? = null,
            selectedStream: SelectedAudioStream? = null
        ): PlaybackAudioFormat? {
            if (mediaId.isNullOrBlank()) return null
            // Playback quality indicator is strictly scoped to audio songs. If video tracks are
            // present, fail closed so video playback never exposes an audio format.
            if (tracks.containsType(C.TRACK_TYPE_VIDEO) || tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO }) return null

            val selected = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.flatMap { group ->
                (0 until group.length).filter { group.isTrackSelected(it) }.map { group.getTrackFormat(it) }
            }
            // Adaptive selections can mark several candidates as selected. Tracks does not
            // identify the currently decoded representation in that case, so fail closed.
            val format = selected.singleOrNull() ?: return null
            val mimeType = format.sampleMimeType ?: return null
            // peakBitrate / Format.bitrate may be a maximum, not the actual average.
            return PlaybackAudioFormat(
                mediaId = mediaId,
                averageBitrateBps = format.averageBitrate,
                sampleMimeType = mimeType,
                resolvedTier = resolvedTier,
                resolvedProvider = resolvedProvider,
                nominalBitrateKbps = nominalBitrateKbps,
                selectedStream = selectedStream
            ).takeIf { it.bitrateKbps > 0 }
        }
    }
}
