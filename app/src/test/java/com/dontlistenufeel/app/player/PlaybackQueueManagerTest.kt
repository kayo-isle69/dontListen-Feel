package com.dontlistenufeel.app.player

import android.view.KeyEvent
import com.dontlistenufeel.app.data.local.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlaybackQueueManagerTest {
    private fun track(id: String) = TrackEntity(id = id, title = "Title $id", artist = "Artist")

    @Test
    fun `playNext, addToQueue, moveItem, and removeItem maintain accurate currentIndex`() {
        val qm = PlaybackQueueManager(Random(1))
        qm.setQueue(listOf(track("1"), track("2"), track("3")), startIndex = 0)

        qm.playNext(track("next"))
        assertEquals(listOf("1", "next", "2", "3"), qm.state.items.map { it.id })
        assertEquals(0, qm.state.currentIndex)

        qm.addToQueue(track("end"))
        assertEquals("end", qm.state.items.last().id)

        // Move currently playing track from index 0 to index 2
        qm.moveItem(0, 2)
        assertEquals(2, qm.state.currentIndex)
        assertEquals("1", qm.state.currentTrack?.id)

        // Remove item before current -> currentIndex shifts down by 1
        qm.removeItem(0)
        assertEquals(1, qm.state.currentIndex)
        assertEquals("1", qm.state.currentTrack?.id)
    }

    @Test
    fun `repeat modes compute next index accurately`() {
        val qm = PlaybackQueueManager(Random(1))
        qm.setQueue(listOf(track("1"), track("2")), startIndex = 1)

        // RepeatMode.OFF at end of queue -> null
        assertNull(qm.computeNextIndex(userInitiated = false))

        // RepeatMode.ALL wraps to 0
        qm.cycleRepeatMode()
        assertEquals(RepeatMode.ALL, qm.state.repeatMode)
        assertEquals(0, qm.computeNextIndex(userInitiated = false))

        // RepeatMode.ONE stays on 1 on auto-advance, advances on user skip
        qm.cycleRepeatMode()
        assertEquals(RepeatMode.ONE, qm.state.repeatMode)
        assertEquals(1, qm.computeNextIndex(userInitiated = false))
    }

    @Test
    fun `cycleTransportMode switches cleanly between normal, shuffle, and repeat song`() {
        val qm = PlaybackQueueManager(Random(1))
        assertEquals(TransportCycleMode.NORMAL, qm.state.transportCycleMode)

        qm.cycleTransportMode()
        assertEquals(TransportCycleMode.SHUFFLE, qm.state.transportCycleMode)
        assertTrue(qm.state.shuffleEnabled)
        assertEquals(RepeatMode.OFF, qm.state.repeatMode)

        qm.cycleTransportMode()
        assertEquals(TransportCycleMode.REPEAT_ONE, qm.state.transportCycleMode)
        assertFalse(qm.state.shuffleEnabled)
        assertEquals(RepeatMode.ONE, qm.state.repeatMode)

        qm.cycleTransportMode()
        assertEquals(TransportCycleMode.NORMAL, qm.state.transportCycleMode)
        assertFalse(qm.state.shuffleEnabled)
        assertEquals(RepeatMode.OFF, qm.state.repeatMode)
    }

    @Test
    fun `headphone button policy blocks media keys only when toggle is off`() {
        assertFalse(HeadphoneButtonPolicy.shouldBlockMediaKeyEvent(true, KeyEvent.KEYCODE_MEDIA_NEXT))
        assertTrue(HeadphoneButtonPolicy.shouldBlockMediaKeyEvent(false, KeyEvent.KEYCODE_MEDIA_NEXT))
        assertTrue(HeadphoneButtonPolicy.shouldBlockMediaKeyEvent(false, KeyEvent.KEYCODE_HEADSETHOOK))
        assertFalse(HeadphoneButtonPolicy.shouldBlockMediaKeyEvent(false, KeyEvent.KEYCODE_VOLUME_UP))
    }
}
