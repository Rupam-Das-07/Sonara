package com.example.sonara.playback.service

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.session.SessionError
import com.example.sonara.core.error.SonaraException
import com.example.sonara.domain.model.AudioQuality
import com.example.sonara.domain.model.PlaybackOrigin
import com.example.sonara.domain.model.StreamInfo
import com.example.sonara.domain.model.Track
import com.example.sonara.domain.ports.StreamResolverPort
import com.example.sonara.playback.client.MediaControllerClient
import com.example.sonara.playback.controller.PlaybackQueueEngine
import com.example.sonara.playback.controller.TransitionManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class SonaraServiceQueueRecoveryTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val a = Track("youtube-a", "Track A", "Artist")
    private val b = Track("sc:7", "Rejected B", "Artist")
    private val c = Track("sc:8", "Eligible C", "Artist")
    private val y = Track("youtube-next", "YouTube next", "Artist")

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `service notification Next reports rejected B and the next explicit Next reaches C`() = scope.runTest {
        val f = fixture()
        assertTrue(f.timeline.playing)
        f.transport.seekToNext()
        advanceUntilIdle()

        assertEquals(listOf(b.id), f.requests)
        assertEquals(a.id, f.timeline.currentId)
        assertEquals(a, f.queue.currentTrack)
        assertEquals(listOf(c, y), f.queue.upcomingQueue)
        assertTrue(f.queue.sessionBackStack.isEmpty())
        assertFalse(f.timeline.playing)
        assertTrue(f.errors.single().message.contains(b.title))
        assertTrue(f.client.controllerState.value.errorMessage.orEmpty().contains("Use Next"))
        assertEquals(PlaybackOrigin.PLAYLIST, f.queue.originFor(a.id))
        assertTrue("No failed target may become a player item or playback-history event", b.id !in f.timeline.transitions)

        f.transport.seekToNextMediaItem()
        advanceUntilIdle()
        assertEquals(listOf(b.id, c.id), f.requests)
        assertEquals(c, f.queue.currentTrack)
        assertEquals(c.id, f.timeline.currentId)
        assertTrue(f.timeline.playing)
        assertEquals(listOf(a), f.queue.sessionBackStack)
        assertEquals(listOf(y), f.queue.upcomingQueue)
        assertNull(f.client.controllerState.value.errorMessage)

        f.timeline.position = 0
        f.transport.seekToPrevious()
        advanceUntilIdle()
        assertEquals(a, f.queue.currentTrack)
        assertEquals(a.id, f.timeline.currentId)
        assertEquals(listOf(c, y), f.queue.upcomingQueue)
        assertTrue(f.queue.sessionBackStack.isEmpty())
        assertEquals(PlaybackOrigin.PLAYLIST, f.queue.currentOrigin)
        f.client.disconnect()
    }

    @Test fun `service preserves a preloaded YouTube transition without resolving again`() = scope.runTest {
        val f = fixture(listOf(a, y, c))
        f.timeline.append(y)
        f.transport.seekToNext()
        runCurrent()
        assertEquals(y, f.queue.currentTrack)
        assertEquals(y.id, f.timeline.currentId)
        assertEquals(listOf(y.id), f.timeline.ids())
        assertEquals(listOf(a), f.queue.sessionBackStack)
        assertEquals(listOf(c), f.queue.upcomingQueue)
        assertTrue(f.timeline.playing)
        assertTrue(f.requests.isEmpty())
        assertTrue(f.errors.isEmpty())
        f.client.disconnect()
    }

    @Test fun `failed service Previous restores the retained item and its existing back history`() = scope.runTest {
        val f = fixture(listOf(b, c, y))
        f.queue.advance()
        f.timeline.install(c)
        f.timeline.playing = true
        f.timeline.position = 0
        f.transport.seekToPrevious()
        advanceUntilIdle()
        assertEquals(listOf(b.id), f.requests)
        assertEquals(c, f.queue.currentTrack)
        assertEquals(c.id, f.timeline.currentId)
        assertEquals(listOf(b), f.queue.sessionBackStack)
        assertEquals(listOf(y), f.queue.upcomingQueue)
        assertEquals(PlaybackOrigin.PLAYLIST, f.queue.currentOrigin)
        assertEquals(1, f.errors.size)
        f.client.disconnect()
    }

    @Test fun `failed target recovery preserves repeat shuffle and the remaining queue order`() = scope.runTest {
        val f = fixture()
        f.queue.toggleRepeatMode()
        f.queue.toggleShuffle()
        f.queue.playNext(b, PlaybackOrigin.PLAYLIST)
        val remaining = f.queue.upcomingQueue.drop(1)
        f.transport.seekToNext()
        advanceUntilIdle()
        assertEquals(a, f.queue.currentTrack)
        assertEquals(1, f.queue.repeatMode)
        assertTrue(f.queue.isShuffled)
        assertEquals(remaining, f.queue.upcomingQueue)
        assertTrue(f.queue.sessionBackStack.isEmpty())
        assertEquals(a.id, f.timeline.currentId)
        f.client.disconnect()
    }

    @Test fun `Next during a pending failed Previous restores the retained item before advancing`() = scope.runTest {
        val release = CompletableDeferred<Unit>()
        val f = fixture(listOf(b, c, y), beforeRejectedResult = {
            withContext(NonCancellable) { release.await() }
        })
        f.queue.advance()
        f.timeline.install(c)
        f.timeline.playing = true
        f.timeline.position = 0
        f.transport.seekToPrevious()
        runCurrent()
        assertEquals(b, f.queue.currentTrack)

        f.transport.seekToNext() // The stale-ID guard returns the still-pending Previous target.
        runCurrent()
        release.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(b.id, b.id), f.requests)
        assertEquals(c, f.queue.currentTrack)
        assertEquals(c.id, f.timeline.currentId)
        assertEquals(listOf(b), f.queue.sessionBackStack)
        assertEquals(listOf(y), f.queue.upcomingQueue)
        assertEquals(1, f.errors.size)
        f.transport.seekToNext()
        advanceUntilIdle()
        assertEquals(y, f.queue.currentTrack)
        assertEquals(y.id, f.timeline.currentId)
        assertEquals(listOf(b, c), f.queue.sessionBackStack)
        f.client.disconnect()
    }

    @Test fun `notification Play clears a reported failed transition when the retained item resumes`() = scope.runTest {
        val f = fixture()
        f.transport.seekToNext()
        advanceUntilIdle()
        assertTrue(f.client.controllerState.value.errorMessage.orEmpty().contains(b.title))
        f.transport.play()
        assertTrue(f.timeline.playing)
        assertEquals(a, f.queue.currentTrack)
        assertNull(f.client.controllerState.value.errorMessage)
        f.client.disconnect()
    }

    @Test fun `repeat one and Previous restart keep their existing transport behaviour`() = scope.runTest {
        val f = fixture()
        f.queue.toggleRepeatMode()
        f.queue.toggleRepeatMode()
        f.timeline.position = 12_000
        f.transport.seekToNext()
        runCurrent()
        assertEquals(a, f.queue.currentTrack)
        assertEquals(0L, f.timeline.position)
        assertTrue(f.timeline.playing)
        assertTrue(f.requests.isEmpty())
        f.timeline.position = 8_000
        f.transport.seekToPrevious()
        runCurrent()
        assertEquals(0L, f.timeline.position)
        assertEquals(listOf(b, c, y), f.queue.upcomingQueue)
        assertTrue(f.errors.isEmpty())
        f.client.disconnect()
    }

    @Test fun `a stale service rejection cannot roll back or report over a newer selection`() = scope.runTest {
        val release = CompletableDeferred<Unit>()
        val f = fixture(beforeRejectedResult = { withContext(NonCancellable) { release.await() } })
        f.transport.seekToNext()
        runCurrent()
        assertEquals(b, f.queue.currentTrack)
        f.generations.nextGeneration()
        f.queue.setContext(c, listOf(c, y))
        f.timeline.install(c)
        f.timeline.playing = true
        release.complete(Unit)
        advanceUntilIdle()
        assertEquals(c, f.queue.currentTrack)
        assertEquals(c.id, f.timeline.currentId)
        assertTrue(f.timeline.playing)
        assertTrue(f.errors.isEmpty())
        f.client.disconnect()
    }

    @Test fun `session failure remains visible until playback resumes or the item changes`() = scope.runTest {
        val f = fixture()
        f.transport.seekToNext()
        advanceUntilIdle()
        val message = f.client.controllerState.value.errorMessage
        assertTrue(message.orEmpty().contains(b.title))
        f.timeline.publishState()
        assertEquals(message, f.client.controllerState.value.errorMessage)
        f.client.play()
        assertTrue(f.timeline.playing)
        assertNull(f.client.controllerState.value.errorMessage)
        f.client.disconnect()
        f.client.handleSessionError(f.timeline.player, f.errors.single())
        assertNull("Errors from a disconnected session are ignored", f.client.controllerState.value.errorMessage)
    }

    private data class Fixture(
        val service: SonaraPlaybackService,
        val transport: SonaraForwardingPlayer,
        val timeline: Timeline,
        val queue: PlaybackQueueEngine,
        val generations: TransitionManager,
        val client: MediaControllerClient,
        val requests: MutableList<String>,
        val errors: MutableList<SessionError>
    )

    private fun TestScope.fixture(
        tracks: List<Track> = listOf(a, b, c, y),
        beforeRejectedResult: suspend () -> Unit = {}
    ): Fixture {
        val queue = PlaybackQueueEngine().apply { setContext(tracks.first(), tracks, origin = PlaybackOrigin.PLAYLIST) }
        val timeline = Timeline(tracks.first())
        val requests = mutableListOf<String>()
        val errors = mutableListOf<SessionError>()
        val generations = TransitionManager()
        val client = MediaControllerClient(scope = backgroundScope)
        assertTrue(client.handleConnectionSuccess(timeline.player))
        val resolver = object : StreamResolverPort {
            override suspend fun resolveStream(trackId: String, quality: AudioQuality): Result<StreamInfo> {
                requests.add(trackId)
                if (trackId == b.id) {
                    beforeRejectedResult()
                    return Result.failure(SonaraException.ProviderUnavailableException("SoundCloud preview-only tracks are not supported"))
                }
                return Result.success(StreamInfo(trackId, "https://stream/$trackId", expiresAt = Long.MAX_VALUE))
            }
            override fun clearCache() {}
        }
        val service = SonaraPlaybackService(SonaraPlaybackService.QueuePlaybackDependencies(
            player = timeline.player, queue = queue, resolver = resolver, scope = this,
            ioDispatcher = dispatcher, transitionManager = generations,
            publishError = { error ->
                errors.add(error)
                client.handleSessionError(timeline.player, error)
            }
        ))
        // The Android listener/Binder boundaries are controlled; transition code is the real service.
        timeline.onTransition = service::handleTrackTransition
        val transport = SonaraForwardingPlayer(
            player = timeline.player, queueEngineProvider = { queue },
            onSeekToNext = service::advanceToNext, onSeekToPrevious = service::advanceToPrevious
        )
        return Fixture(service, transport, timeline, queue, generations, client, requests, errors)
    }

    private class Timeline(initial: Track) {
        private val items = mutableListOf(item(initial))
        private val listeners = mutableListOf<Player.Listener>()
        private var index = 0
        var playing = true
        var position = 0L
        private var state = Player.STATE_READY
        val transitions = mutableListOf<String>()
        var onTransition: (String, Int) -> Unit = { _, _ -> }
        val currentId: String get() = items[index].mediaId

        fun ids() = items.map { it.mediaId }
        fun append(track: Track) { items.add(item(track)) }
        fun install(track: Track) = install(item(track))
        private fun install(mediaItem: MediaItem) {
            items.clear()
            items.add(mediaItem)
            index = 0
            position = 0L
            transition(Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED)
        }
        private fun transition(reason: Int) {
            val current = items[index]
            transitions.add(current.mediaId)
            onTransition(current.mediaId, reason)
            listeners.toList().forEach { it.onMediaItemTransition(current, reason) }
        }
        fun publishState() {
            listeners.toList().forEach { it.onPlaybackStateChanged(state) }
            listeners.toList().forEach { it.onIsPlayingChanged(playing) }
        }

        val player: Player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { proxy, method, args ->
            when (method.name) {
                "getCurrentMediaItem" -> items.getOrNull(index)
                "getCurrentMediaItemIndex" -> index
                "getMediaItemCount" -> items.size
                "getMediaItemAt" -> items[args!![0] as Int]
                "getCurrentPosition" -> position
                "getDuration" -> 180_000L
                "getPlaybackState" -> state
                "getPlayWhenReady", "isPlaying" -> playing
                "getCurrentTracks" -> Tracks.EMPTY
                "getVideoSize" -> VideoSize.UNKNOWN
                "getTrackSelectionParameters" -> TrackSelectionParameters.DEFAULT_WITHOUT_CONTEXT
                "getAvailableCommands" -> Player.Commands.EMPTY
                "isCommandAvailable" -> true
                "hasNextMediaItem" -> index + 1 < items.size
                "addListener" -> { listeners.add(args!![0] as Player.Listener); null }
                "removeListener" -> { listeners.remove(args!![0] as Player.Listener); null }
                "setMediaItem" -> { install(args!![0] as MediaItem); null }
                "prepare" -> { state = Player.STATE_READY; publishState(); null }
                "play" -> { playing = true; publishState(); null }
                "pause" -> { playing = false; publishState(); null }
                "seekTo" -> { position = args!!.last() as Long; null }
                "seekToNext", "seekToNextMediaItem" -> {
                    check(index + 1 < items.size)
                    index++
                    position = 0L
                    transition(Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
                    null
                }
                "removeMediaItem" -> {
                    val removed = args!![0] as Int
                    items.removeAt(removed)
                    if (removed < index) index--
                    null
                }
                "removeMediaItems" -> { items.subList(args!![0] as Int, args[1] as Int).clear(); null }
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.get(0)
                "toString" -> "ServiceQueueTestPlayer"
                else -> when (method.returnType) {
                    java.lang.Boolean.TYPE -> false
                    java.lang.Integer.TYPE -> 0
                    java.lang.Long.TYPE -> 0L
                    java.lang.Float.TYPE -> 1f
                    else -> null
                }
            }
        } as Player

        companion object {
            private fun item(track: Track): MediaItem = MediaItem.Builder().setMediaId(track.id).build()
        }
    }
}
