package com.example.sonara.playback.service

import androidx.media3.common.MediaItem
import com.example.sonara.domain.model.AudioQuality
import com.example.sonara.playback.client.ResolvedStreamMetadata

/**
 * Encapsulates in-flight state and rollback tokens for a live streaming quality switch.
 */
internal data class PendingQualitySwitch(
    val generation: Long,
    val capturedTrackGen: Long,
    val targetTrackId: String,
    val targetQuality: AudioQuality,
    val targetUriHash: String,
    val targetStreamIdentity: String?,
    val rollbackMediaItem: MediaItem,
    val rollbackStreamUrl: String,
    val rollbackPositionMs: Long,
    val rollbackPlayWhenReady: Boolean,
    val rollbackMetadata: ResolvedStreamMetadata?,
    var hasEnteredBuffering: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Historical record of a quality switch operation whose track was superseded by a track transition.
 * Retained in a bounded ledger to identify and discard delayed asynchronous failures from obsolete operations.
 */
internal data class RetiredQualitySwitch(
    val trackId: String,
    val capturedTrackGen: Long,
    val qualityGen: Long,
    val targetUriHash: String,
    val retiredAtMs: Long = System.currentTimeMillis()
)
