package pe.lee.app.ui.audio

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackCoordinationTest {
    @Test
    fun remainingTimeFollowsListeningSpeedAndBounds() {
        assertEquals(30_000L, listeningTimeLeft(80_000L, 20_000L, 2f))
        assertEquals(60_000L, listeningTimeLeft(80_000L, 20_000L, Float.NaN))
        assertEquals(0L, listeningTimeLeft(1L, 2L, 1f))
        assertEquals(0L, listeningTimeLeft(-1L, 0L, 1f))
    }

    @Test
    fun switchingPlayersPausesOnlyTheOutgoingSource() {
        val playback = PlaybackCoordinator()
        val audio = Any()
        val speech = Any()
        val paused = mutableListOf<String>()
        playback.activate(audio) {
            paused.add("audio")
            playback.release(audio)
        }
        playback.activate(speech) { paused.add("speech") }
        playback.release(audio)
        playback.activate(audio) { paused.add("audio") }
        assertEquals(listOf("audio", "speech"), paused)
    }

    @Test
    fun repeatedReadyEventsDoNotPauseTheSamePlayer() {
        val playback = PlaybackCoordinator()
        val owner = Any()
        playback.activate(owner) { error("stale callback") }
        playback.activate(owner) { error("same player") }
        playback.release(owner)
        playback.activate(Any()) {}
    }

    @Test
    fun cancellationPreventsLatePause() = runTest {
        val timer = BookSleepTimer(this)
        timer.schedule("a", 1, { "a" }) { error("cancelled timer") }
        advanceTimeBy(1)
        timer.schedule("a", 0, { "a" }) {}
        advanceUntilIdle()
    }

    @Test
    fun replacingTimerOnlyFiresNewDeadline() = runTest {
        val timer = BookSleepTimer(this)
        var pauses = 0
        timer.schedule("a", 1, { "a" }) { pauses++ }
        advanceTimeBy(1)
        timer.schedule("a", 2, { "a" }) { pauses++ }
        advanceTimeBy(60_001)
        assertEquals(0, pauses)
        advanceUntilIdle()
        assertEquals(1, pauses)
    }

    @Test
    fun staleControlCannotCancelCurrentBookTimer() = runTest {
        val timer = BookSleepTimer(this)
        var pauses = 0
        timer.schedule("b", 1, { "b" }) { pauses++ }
        timer.schedule("a", 0, { "b" }) {}
        advanceUntilIdle()
        assertEquals(1, pauses)
    }

    @Test
    fun newBookIsNotPausedByExpiredTimer() = runTest {
        var current = "a"
        val timer = BookSleepTimer(this)
        timer.schedule(current, 1, { current }) { error("new book") }
        advanceTimeBy(1)
        current = "b"
        advanceUntilIdle()
    }

    @Test
    fun timerCannotExceedOneHour() = runTest {
        var paused = false
        val timer = BookSleepTimer(this)
        timer.schedule("a", Int.MAX_VALUE, { "a" }) { paused = true }
        advanceTimeBy(3_600_001)
        assertTrue(paused)
    }

    @Test
    fun progressTracksSlowPlaybackAndBackwardsSeeksWithoutRepeatedWrites() {
        val writes = mutableListOf<Long>()
        val progress = AudioCheckpoints { _, position -> writes.add(position) }
        for (position in listOf(0L, 3750L, 3750L, 1200L)) progress.save("a", position, false)
        assertEquals(listOf(0L, 3750L, 1200L), writes)
    }

    @Test
    fun leavingCompletedBookDoesNotRestoreEndPosition() {
        val writes = mutableMapOf<String, Long>()
        val progress = AudioCheckpoints { id, position -> writes[id] = position }
        progress.save("a", 100L, true)
        progress.leave("a", 100L)
        progress.save("b", 42L, false)
        assertEquals(mapOf("a" to 0L, "b" to 42L), writes)
    }

    @Test
    fun changingBooksPreservesOutgoingPositionEvenWhenOffsetsMatch() {
        val writes = mutableMapOf<String, Long>()
        val progress = AudioCheckpoints { id, position -> writes[id] = position }
        progress.save("a", 1L, false)
        progress.leave("a", 42L)
        progress.save("b", 42L, false)
        assertEquals(mapOf("a" to 42L, "b" to 42L), writes)
    }

    @Test
    fun unknownPositionsNeverOverwriteSavedAudio() {
        val progress = AudioCheckpoints { _, _ -> error("unexpected write") }
        progress.save(null, 1L, false)
        progress.save(" ", 1L, false)
        progress.save("a", Long.MIN_VALUE, false)
    }

    @Test
    fun boundsSeekWithoutAssumingAnUnknownDurationIsZero() {
        assertEquals(0L, boundedAudioPosition(-1L, 5L))
        assertEquals(5L, boundedAudioPosition(100L, 5L))
        assertEquals(100L, boundedAudioPosition(100L, -1L))
    }

    @Test
    fun unknownSpeedsResetToNormal() {
        for (speed in listOf(Float.NaN, Float.POSITIVE_INFINITY, 0f, 3f)) assertEquals(1f, validAudioSpeed(speed), 0f)
        for (speed in audioSpeeds) assertEquals(speed, validAudioSpeed(speed), 0f)
    }
}
