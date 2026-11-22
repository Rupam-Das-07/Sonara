package com.example.sonara.data.remote.extractor

import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import java.io.Closeable
import java.net.URI
import java.util.Locale

/**
 * Bounded metadata side channel for the existing synchronous NewPipe downloader. Entries belong to
 * one request revision and numeric track ID, never to whichever request last mentioned that track.
 * Only availability facts and a query-free permalink are retained, never requests or stream URLs.
 *
 * An operation captures exactly one metadata request during fetchPage(). Its response alone may
 * authorize playback. Newer negative observations can revoke that permission, but cannot replace its
 * evidence. Their revision markers survive ordinary entry eviction/expiry until the operation closes.
 */
class SoundcloudMetadataCache(
    private val maxEntries: Int = 512,
    private val ttlMs: Long = 60_000L,
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val maxActiveOperations: Int = 32
) {
    init {
        require(maxEntries > 0)
        require(ttlMs > 0)
        require(maxActiveOperations > 0)
    }

    private data class ObservationId(val requestRevision: Long, val trackId: String)

    private data class Entry(
        val identity: ObservationId,
        val permalink: String?,
        val metadata: SoundcloudTrackMetadata,
        val capturedAtMs: Long
    )

    private val entries = LinkedHashMap<ObservationId, Entry>()
    private val activeOperations = mutableSetOf<Operation>()
    private val capturingOperation = ThreadLocal<Operation?>()
    private var revision = 0L

    internal inner class Operation internal constructor(private val startedAtRevision: Long) : Closeable {
        private var responseRevision: Long? = null
        private var captureStarted = false
        private var invalid = false
        private val newerRejections = mutableMapOf<String, Long>()

        /** NewPipe fetches synchronously. Never suspend or transfer this block to another thread. */
        fun <T> captureResponse(fetch: () -> T): T {
            synchronized(this@SoundcloudMetadataCache) {
                if (captureStarted) invalid = true
                captureStarted = true
            }
            val previous = capturingOperation.get()
            capturingOperation.set(this)
            return try {
                fetch()
            } finally {
                if (previous == null) capturingOperation.remove() else capturingOperation.set(previous)
            }
        }

        fun availabilityForId(id: String): SoundcloudAvailability = synchronized(this@SoundcloudMetadataCache) {
            pruneExpired()
            val key = trackId(id) ?: return@synchronized SoundcloudAvailability.UNKNOWN
            classify(entries[ObservationId(responseRevision ?: return@synchronized SoundcloudAvailability.UNKNOWN, key)])
        }

        fun availabilityForUrl(url: String): SoundcloudAvailability = synchronized(this@SoundcloudMetadataCache) {
            pruneExpired()
            val normalized = permalink(url) ?: return@synchronized SoundcloudAvailability.UNKNOWN
            val matches = entries.values.filter {
                it.identity.requestRevision == responseRevision && it.permalink == normalized
            }
            if (matches.size == 1) classify(matches.single()) else SoundcloudAvailability.UNKNOWN
        }

        private fun classify(entry: Entry?): SoundcloudAvailability {
            if (invalid || this !in activeOperations || entry == null) return SoundcloudAvailability.UNKNOWN
            val ownAvailability = entry.metadata.availability()
            return if (ownAvailability == SoundcloudAvailability.FULL_LENGTH &&
                (newerRejections[entry.identity.trackId] ?: 0L) > entry.identity.requestRevision
            ) SoundcloudAvailability.UNKNOWN else ownAvailability
        }

        internal fun requestStarted(requestRevision: Long) {
            // Multiple metadata responses in one fetch are ambiguous; never guess which was used.
            if (responseRevision != null) invalid = true
            else responseRevision = requestRevision
        }

        internal fun rejectOlderResponse(id: String, requestRevision: Long) {
            if (invalid || requestRevision <= startedAtRevision) return
            if (id !in newerRejections && newerRejections.size >= maxEntries) {
                // Bounded ordering storage must fail closed instead of forgetting a restriction.
                invalid = true
                newerRejections.clear()
                return
            }
            newerRejections[id] = maxOf(newerRejections[id] ?: 0L, requestRevision)
        }

        override fun close() = synchronized(this@SoundcloudMetadataCache) {
            activeOperations.remove(this)
            newerRejections.clear()
            invalid = true
        }
    }

    @Synchronized
    internal fun openOperation(): Operation = Operation(revision).also {
        // An unregistered operation cannot authorize a response, even if all facts look eligible.
        if (activeOperations.size < maxActiveOperations) activeOperations.add(it)
    }

    @Synchronized
    internal fun beginRequest(): Long {
        val requestRevision = ++revision
        capturingOperation.get()?.requestStarted(requestRevision)
        return requestRevision
    }

    /**
     * Inspect a copy of the response text. The caller returns the original NewPipe response unchanged.
     * Only successful, HTTPS SoundCloud API track/search/resolve responses are authoritative here.
     */
    internal fun capture(
        requestRevision: Long,
        requestUrl: String,
        responseUrl: String,
        responseCode: Int,
        body: String
    ) {
        if (responseCode !in 200..299 || !isMetadataUrl(requestUrl) || !isMetadataUrl(responseUrl) ||
            body.length > MAX_RESPONSE_CHARS
        ) return
        val objects = try {
            when (body.trimStart().firstOrNull()) {
                '{' -> {
                    val root = JsonParser.`object`().from(body)
                    if (root["kind"] == "track") listOf(root)
                    else (root["collection"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
                }
                '[' -> JsonParser.array().from(body).filterIsInstance<JsonObject>()
                else -> emptyList()
            }
        } catch (_: Exception) {
            // A malformed side-channel payload must not change NewPipe's parsing/error behavior.
            return
        }
        val captured = LinkedHashMap<String, Pair<String?, SoundcloudTrackMetadata>>()
        for (track in objects.take(MAX_TRACKS_PER_RESPONSE)) {
            if (track["kind"] != "track") continue
            val id = trackId(track["id"]?.toString()) ?: continue
            val value = permalink(track["permalink_url"] as? String) to parseMetadata(track)
            val previous = captured[id]
            captured[id] = if (previous != null && previous != value) {
                null to SoundcloudTrackMetadata(malformed = true)
            } else value
        }
        synchronized(this) {
            pruneExpired()
            val now = nowMs()
            for ((id, value) in captured) {
                if (value.second.availability() != SoundcloudAvailability.FULL_LENGTH) {
                    activeOperations.forEach { it.rejectOlderResponse(id, requestRevision) }
                }
                val identity = ObservationId(requestRevision, id)
                entries[identity] = Entry(identity, value.first, value.second, now)
                while (entries.size > maxEntries) entries.remove(entries.keys.first())
            }
        }
    }

    private fun parseMetadata(track: JsonObject): SoundcloudTrackMetadata {
        var malformed = false
        fun string(name: String): String? {
            val value = track[name] ?: return null
            return (value as? String)?.trim()?.takeIf { it.isNotEmpty() && it.length <= 64 }
                .also { if (it == null) malformed = true }
        }
        fun number(value: Any?): Long? {
            if (value == null) return null
            return (value as? Number)?.toString()?.toLongOrNull()
                .also { if (it == null) malformed = true }
        }
        fun boolean(value: Any?): Boolean? {
            if (value == null) return null
            return (value as? Boolean).also { if (it == null) malformed = true }
        }
        val policy = string("policy")
        val access = string("access")
        val monetization = string("monetization_model")
        val duration = number(track["duration"])
        val fullDuration = number(track["full_duration"])
        val topSnipped = boolean(track["snipped"])
        val streamable = boolean(track["streamable"])
        val media = track["media"]
        if (media != null && media !is JsonObject) malformed = true
        val transcodings = (media as? JsonObject)?.get("transcodings")
        if (transcodings != null && transcodings !is JsonArray) malformed = true
        val snippets = mutableListOf<Boolean?>()
        var shortTranscoding = false
        for (raw in (transcodings as? JsonArray).orEmpty()) {
            val transcoding = raw as? JsonObject
            if (transcoding == null) {
                malformed = true
                continue
            }
            snippets.add(boolean(transcoding["snipped"]))
            val length = number(transcoding["duration"])
            if (length != null && length <= 0) malformed = true
            val completeLength = fullDuration ?: duration
            if (length != null && completeLength != null && length > 0 && length < completeLength) {
                shortTranscoding = true
            }
        }
        val snipped = when {
            topSnipped == true || snippets.any { it == true } -> true
            topSnipped == false || (snippets.isNotEmpty() && snippets.all { it == false }) -> false
            else -> null
        }
        return SoundcloudTrackMetadata(
            policy, access, snipped, duration, fullDuration, monetization, streamable,
            shortTranscoding, malformed
        )
    }

    private fun pruneExpired() {
        val now = nowMs()
        entries.entries.removeAll { (_, entry) ->
            now < entry.capturedAtMs || now - entry.capturedAtMs >= ttlMs
        }
    }

    companion object {
        private const val MAX_RESPONSE_CHARS = 2_000_000
        private const val MAX_TRACKS_PER_RESPONSE = 512

        private fun trackId(value: String?): String? =
            value?.takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' } }
                ?.toLongOrNull()?.takeIf { it > 0 }?.toString()

        internal fun isMetadataUrl(value: String): Boolean = runCatching {
            val uri = URI(value)
            uri.scheme.equals("https", ignoreCase = true) && uri.rawUserInfo == null &&
                uri.port in setOf(-1, 443) &&
                uri.host?.lowercase(Locale.ROOT) in setOf("api.soundcloud.com", "api-v2.soundcloud.com") &&
                (uri.path == "/resolve" || uri.path == "/search/tracks" || uri.path == "/tracks" ||
                    uri.path.matches(Regex("/tracks/[0-9]+")))
        }.getOrDefault(false)

        private fun permalink(value: String?): String? = runCatching {
            if (value == null || value.length > 2048) return@runCatching null
            val uri = URI(value)
            if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https") ||
                uri.rawUserInfo != null || uri.port !in setOf(-1, 80, 443) ||
                uri.host?.lowercase(Locale.ROOT) !in setOf("soundcloud.com", "www.soundcloud.com", "m.soundcloud.com")
            ) return@runCatching null
            val path = uri.rawPath.trimEnd('/')
            if (path.split('/').size != 3 || path.substringAfterLast('/').isBlank()) null
            else "https://soundcloud.com$path"
        }.getOrNull()
    }
}
