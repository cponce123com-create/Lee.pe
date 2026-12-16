package pe.lee.app.ui.library

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryTest {
    private val first = StudyRow("a", "Uno", "Lectura diaria", "¿Por qué? #lima", 2000)
    private val second = StudyRow("b", "Dos", "Lectura lenta", "#Lima", 1000)
    private val sample = listOf(first, second)

    @Test
    fun topicsRequireDistinctBooks() {
        assertTrue(studyReport(listOf(first, first), StudyView.CROSS).isEmpty())
        assertEquals(listOf("#lima\nUno\nDos"), studyReport(sample, StudyView.CROSS))
        assertEquals(listOf("lectura × 2"), studyReport(sample, StudyView.TERMS))
    }

    @Test
    fun sourceAndTimelineRespectBookIdentityAndDate() {
        assertEquals(listOf("Uno × 2"), studyReport(listOf(first, first), StudyView.SOURCES))
        assertTrue(studyReport(sample, StudyView.TIMELINE).first().endsWith(second.excerpt()))
        assertEquals(4, studyReport(sample, StudyView.OUTLINE).size)
    }

    @Test
    fun contrastAndReviewDoNotInventEntries() {
        assertTrue(studyReport(listOf(first, first), StudyView.CONTRAST).isEmpty())
        assertEquals(listOf(first.excerpt()), studyReport(sample, StudyView.QUESTIONS))
        assertTrue(studyReport(sample, StudyView.MISSING).isEmpty())
        assertEquals(1, studyReport(listOf(first.copy(note = "")), StudyView.MISSING).size)
    }

    @Test
    fun weeklyGoalCountsDistinctDaysAcrossYears() {
        val keys = listOf("2026-12-26", "2026-12-27", "2026-12-27", "2027-01-02", "2027-01-03", "invalid")
        assertEquals(2, weekRead(keys, LocalDate.of(2027, 1, 2)))
    }

    @Test
    fun signatureRequiresExplicitInput() {
        assertEquals("Hola", signedPost("Hola", "", false))
        assertEquals("Hola\n— Luz\n📖 Lee.pe", signedPost("Hola", " Luz\nextra", true))
    }
}
