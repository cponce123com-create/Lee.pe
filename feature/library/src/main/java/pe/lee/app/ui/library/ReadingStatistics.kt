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

internal data class ReadingCalendar(val month: Int, val year: Int, val longest: Int)

internal fun readingCalendar(keys: List<String>, today: LocalDate): ReadingCalendar {
    val days = keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.filter { it <= today }.toSortedSet()
    var previous: LocalDate? = null
    var current = 0
    var longest = 0
    for (day in days) {
        current = if (previous?.plusDays(1) == day) current + 1 else 1
        previous = day
        longest = maxOf(longest, current)
    }
    return ReadingCalendar(
        days.count { it.year == today.year && it.month == today.month },
        days.count { it.year == today.year },
        longest,
    )
}

internal fun annualMonths(keys: List<String>, today: LocalDate): Map<java.time.Month, Int> {
    val days = keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
        .filter { it.year == today.year && it <= today }.distinct()
    return days.groupingBy { it.month }.eachCount().toSortedMap()
}
