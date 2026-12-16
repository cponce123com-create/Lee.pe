package pe.lee.app.ui.library

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingDayTransitionsTest {
    private val today = LocalDate.of(2024, 3, 1)

    @Test
    fun followsCalendarOverLeapDayAndYearBoundary() {
        val days = List(100) { today.minusDays(it.toLong()).toString() }
        assertEquals(100, streakThrough(days.reversed(), today))
        assertEquals(99, streakThrough(days.drop(1), today))
        assertEquals(1, streakThrough(days - "2024-02-29", today))
    }

    @Test
    fun largeHistoryIgnoresFutureDuplicatesAndUnrelatedValues() {
        val days = List(20_000) { today.minusDays(it.toLong()).toString() }
        assertEquals(20_000, streakThrough(days + days + listOf("2024-03-02", "invalid"), today))
        assertEquals(0, streakThrough(listOf("2024-03-02", "2024-02-30"), today))
        assertEquals(0, streakThrough(emptyList(), today))
    }

    @Test
    fun nextMidnightRespectsShortAndLongDays() {
        val zone = ZoneId.of("America/New_York")
        for ((date, hours) in listOf("2024-03-10" to 23L, "2024-11-03" to 25L, "2024-05-01" to 24L)) {
            val start = LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli()
            assertEquals(hours * 3_600_000L, millisUntilTomorrow(start, zone))
        }
    }

    @Test
    fun limaMidnightIsNotUtcMidnight() {
        val instant = Instant.parse("2026-12-14T04:59:59.999Z").toEpochMilli()
        assertEquals(1L, millisUntilTomorrow(instant, ZoneId.of("America/Lima")))
        assertEquals(86_400_000L, millisUntilTomorrow(instant + 1L, ZoneId.of("America/Lima")))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun emissionsContinueAcrossMidnightsAndRefreshOnResume() = runTest {
        val zone = ZoneId.systemDefault()
        val midnight = today.atStartOfDay(zone).toInstant().toEpochMilli()
        var base = midnight - 1
        val days = readingDays { base + testScheduler.currentTime }
        assertEquals(listOf("2024-02-29", "2024-03-01", "2024-03-02"), days.take(3).toList())
        base += 7 * 86_400_000L
        assertEquals(readingDayKey(base + testScheduler.currentTime), days.first())
    }
}
