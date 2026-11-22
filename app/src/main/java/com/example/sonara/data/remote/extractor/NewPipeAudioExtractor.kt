package com.example.sonara.data.remote.extractor

import com.example.sonara.core.error.SonaraException
import com.example.sonara.domain.model.AudioQuality
import com.example.sonara.domain.model.SelectedAudioStream
import com.example.sonara.domain.model.StreamInfo
import com.example.sonara.domain.ports.YoutubeAudioExtractionPort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo as NewPipeStreamInfo
import java.io.IOException
import java.net.URI
import java.security.MessageDigest

/**
 * Dedicated on-device YouTube audio stream extractor backed by NewPipe Extractor.
 *
 * Resolves direct audio streams on-device to circumvent backend datacenter IP bot challenges,
 * ensuring fast, genuine audio extraction for playback and downloads.
 */
class NewPipeAudioExtractor(
    private val downloader: Downloader = NewPipeDownloader(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val initialize: (Downloader) -> Result<Unit> = {
        NewPipeExtractorInitializer.initialize(it)
    },
    private val loadInfo: (String) -> NewPipeStreamInfo = NewPipeStreamInfo::getInfo
) : YoutubeAudioExtractionPort {

    override suspend fun extractAudioStream(
        videoId: String,
        quality: AudioQuality
    ): Result<StreamInfo> = withContext(ioDispatcher) {
        try {
            ensureActive()
            if (videoId.isBlank()) {
                return@withContext Result.failure(
                    SonaraException.NotFoundException("Cannot resolve stream for blank videoId")
                )
            }

            val cleanId = canonicalVideoId(videoId)
                ?: return@withContext Result.failure(
                    SonaraException.ParsingException("Invalid video identifier: $videoId")
                )

            initialize(downloader).getOrElse { error ->
                return@withContext Result.failure(
                    SonaraException.ProviderUnavailableException(
                        "NewPipe extractor initialization failed",
                        error
                    )
                )
            }

            ensureActive()
            val info = try {
                loadInfo(canonicalWatchUrl(cleanId))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (io: IOException) {
                return@withContext Result.failure(
                    SonaraException.NetworkException("Extractor network request failed for $cleanId", io)
                )
            } catch (error: Exception) {
                return@withContext Result.failure(
                    SonaraException.ProviderUnavailableException("Extractor rejected content for $cleanId", error)
                )
            }

            ensureActive()
            if (!NewPipeExtractionMapper.isPubliclyAvailable(info)) {
                return@withContext Result.failure(
                    SonaraException.ProviderUnavailableException("Content is not publicly available or is restricted: $cleanId")
                )
            }

            val audioStreams = info.audioStreams.orEmpty()
            val validStreams = audioStreams.filter { stream ->
                val content = stream.content?.trim()
                !content.isNullOrBlank() &&
                    (content.startsWith("http://", ignoreCase = true) || content.startsWith("https://", ignoreCase = true))
            }

            if (validStreams.isEmpty()) {
                return@withContext Result.failure(
                    SonaraException.ProviderUnavailableException("No usable audio streams available for $cleanId")
                )
            }

            // Best stream selection:
            // 1. Sort descending by bitrate
            // 2. Tie-break Opus (MediaFormat.WEBMA) for superior quality on mobile
            val bestStream = validStreams.maxWithOrNull(
                compareBy<AudioStream> { stream ->
                    stream.averageBitrate.takeIf { it > 0 } ?: stream.bitrate
                }.thenBy { stream ->
                    if (isOpusStream(stream)) 1 else 0
                }
            ) ?: return@withContext Result.failure(
                SonaraException.ProviderUnavailableException("Failed to select audio stream for $cleanId")
            )

            val rawUrl = bestStream.content!!.trim()
            val identity = sha256Hex(rawUrl)
            val streamUrl = if (rawUrl.contains("?")) {
                "$rawUrl&stream_identity=$identity"
            } else {
                "$rawUrl?stream_identity=$identity"
            }

            val isOpus = isOpusStream(bestStream)
            val isAac = isAacStream(bestStream)
            val isMp3 = isMp3Stream(bestStream)

            val rawBitrate = bestStream.averageBitrate.takeIf { it > 0 } ?: bestStream.bitrate
            val bitrateKbps = when {
                rawBitrate > 1000 -> (rawBitrate / 1000).coerceAtLeast(1)
                rawBitrate > 0 -> rawBitrate
                isOpus -> 160
                else -> 128
            }

            val formatId = bestStream.itag.takeIf { it > 0 }?.toString()
                ?: bestStream.id?.takeIf { it.isNotBlank() }
                ?: (if (isOpus) "251" else "140")

            val codec = when {
                isOpus -> "opus"
                isAac -> "aac"
                isMp3 -> "mp3"
                else -> "opus"
            }

            val mimeType = when {
                isOpus -> "audio/webm"
                isAac -> "audio/mp4"
                isMp3 -> "audio/mpeg"
                else -> "audio/webm"
            }

            val selectedAudioStream = SelectedAudioStream(
                identity = identity,
                formatId = formatId,
                codec = codec,
                mimeType = mimeType,
                isAudioOnly = true,
                bitrateKbps = bitrateKbps
            )

            val expiresAtMs = extractExpiryTimestampMs(rawUrl)

            Result.success(
                StreamInfo(
                    trackId = cleanId,
                    streamUrl = streamUrl,
                    expiresAt = expiresAtMs,
                    format = mimeType,
                    codec = codec,
                    bitrateKbps = bitrateKbps,
                    qualityTier = "STANDARD",
                    provider = "youtube",
                    selectedStream = selectedAudioStream
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: SonaraException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(
                SonaraException.ProviderUnavailableException("Unexpected error during YouTube audio extraction", e)
            )
        }
    }

    private fun isOpusStream(stream: AudioStream): Boolean {
        val format = stream.format
        val codec = stream.codec?.lowercase()
        return format == MediaFormat.WEBMA ||
            format == MediaFormat.OPUS ||
            format?.mimeType == "audio/webm" ||
            codec?.contains("opus") == true
    }

    private fun isAacStream(stream: AudioStream): Boolean {
        val format = stream.format
        val codec = stream.codec?.lowercase()
        return format == MediaFormat.M4A ||
            format?.mimeType == "audio/mp4" ||
            codec?.contains("mp4a") == true ||
            codec?.contains("aac") == true
    }

    private fun isMp3Stream(stream: AudioStream): Boolean {
        val format = stream.format
        val codec = stream.codec?.lowercase()
        return format == MediaFormat.MP3 ||
            format?.mimeType == "audio/mpeg" ||
            codec?.contains("mp3") == true
    }

    private fun canonicalVideoId(input: String): String? {
        val trimmed = input.trim()
        val stripped = if (trimmed.startsWith("yt-", ignoreCase = true)) {
            trimmed.substring(3).trim()
        } else {
            trimmed
        }

        if (stripped.length == YOUTUBE_ID_LENGTH && stripped.all { it.isLetterOrDigit() || it == '-' || it == '_' }) {
            return stripped
        }

        val uri = runCatching { URI(stripped) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (host != "youtube.com" && host != "www.youtube.com" &&
            host != "m.youtube.com" && host != "youtu.be"
        ) return null

        val candidate = when {
            host == "youtu.be" -> uri.path.orEmpty().trim('/').substringBefore('/')
            uri.path == "/watch" -> uri.query.orEmpty().split('&')
                .firstOrNull { it.startsWith("v=") }
                ?.substringAfter('=')
            uri.path.orEmpty().startsWith("/shorts/") -> uri.path.substringAfter("/shorts/").substringBefore('/')
            uri.path.orEmpty().startsWith("/embed/") -> uri.path.substringAfter("/embed/").substringBefore('/')
            else -> null
        }
        return candidate?.takeIf {
            it.length == YOUTUBE_ID_LENGTH && it.all { char -> char.isLetterOrDigit() || char == '-' || char == '_' }
        }
    }

    private fun canonicalWatchUrl(videoId: String): String =
        "https://www.youtube.com/watch?v=$videoId"

    private fun extractExpiryTimestampMs(url: String): Long = runCatching {
        val query = url.substringAfter('?', "")
        for (part in query.split('&')) {
            if (part.startsWith("expire=")) {
                val sec = part.substringAfter("expire=").toLongOrNull()
                if (sec != null && sec > 0L) {
                    return sec * 1000L
                }
            }
        }
        0L
    }.getOrDefault(0L)

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val YOUTUBE_ID_LENGTH = 11
    }
}
