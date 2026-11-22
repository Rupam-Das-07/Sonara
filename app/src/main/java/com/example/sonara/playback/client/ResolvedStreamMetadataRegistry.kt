package com.example.sonara.playback.client

import android.os.Bundle
import com.example.sonara.domain.model.SelectedAudioStream
import java.security.MessageDigest

internal fun playbackUriHash(uri: String): String =
    MessageDigest.getInstance("SHA-256").digest(uri.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

internal fun SelectedAudioStream.toBundle() = Bundle().apply {
    putString("identity", identity)
    putString("formatId", formatId)
    putString("codec", codec)
    putString("mimeType", mimeType)
    putBoolean("isAudioOnly", isAudioOnly)
    bitrateKbps?.let { putInt("bitrateKbps", it) }
}

internal fun selectedStreamFromBundle(bundle: Bundle?): SelectedAudioStream? {
    val identity = bundle?.getString("identity") ?: return null
    if (!identity.matches(Regex("[a-f0-9]{64}")) || !bundle.containsKey("isAudioOnly")) return null
    return SelectedAudioStream(identity, bundle.getString("formatId").orEmpty(),
        bundle.getString("codec").orEmpty(), bundle.getString("mimeType").orEmpty(),
        bundle.getBoolean("isAudioOnly"), bundle.getInt("bitrateKbps", 0).takeIf { it > 0 })
}

/**
 * Authoritative metadata resolved for an exact media stream.
 *
 * @property mediaId Unique track identifier.
 * @property qualityTier Resolved quality tier (e.g. "VERY_HIGH", "HIGH", "STANDARD").
 * @property provider Audio provider that actually fulfilled the stream (e.g. "jiosaavn", "youtube", "soundcloud", "offline").
 * @property nominalBitrateKbps Provider-declared profile bitrate (e.g. 320, 160).
 */
data class ResolvedStreamMetadata(
    val mediaId: String,
    val qualityTier: String? = null,
    val provider: String? = null,
    val nominalBitrateKbps: Int? = null,
    val selectedStream: SelectedAudioStream? = null,
    val playbackUriHash: String? = null,
    val streamUrl: String? = null
)

/**
 * Thread-safe, bounded in-memory registry of authoritative stream resolution metadata.
 *
 * Keeps resolved quality metadata ([qualityTier], [provider], [nominalBitrateKbps])
 * attached strictly to the exact resolved media item ([mediaId]), preventing loss
 * across Media3 lifecycle boundaries and ensuring safe access even in plain JVM unit tests
 * where [android.os.Bundle] accessors return defaults.
 */
object ResolvedStreamMetadataRegistry {
    private val lock = Any()
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(mediaId: String) -> Unit>()
    private val registry = object : LinkedHashMap<String, ResolvedStreamMetadata>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolvedStreamMetadata>?): Boolean {
            return size > 64
        }
    }

    fun addListener(listener: (mediaId: String) -> Unit) {
        if (!listeners.contains(listener)) {
            listeners.add(listener)
        }
    }

    fun removeListener(listener: (mediaId: String) -> Unit) {
        listeners.remove(listener)
    }

    fun clearListeners() {
        listeners.clear()
    }

    fun register(
        mediaId: String,
        qualityTier: String?,
        provider: String?,
        nominalBitrateKbps: Int? = null,
        selectedStream: SelectedAudioStream? = null,
        streamUrl: String? = null
    ) {
        if (mediaId.isBlank()) return
        synchronized(lock) {
            registry[mediaId] = ResolvedStreamMetadata(
                mediaId = mediaId,
                qualityTier = qualityTier?.trim()?.uppercase(),
                provider = provider?.trim()?.lowercase(),
                nominalBitrateKbps = nominalBitrateKbps?.takeIf { it > 0 },
                selectedStream = selectedStream,
                playbackUriHash = streamUrl?.let(::playbackUriHash),
                streamUrl = streamUrl
            )
        }
        listeners.forEach { listener ->
            try {
                listener(mediaId)
            } catch (_: Exception) {}
        }
    }

    fun get(mediaId: String?, streamUrl: String? = null): ResolvedStreamMetadata? {
        if (mediaId.isNullOrBlank()) return null
        synchronized(lock) {
            val metadata = registry[mediaId] ?: return null
            return metadata.takeIf { streamUrl == null || it.playbackUriHash == null || it.playbackUriHash == playbackUriHash(streamUrl) }
        }
    }

    internal fun forPlayback(mediaId: String, uriHash: String?): ResolvedStreamMetadata? = synchronized(lock) {
        registry[mediaId]?.takeIf {
            (uriHash != null && it.playbackUriHash == uriHash) ||
                (it.playbackUriHash == null && it.selectedStream == null)
        }
    }

    fun remove(mediaId: String?) {
        if (mediaId.isNullOrBlank()) return
        synchronized(lock) {
            registry.remove(mediaId)
        }
    }

    fun clear() {
        synchronized(lock) {
            registry.clear()
        }
    }
}
