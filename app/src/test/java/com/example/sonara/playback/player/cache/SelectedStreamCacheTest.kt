package com.example.sonara.playback.player.cache

import android.net.TestUri
import androidx.media3.datasource.DataSpec
import org.junit.Assert.*
import org.junit.Test

class SelectedStreamCacheTest {
    private fun spec(url: String, key: String = "fwWTFuxHYvo") = DataSpec.Builder()
        .setUri(object : TestUri() { override fun toString() = url }).setKey(key).build()

    @Test fun `same song and different stream identities cannot read each others cached bytes`() {
        val a = spec("https://test/play?stream_identity=${"a".repeat(64)}")
        val b = spec("https://test/play?stream_identity=${"b".repeat(64)}")
        assertNotEquals(SelectedStreamCache.keyFactory.buildCacheKey(a), SelectedStreamCache.keyFactory.buildCacheKey(b))
        assertNotEquals("fwWTFuxHYvo", SelectedStreamCache.keyFactory.buildCacheKey(a))
        assertEquals("fwWTFuxHYvo", a.key)
    }

    @Test fun `legacy and other providers retain their existing cache key`() {
        listOf("https://cf-media.sndcdn.com/audio.mp3", "https://test/play", "https://test/play?stream_identity=invalid")
            .forEach { assertEquals("track", SelectedStreamCache.keyFactory.buildCacheKey(spec(it, "track"))) }
    }
}
