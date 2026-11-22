package com.example.sonara.playback.player.datasource

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.example.sonara.domain.ports.StreamResolverPort
import com.example.sonara.playback.client.ResolvedStreamMetadataRegistry
import com.example.sonara.playback.player.cache.selectedStreamIdentity
import kotlinx.coroutines.runBlocking
import java.io.IOException

/**
 * Custom Media3 DataSource for HTTP 403 / 410 stream token refresh.
 * Preserves the exact authoritative component name "RefreshingDataSource" from Phase 4B-1.
 */
class RefreshingDataSource(
    private val upstreamDataSource: DataSource,
    private val streamResolverPort: StreamResolverPort,
    private val uriParser: (String) -> Uri = { Uri.parse(it) }
) : DataSource {

    private var currentDataSpec: DataSpec? = null
    private var refreshAttempts = 0

    companion object {
        const val MAX_REFRESH_ATTEMPTS = 1
    }

    override fun addTransferListener(transferListener: TransferListener) {
        upstreamDataSource.addTransferListener(transferListener)
    }

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        currentDataSpec = dataSpec
        return try {
            upstreamDataSource.open(dataSpec)
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if ((e.responseCode == 403 || e.responseCode == 410) && refreshAttempts < MAX_REFRESH_ATTEMPTS) {
                refreshAttempts++
                // Expired/revoked stream token. Recover by force-refreshing a FRESH URL for
                // this track (bypassing AND invalidating any stale cache entry), then retrying
                // the open on the new URL. Recovery is scoped to THIS track's DataSource
                // instance and refreshStream() only invalidates this trackId, so it can never
                // affect a different track or a newer generation.
                val trackId = resolveTrackId(dataSpec)
                if (trackId != null) {
                    val refreshed = runBlocking { streamResolverPort.refreshStream(trackId) }
                    val fresh = refreshed.getOrNull()
                    if (fresh != null && fresh.streamUrl.isNotBlank()) {
                        val originalIdentity = selectedStreamIdentity(dataSpec.uri.toString())
                        if (originalIdentity != null && (fresh.selectedStream == null ||
                                fresh.selectedStream.identity != selectedStreamIdentity(fresh.streamUrl))) {
                            // A legacy/unbound replacement could otherwise hit the old track-ID cache.
                            throw IOException("Refreshed stream has no matching URL descriptor", e)
                        }
                        if (originalIdentity != null && dataSpec.position > 0 &&
                            originalIdentity != fresh.selectedStream?.identity) {
                            // Never append a newly selected representation to cached/consumed bytes.
                            throw IOException("Selected stream changed after playback began; replay required", e)
                        }
                        // Preserve every other DataSpec field (position, length, key,
                        // customData, flags, headers); only the URI is swapped to the fresh one.
                        val refreshedDataSpec = dataSpec.buildUpon()
                            .setUri(uriParser(fresh.streamUrl))
                            .build()
                        currentDataSpec = refreshedDataSpec
                        if (originalIdentity != null) upstreamDataSource.close()
                        val length = upstreamDataSource.open(refreshedDataSpec)
                        if (fresh.provider == "youtube") {
                            // The active MediaItem still carries the original request URI.
                            // Replace its descriptor only after the refreshed URL opens.
                            ResolvedStreamMetadataRegistry.register(trackId, fresh.qualityTier, fresh.provider,
                                fresh.bitrateKbps, fresh.selectedStream, dataSpec.uri.toString())
                        }
                        return length
                    }
                }
            }
            // Unknown trackId, non-recoverable status, or refresh failed: preserve original failure.
            throw e
        }
    }

    /**
     * Resolves the authoritative trackId for 403/410 recovery, in priority order:
     *  1. [DataSpec.key] — wired from MediaItem.setCustomCacheKey(trackId). This is the
     *     authoritative, backend-URL-independent channel and works for BOTH proxy-path and
     *     direct (googlevideo) stream delivery. For bound YouTube streams this refresh layer
     *     wraps the cache, which derives a separate key from the selected URL identity.
     *  2. [DataSpec.customData] — honored if a resolver layer ever sets it.
     *  3. URI query params `video_id` / `trackId` — defensive fallback for proxy-path
     *     delivery, where the backend embeds video_id=<trackId> in the proxy URL.
     */
    private fun resolveTrackId(dataSpec: DataSpec): String? {
        dataSpec.key?.takeIf { it.isNotBlank() }?.let { return it }
        (dataSpec.customData as? String)?.takeIf { it.isNotBlank() }?.let { return it }
        val uri = dataSpec.uri
        uri?.getQueryParameter("video_id")?.takeIf { it.isNotBlank() }?.let { return it }
        uri?.getQueryParameter("trackId")?.takeIf { it.isNotBlank() }?.let { return it }
        return null
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return upstreamDataSource.read(buffer, offset, length)
    }

    override fun getUri(): Uri? {
        return upstreamDataSource.uri
    }

    override fun getResponseHeaders(): Map<String, List<String>> = upstreamDataSource.responseHeaders

    @Throws(IOException::class)
    override fun close() {
        upstreamDataSource.close()
    }

    class Factory(
        private val context: Context,
        private val streamResolverPort: StreamResolverPort,
    private val uriParser: (String) -> Uri = { Uri.parse(it) },
        private val baseHttpDataSourceFactory: DataSource.Factory = DefaultHttpDataSource.Factory()
            .setUserAgent(com.example.sonara.data.remote.extractor.NewPipeDownloader.DEFAULT_BROWSER_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            return RefreshingDataSource(
                upstreamDataSource = baseHttpDataSourceFactory.createDataSource(),
                streamResolverPort = streamResolverPort,
                uriParser = uriParser
            )
        }
    }
}
