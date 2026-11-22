package com.example.sonara.playback.service

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@androidx.annotation.OptIn(UnstableApi::class)
class SoundcloudPreloadGuardTest {
    @Test
    fun soundcloudNext_removesPendingMedia_withoutRemovingCurrentTrack() {
        for (id in listOf("sc:7", "soundcloud:7", "sc:https://soundcloud.com/artist/track-7")) {
            val timeline = Timeline(listOf("current", id, "later"))

            assertTrue(SonaraPlaybackService.deferSoundcloudPreload(timeline.player, id))

            assertEquals(listOf("current"), timeline.ids())
            assertEquals(listOf(1 to 3), timeline.removals)
            assertTrue(SonaraPlaybackService.shouldAdvanceQueueOnEnded(
                isExtractedVideo = false, hasCurrentMediaItem = true,
                mediaItemCount = timeline.items.size, playWhenReady = true
            ))
        }
    }

    @Test
    fun soundcloudNext_withNoPendingMedia_stillDefersResolution() {
        val timeline = Timeline(listOf("current"))
        assertTrue(SonaraPlaybackService.deferSoundcloudPreload(timeline.player, "sc:7"))
        assertEquals(listOf("current"), timeline.ids())
        assertTrue(timeline.removals.isEmpty())
    }

    @Test
    fun youtubeNext_keepsExistingGaplessTimeline() {
        val timeline = Timeline(listOf("current", "youtube-next", "later"))
        assertFalse(SonaraPlaybackService.deferSoundcloudPreload(timeline.player, "youtube-next"))
        assertEquals(listOf("current", "youtube-next", "later"), timeline.ids())
        assertTrue(timeline.removals.isEmpty())
    }

    @Test
    fun pendingRemoval_preservesCurrentItem_whenTransitionIndexIsNotZero() {
        val timeline = Timeline(listOf("previous", "current", "sc:7"), currentIndex = 1)
        assertTrue(SonaraPlaybackService.deferSoundcloudPreload(timeline.player, "sc:7"))
        assertEquals(listOf("previous", "current"), timeline.ids())
        assertEquals(listOf(2 to 3), timeline.removals)
    }

    private class Timeline(ids: List<String>, currentIndex: Int = 0) {
        val items = ids.map { MediaItem.Builder().setMediaId(it).build() }.toMutableList()
        val removals = mutableListOf<Pair<Int, Int>>()
        fun ids() = items.map { it.mediaId }

        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "getCurrentMediaItemIndex" -> currentIndex
                "getMediaItemCount" -> items.size
                "removeMediaItems" -> {
                    val from = args[0] as Int
                    val to = args[1] as Int
                    removals.add(from to to)
                    items.subList(from, to).clear()
                    null
                }
                else -> error("Unexpected player call: " + method.name)
            }
        } as Player
    }
}
