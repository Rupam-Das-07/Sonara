package com.example.sonara.domain.ports

import com.example.sonara.domain.model.AudioQuality
import com.example.sonara.domain.model.StreamInfo

/**
 * Port for extracting genuine audio-only YouTube streams on-device.
 *
 * Implementations resolve direct audio streams from YouTube without
 * depending on backend datacenter proxies.
 */
interface YoutubeAudioExtractionPort {

    /**
     * Extracts an audio stream for [videoId] matching or closest to [quality].
     *
     * @param videoId Canonical 11-char YouTube video ID or yt-prefixed ID.
     * @param quality Preferred audio quality tier.
     * @return [Result] containing resolved [StreamInfo] with audio-only stream metadata,
     *         or a failure if extraction fails or content is inaccessible.
     */
    suspend fun extractAudioStream(
        videoId: String,
        quality: AudioQuality = AudioQuality.AUTO
    ): Result<StreamInfo>
}
