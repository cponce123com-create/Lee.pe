package pe.lee.app.ui.audio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Both services deliver player events on the main thread. Pausing can trigger a synchronous callback. */
internal class PlaybackCoordinator {
    private var owner: Any? = null
    private var pauseOwner: (() -> Unit)? = null

    fun activate(source: Any, pause: () -> Unit) {
        val previous = pauseOwner.takeUnless { owner === source }
        owner = source
        pauseOwner = pause
        previous?.invoke()
    }

    fun release(source: Any) {
        if (owner === source) {
            owner = null
            pauseOwner = null
        }
    }
}

internal class BookSleepTimer(private val scope: CoroutineScope) {
    private var job: Job? = null

    fun schedule(book: String?, minutes: Int, currentBook: () -> String?, pause: () -> Unit) {
        if (book.isNullOrBlank() || book != currentBook()) return
        cancel()
        if (minutes > 0) {
            job = scope.launch {
                delay(minutes.coerceAtMost(MAX_MINUTES) * MINUTE_MS)
                job = null
                if (book == currentBook()) pause()
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }

    private companion object {
        const val MAX_MINUTES = 60
        const val MINUTE_MS = 60_000L
    }
}

internal val audioSpeeds = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

internal fun validAudioSpeed(value: Float): Float = value.takeIf { it in audioSpeeds } ?: 1f

internal fun boundedAudioPosition(position: Long, duration: Long): Long =
    if (duration > 0L) position.coerceIn(0L, duration) else position.coerceAtLeast(0L)

internal class AudioCheckpoints(private val write: (String, Long) -> Unit) {
    private var lastId: String? = null
    private var lastPosition = -1L
    private var completed = false

    fun save(id: String?, position: Long, ended: Boolean) {
        if (id.isNullOrBlank() || (!ended && position < 0L)) return
        val next = if (ended) 0L else position
        if (lastId != id || lastPosition != next) write(id, next)
        lastId = id
        lastPosition = next
        completed = ended
    }

    fun leave(id: String?, position: Long) {
        if (id != lastId || !completed) save(id, position, ended = false)
        lastId = null
        completed = false
    }
}

internal fun listeningTimeLeft(duration: Long, position: Long, speed: Float): Long {
    if (duration <= 0L) return 0L
    val remaining = duration - position.coerceIn(0L, duration)
    return (remaining / validAudioSpeed(speed).toDouble()).toLong()
}
