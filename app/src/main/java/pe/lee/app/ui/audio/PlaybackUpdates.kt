package pe.lee.app.ui.audio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Main-thread periodic work. Repeated events must not postpone an existing deadline. */
internal class PlaybackUpdates(private val scope: CoroutineScope, private val intervalMs: Long, private val tick: () -> Unit) {
    private var job: Job? = null

    init {
        require(intervalMs > 0L)
    }

    fun setActive(active: Boolean): Boolean {
        if (active == (job?.isActive == true)) return false
        job?.cancel()
        job = if (active) {
            scope.launch {
                while (isActive) {
                    delay(intervalMs)
                    tick()
                }
            }
        } else {
            null
        }
        return true
    }
}

private const val SEEK_STEP_MS = 10_000L

internal fun skipAudio(position: Long, duration: Long, forward: Boolean): Long {
    val current = boundedAudioPosition(position, duration)
    val limit = duration.takeIf { it > 0L } ?: Long.MAX_VALUE
    return if (forward) current + minOf(SEEK_STEP_MS, limit - current) else (current - SEEK_STEP_MS).coerceAtLeast(0L)
}

internal fun audioSnapshot(position: Long, duration: Long, speed: Float, playing: Boolean, errorMessageRes: Int?): AudioPlayerState =
    AudioPlayerState(
        positionMs = boundedAudioPosition(position, duration),
        durationMs = duration.coerceAtLeast(0L),
        speed = validAudioSpeed(speed),
        playing = playing,
        errorMessageRes = errorMessageRes,
    )
