package pe.lee.app.ui.reader

import kotlin.math.ceil

private const val MIN_INTERVAL = 2500L
private const val MAX_INTERVAL = 240_000L
private const val MAX_JUMP = .05
private const val MIN_SAMPLES = 3
private const val MILLIS_PER_MINUTE = 60_000.0

internal class ReadingPace {
    private var previous = 0.0
    private var since = 0L
    private var active = false
    private var samples = 0
    private var distance = 0.0
    private var duration = 0L

    fun pause() {
        active = false
    }

    fun record(position: Double, now: Long): Int? {
        if (!position.isFinite() || position !in 0.0..1.0) return null
        val change = position - previous
        val elapsed = now - since
        val reset = !active || change !in 0.0..MAX_JUMP || elapsed > MAX_INTERVAL
        val sample = !reset && change > 0 && elapsed >= MIN_INTERVAL
        if (sample) {
            distance += change
            duration += elapsed
            samples++
        }
        if (reset || sample) {
            active = true
            previous = position
            since = now
        }
        return estimate(position)
    }

    private fun estimate(position: Double): Int? = when {
        position == 1.0 -> 0
        samples < MIN_SAMPLES -> null
        else -> ceil((1.0 - position) * duration / distance / MILLIS_PER_MINUTE).toInt()
    }
}
