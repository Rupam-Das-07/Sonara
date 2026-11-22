package com.example.sonara.playback.client

import androidx.media3.common.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.Before
import org.junit.After
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class MediaControllerAudioFormatTest {
    private class TestStreamUri(private val value: String) : android.net.TestUri() {
        override fun toString() = value
    }
    @Before fun clearRegistryBeforeTest() = ResolvedStreamMetadataRegistry.clear()
    @After fun clearRegistryAfterTest() = ResolvedStreamMetadataRegistry.clear()

    @Test fun `AUTO registry bitrate survives missing Opus average and clears on track transition`() = runTest {
        ResolvedStreamMetadataRegistry.register("a", "STANDARD", "youtube", 137, youtubeSelectedStream(), "https://test/audio")
        val state = FakePlayer().apply {
            item = MediaItem.Builder().setMediaId("a").setUri(TestStreamUri("https://test/audio")).build()
            tracks = FakePlayer.audioTracks(Format.NO_VALUE, MimeTypes.AUDIO_OPUS)
        }
        val client = MediaControllerClient(scope = backgroundScope)
        try {
            client.handleConnectionSuccess(state.player)
            assertEquals(137, client.controllerState.value.audioFormat?.bitrateKbps)
            assertNull(client.controllerState.value.audioFormat?.quality)
            state.item = MediaItem.Builder().setMediaId("b").build()
            state.listeners.forEach { it.onMediaItemTransition(state.item, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) }
            assertNull(client.controllerState.value.audioFormat)
            state.events()
            assertNull(client.controllerState.value.audioFormat)
        } finally {
            client.disconnect()
            ResolvedStreamMetadataRegistry.clear()
        }
    }
    @Test fun `connection reads current format and queue transition clears before publishing new format`() = runTest {
        val state = FakePlayer()
        val client = MediaControllerClient(scope = backgroundScope)
        client.handleConnectionSuccess(state.player)
        assertEquals(320, client.controllerState.value.audioFormat?.bitrateKbps)

        state.item = MediaItem.Builder().setMediaId("b").build()
        state.listeners.forEach { it.onMediaItemTransition(state.item, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) }
        assertNull(client.controllerState.value.audioFormat) // Tracks may still refer to A inside this callback.
        state.changeFormat(128_000)
        assertEquals("b", client.controllerState.value.audioFormat?.mediaId)
        assertEquals(128, client.controllerState.value.audioFormat?.bitrateKbps)
        client.disconnect()
    }

    @Test fun `new URI for the same track cannot reuse the old stream descriptor`() = runTest {
        ResolvedStreamMetadataRegistry.register("a", "STANDARD", "youtube", 137, youtubeSelectedStream(), "https://test/old")
        val state = FakePlayer().apply {
            item = MediaItem.Builder().setMediaId("a").setUri(TestStreamUri("https://test/new")).build()
            tracks = FakePlayer.audioTracks(Format.NO_VALUE, MimeTypes.AUDIO_OPUS)
        }
        val client = MediaControllerClient(scope = backgroundScope)
        client.handleConnectionSuccess(state.player)
        assertNull(client.controllerState.value.audioFormat)
        client.disconnect()
    }

    @Test fun `replacement of same item and subsequent missing bitrate clear metadata`() = runTest {
        val state = FakePlayer()
        val client = MediaControllerClient(scope = backgroundScope)
        client.handleConnectionSuccess(state.player)
        state.listeners.forEach { it.onMediaItemTransition(state.item, Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) }
        assertNull(client.controllerState.value.audioFormat)
        state.changeFormat(160_000)
        assertEquals(160, client.controllerState.value.audioFormat?.bitrateKbps)
        state.changeFormat(Format.NO_VALUE)
        assertNull(client.controllerState.value.audioFormat)
        client.disconnect()
    }

    @Test fun `playback error stays cleared until recovered format is reported`() = runTest {
        val state = FakePlayer()
        val client = MediaControllerClient(scope = backgroundScope)
        client.handleConnectionSuccess(state.player)
        state.error = PlaybackException("failed", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        state.listeners.forEach { it.onPlayerError(state.error!!) }
        assertNull(client.controllerState.value.audioFormat)
        state.events()
        assertNull(client.controllerState.value.audioFormat)
        assertEquals("failed", client.controllerState.value.errorMessage)
        state.error = null
        state.changeFormat(128_000)
        assertEquals(128, client.controllerState.value.audioFormat?.bitrateKbps)
        client.disconnect()
    }

    @Test fun `pause resume seeking and buffering preserve valid same stream metadata`() = runTest {
        val state = FakePlayer()
        val client = MediaControllerClient(scope = backgroundScope)
        client.handleConnectionSuccess(state.player)
        val original = client.controllerState.value.audioFormat
        state.listeners.forEach { it.onIsPlayingChanged(false) }
        state.events()
        assertEquals(original, client.controllerState.value.audioFormat)
        client.seekTo(20_000)
        state.playbackState = Player.STATE_BUFFERING
        state.listeners.forEach { it.onPlaybackStateChanged(Player.STATE_BUFFERING) }
        state.events()
        assertEquals(original, client.controllerState.value.audioFormat)
        state.playbackState = Player.STATE_READY
        state.listeners.forEach { it.onPlaybackStateChanged(Player.STATE_READY); it.onIsPlayingChanged(true) }
        state.events()
        assertEquals(original, client.controllerState.value.audioFormat)
        client.disconnect()
    }

    @Test fun `idle and disconnect clear metadata and obsolete connection events are ignored`() = runTest {
        val old = FakePlayer()
        val client = MediaControllerClient(scope = backgroundScope)
        client.handleConnectionSuccess(old.player)
        old.playbackState = Player.STATE_IDLE
        old.listeners.forEach { it.onPlaybackStateChanged(Player.STATE_IDLE) }
        old.events()
        assertNull(client.controllerState.value.audioFormat)
        client.disconnect()
        val fresh = FakePlayer().apply { item = MediaItem.Builder().setMediaId("fresh").build() }
        client.handleConnectionSuccess(fresh.player)
        old.playbackState = Player.STATE_READY
        old.events()
        assertEquals("fresh", client.controllerState.value.audioFormat?.mediaId)
        client.disconnect()
        fresh.events()
        assertNull(client.controllerState.value.audioFormat)
    }

    private class FakePlayer {
        var item: MediaItem? = MediaItem.Builder().setMediaId("a").build()
        var tracks = audioTracks(320_000)
        var params = TrackSelectionParameters.DEFAULT_WITHOUT_CONTEXT
        var playbackState = Player.STATE_READY
        var error: PlaybackException? = null
        val listeners = mutableListOf<Player.Listener>()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { proxy, method, args ->
            when (method.name) {
                "addListener" -> { listeners.add(args!![0] as Player.Listener); null }
                "getCurrentMediaItem" -> item
                "getCurrentTracks" -> tracks
                "getTrackSelectionParameters" -> params
                "setTrackSelectionParameters" -> { params = args!![0] as TrackSelectionParameters; null }
                "getPlaybackState" -> playbackState
                "getPlayerError" -> error
                "getVideoSize" -> VideoSize.UNKNOWN
                "getDuration" -> 100_000L
                "equals" -> proxy === args?.getOrNull(0)
                "hashCode" -> System.identityHashCode(proxy)
                else -> when (method.returnType) {
                    Boolean::class.javaPrimitiveType -> false
                    Int::class.javaPrimitiveType -> 0
                    Long::class.javaPrimitiveType -> 0L
                    Float::class.javaPrimitiveType -> 0f
                    else -> null
                }
            }
        } as Player

        fun changeFormat(bitrate: Int) {
            tracks = audioTracks(bitrate)
            listeners.forEach { it.onTracksChanged(tracks) }
            events()
        }

        fun events() = listeners.forEach {
            it.onEvents(player, Player.Events(FlagSet.Builder().add(Player.EVENT_TRACKS_CHANGED).build()))
        }

        companion object {
            fun audioTracks(bitrate: Int, mime: String = MimeTypes.AUDIO_AAC) = Tracks(listOf(Tracks.Group(
                TrackGroup(Format.Builder().setSampleMimeType(mime).setAverageBitrate(bitrate).build()),
                false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true)
            )))
        }
    }
}
