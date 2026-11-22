package com.example.sonara.playback

import com.example.sonara.domain.model.PlaybackOrigin
import com.example.sonara.domain.model.Track
import com.example.sonara.playback.controller.PlaybackQueueEngine
import org.junit.Assert.*
import org.junit.Test

class PlaybackQueueShuffleTest {
    private val tracks = (0..12).map { Track("track-$it", "Song $it", "Artist") }
    private val manual = Track("manual", "Manual", "Other")
    private fun queue() = PlaybackQueueEngine().apply {
        setContext(tracks.first(), tracks, origin = PlaybackOrigin.PLAYLIST)
    }

    @Test fun `shuffle changes order and repeated off restores canonical remaining entries`() {
        val queue = queue()
        var changed = false
        repeat(8) {
            assertTrue(queue.toggleShuffle())
            changed = changed || queue.upcomingQueue != tracks.drop(1)
            assertEquals(tracks.drop(1).toSet(), queue.upcomingQueue.toSet())
            assertFalse(queue.toggleShuffle())
            assertEquals(tracks.drop(1), queue.upcomingQueue)
            assertEquals(tracks.first(), queue.currentTrack)
        }
        assertTrue("At least one of eight permutations of twelve entries must differ", changed)
    }

    @Test fun `off never reinserts consumed tracks or the current track`() {
        val queue = queue()
        queue.toggleShuffle()
        val consumed = mutableSetOf(tracks.first())
        repeat(4) { queue.advance(); consumed.add(queue.currentTrack!!) }
        queue.toggleShuffle()
        assertEquals(tracks.filterNot { it in consumed }, queue.upcomingQueue)
        assertEquals(4, queue.sessionBackStack.size)
    }

    @Test fun `manual inserts and moved entries retain play next order and provenance`() {
        val queue = queue()
        queue.toggleShuffle()
        queue.playNext(manual, PlaybackOrigin.SEARCH_SONGS)
        val moved = tracks.last()
        queue.playNext(moved, PlaybackOrigin.LIKED_SONGS)
        queue.toggleShuffle()
        assertEquals(listOf(moved, manual) + tracks.drop(1).dropLast(1), queue.upcomingQueue)
        queue.advance()
        assertEquals(PlaybackOrigin.LIKED_SONGS, queue.currentOrigin)
        queue.advance()
        assertEquals(PlaybackOrigin.SEARCH_SONGS, queue.currentOrigin)
        queue.advance()
        assertEquals(PlaybackOrigin.PLAYLIST, queue.currentOrigin)
    }

    @Test fun `explicit replay of current survives off and is consumed exactly once`() {
        val queue = queue()
        queue.toggleShuffle()
        queue.playNext(tracks.first(), PlaybackOrigin.SEARCH_SONGS)
        queue.toggleShuffle()
        assertEquals(tracks, queue.upcomingQueue)
        queue.advance()
        queue.toggleShuffle()
        queue.toggleShuffle()
        assertEquals(tracks.drop(1), queue.upcomingQueue)
        assertEquals(PlaybackOrigin.SEARCH_SONGS, queue.currentOrigin)
    }

    @Test fun `replacement while shuffled establishes a new canonical tail`() {
        val queue = queue()
        queue.toggleShuffle()
        val replacement = tracks.reversed()
        queue.setContext(replacement[3], replacement)
        queue.toggleShuffle()
        assertEquals(replacement.drop(4), queue.upcomingQueue)
        queue.toggleShuffle()
        queue.setContext(manual)
        queue.toggleShuffle()
        assertTrue(queue.upcomingQueue.isEmpty())
    }

    @Test fun `previous from an older context survives toggles without resurrecting that context`() {
        val queue = queue()
        queue.setContext(manual)
        queue.previous(0)
        queue.toggleShuffle()
        queue.toggleShuffle()
        assertEquals(listOf(manual), queue.upcomingQueue)
        assertEquals(tracks.first(), queue.currentTrack)
    }

    @Test fun `previous reinserts the visited entry ahead of the remaining canonical queue`() {
        val queue = queue()
        queue.toggleShuffle()
        queue.advance()
        val visited = queue.currentTrack!!
        queue.previous(0)
        queue.toggleShuffle()
        assertEquals(listOf(visited) + tracks.drop(1).filterNot { it == visited }, queue.upcomingQueue)
    }

    @Test fun `repeat all refill retains canonical snapshot including manual additions`() {
        val queue = queue()
        queue.playNext(manual, PlaybackOrigin.SEARCH_SONGS)
        queue.toggleRepeatMode()
        queue.toggleShuffle()
        repeat(tracks.size) { queue.advance() }
        assertTrue(queue.upcomingQueue.isEmpty())
        queue.advance()
        val firstOfCycle = queue.currentTrack
        queue.toggleShuffle()
        val canonical = listOf(tracks.first(), manual) + tracks.drop(1)
        assertEquals(canonical.filterNot { it == firstOfCycle }, queue.upcomingQueue)
    }

    @Test fun `repeat one leaves canonical queue intact`() {
        val queue = queue()
        queue.toggleRepeatMode(); queue.toggleRepeatMode()
        queue.toggleShuffle()
        queue.advance()
        queue.toggleShuffle()
        assertEquals(tracks.first(), queue.currentTrack)
        assertEquals(tracks.drop(1), queue.upcomingQueue)
    }

    @Test fun `failed forward and previous recovery remove only their consumed occurrences`() {
        val queue = queue()
        queue.advance()
        assertTrue(queue.recoverFailedTransition(tracks[1].id, tracks[0].id))
        queue.toggleShuffle(); queue.toggleShuffle()
        assertEquals(tracks.drop(2), queue.upcomingQueue)
        queue.advance()
        queue.previous(0)
        assertTrue(queue.recoverFailedTransition(tracks[0].id, tracks[2].id))
        queue.toggleShuffle(); queue.toggleShuffle()
        assertEquals(tracks.drop(3), queue.upcomingQueue)
        assertEquals(tracks[2], queue.currentTrack)
    }

    @Test fun `constructor duplicates and clear preserve occurrence counts`() {
        val queue = PlaybackQueueEngine(listOf(tracks[0], tracks[1], tracks[1], tracks[2]))
        queue.toggleShuffle()
        queue.advance()
        val consumed = queue.currentTrack!!
        queue.toggleShuffle()
        val expected = mutableListOf(tracks[1], tracks[1], tracks[2]).apply { remove(consumed) }
        assertEquals(expected, queue.upcomingQueue)
        queue.toggleShuffle()
        queue.clear()
        queue.toggleShuffle()
        assertNull(queue.currentTrack)
        assertTrue(queue.upcomingQueue.isEmpty())
    }
}
