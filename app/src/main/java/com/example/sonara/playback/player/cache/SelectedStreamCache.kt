package com.example.sonara.playback.player.cache

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheKeyFactory
import com.example.sonara.domain.ports.StreamResolverPort
import com.example.sonara.playback.player.datasource.RefreshingDataSource
import java.net.URI

/** The signed upstream URL's digest distinguishes representations of the same song. */
internal fun selectedStreamIdentity(uri: String): String? = runCatching {
    URI(uri).rawQuery?.split('&')?.firstOrNull { it.startsWith("stream_identity=") }
        ?.substringAfter('=')?.takeIf { it.matches(Regex("[a-f0-9]{64}")) }
}.getOrNull()

internal object SelectedStreamCache {
    val keyFactory = CacheKeyFactory { spec ->
        selectedStreamIdentity(spec.uri.toString())?.let { "youtube:$it" }
            ?: CacheKeyFactory.DEFAULT.buildCacheKey(spec)
    }

    /**
     * Bound YouTube recovery must wrap the cache: a replacement URL needs a new cache key
     * before any bytes are read or written. Keep the existing chain for other providers.
     * DataSpec.key remains the track ID at the refresh boundary, including for prefetch.
     */
    fun factory(
        legacyFactory: DataSource.Factory,
        boundCacheFactory: DataSource.Factory,
        resolver: StreamResolverPort
    ) = DataSource.Factory {
        object : DataSource {
            private var delegate: DataSource? = null
            private val listeners = mutableListOf<TransferListener>()

            override fun addTransferListener(transferListener: TransferListener) {
                listeners.add(transferListener)
                delegate?.addTransferListener(transferListener)
            }

            override fun open(dataSpec: DataSpec): Long {
                val source = if (selectedStreamIdentity(dataSpec.uri.toString()) != null) {
                    RefreshingDataSource(boundCacheFactory.createDataSource(), resolver)
                } else legacyFactory.createDataSource()
                delegate = source
                listeners.forEach(source::addTransferListener)
                return source.open(dataSpec)
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int) =
                checkNotNull(delegate).read(buffer, offset, length)

            override fun getUri(): Uri? = delegate?.uri
            override fun getResponseHeaders(): Map<String, List<String>> = delegate?.responseHeaders.orEmpty()
            override fun close() {
                delegate?.close()
                delegate = null
            }
        }
    }
}
