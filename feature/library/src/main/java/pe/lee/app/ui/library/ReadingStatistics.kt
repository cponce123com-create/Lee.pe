package pe.lee.app.ui.library

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive

internal fun readingDayKey(timestampMillis: Long): String = Instant.ofEpochMilli(timestampMillis)
    .atZone(ZoneId.systemDefault()).toLocalDate().toString()

internal fun millisUntilTomorrow(now: Long, zone: ZoneId): Long {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val midnight = today.plusDays(1).atStartOfDay(zone).toInstant()
    return (midnight.toEpochMilli() - now).coerceAtLeast(1L)
}

/** A new lifecycle collection always starts with the current day, including after a long suspension. */
internal fun readingDays(clock: () -> Long = System::currentTimeMillis): Flow<String> = flow {
    while (currentCoroutineContext().isActive) {
        val now = clock()
        emit(readingDayKey(now))
        delay(millisUntilTomorrow(now, ZoneId.systemDefault()))
    }
}

internal fun calculateReadingStreak(dayKeys: List<String>, nowMillis: Long): Int =
    streakThrough(dayKeys, Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).toLocalDate())

/** Count today or yesterday first. Duplicate and future entries cannot increase a streak. */
internal fun streakThrough(dayKeys: List<String>, today: LocalDate): Int {
    val recordedDays = dayKeys.toHashSet()
    var day = if (today.toString() in recordedDays) today else today.minusDays(1)
    var streak = 0
    while (day.toString() in recordedDays) {
        streak++
        day = day.minusDays(1)
    }
    return streak
}
