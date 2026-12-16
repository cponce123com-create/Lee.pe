package pe.lee.app.ui.audio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackUpdatesTest {
    @Test
    fun idlePlayerDoesNotPoll() = runTest {
        val updates = PlaybackUpdates(this, 500L) { error("unexpected refresh") }
        assertFalse(updates.setActive(false))
        advanceTimeBy(86_400_000L)
    }

    @Test
    fun frequentEventsDoNotResetTheDeadlineOrStartMoreTimers() = runTest {
        var refreshes = 0
        val updates = PlaybackUpdates(this, 500L) { refreshes++ }
        assertTrue(updates.setActive(true))
        repeat(1_000) {
            advanceTimeBy(1)
            assertFalse(updates.setActive(true))
        }
        runCurrent()
        assertEquals(2, refreshes)
        updates.setActive(false)
    }

    @Test
    fun pausingJustBeforeDeadlineDropsThePendingRefresh() = runTest {
        var ticks = 0
        val updates = PlaybackUpdates(this, 500L) { ticks++ }
        updates.setActive(true)
        advanceTimeBy(499L)
        assertTrue(updates.setActive(false))
        advanceTimeBy(60_000L)
        assertEquals(0, ticks)
        updates.setActive(true)
        advanceTimeBy(501L)
        assertEquals(1, ticks)
        updates.setActive(false)
    }

    @Test
    fun backgroundSavingContinuesWhenTheScreenStopsRefreshing() = runTest {
        var frames = 0
        var saves = 0
        val ui = PlaybackUpdates(this, 500L) { frames++ }
        val service = PlaybackUpdates(this, 5_000L) { saves++ }
        ui.setActive(true)
        service.setActive(true)
        advanceTimeBy(1_001L)
        ui.setActive(false)
        advanceTimeBy(14_000L)
        assertEquals(2, frames)
        assertEquals(3, saves)
        service.setActive(false)
    }

    @Test
    fun cancellingNarrationStopsWakeLockRenewal() = runTest {
        val owner = Job()
        val updates = PlaybackUpdates(CoroutineScope(coroutineContext + owner), 600_000L) { error("closed narration") }
        updates.setActive(true)
        advanceTimeBy(599_999L)
        owner.cancel()
        advanceTimeBy(3_600_000L)
    }

    @Test
    fun refreshCanStopItself() = runTest {
        var ticks = 0
        lateinit var updates: PlaybackUpdates
        updates = PlaybackUpdates(this, 1L) {
            ticks++
            updates.setActive(false)
        }
        updates.setActive(true)
        advanceTimeBy(10_000L)
        assertEquals(1, ticks)
    }

    @Test
    fun invalidIntervalsCannotCreateBusyLoops() = runTest {
        for (duration in listOf(0L, -1L, Long.MIN_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) { PlaybackUpdates(this, duration) {} }
        }
    }

    @Test
    fun skipsNeverOverflowOrPassTheEnd() {
        assertEquals(0L, skipAudio(400L, 5_000L, false))
        assertEquals(5_000L, skipAudio(400L, 5_000L, true))
        assertEquals(Long.MAX_VALUE, skipAudio(Long.MAX_VALUE - 1, -1L, true))
        assertEquals(10_000L, skipAudio(Long.MIN_VALUE, Long.MIN_VALUE, true))
        assertEquals(9_000L, skipAudio(19_000L, -1L, false))
    }

    @Test
    fun snapshotHandlesUnknownDurationAndNonFiniteSpeed() {
        val state = audioSnapshot(12_000L, Long.MIN_VALUE, Float.NaN, false, 17)
        assertEquals(AudioPlayerState(positionMs = 12_000L, errorMessageRes = 17), state)
    }

    @Test
    fun snapshotBoundsPositionsWhileChangingTracks() {
        assertEquals(0L, audioSnapshot(Long.MIN_VALUE, 8L, 1f, false, null).positionMs)
        for (speed in audioSpeeds) {
            val state = audioSnapshot(10_000L, 1_000L, speed, true, null)
            assertEquals(AudioPlayerState(playing = true, durationMs = 1_000L, positionMs = 1_000L, speed = speed), state)
        }
    }
}
