package pe.lee.app.ui.library

import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ReadingExtrasTest {
    @Test
    fun yearSkipsDuplicatesFutureOtherYearsAndInvalidDates() {
        val keys = listOf("2024-02-29", "2024-02-29", "2024-04-01", "2023-01-01", "2024-01-12", "bad")
        assertEquals(mapOf(Month.JANUARY to 1, Month.FEBRUARY to 1), annualMonths(keys, LocalDate.parse("2024-03-01")))
    }

    @Test
    fun textExportKeepsOnlyThreeColumns() {
        val line = studyLine("Un libro", "a\tb\nc", "=1", true)
        assertEquals(listOf("\"a b c\"", "\"'=1\"", "\"Un libro\""), line.split('\t'))
        assertFalse(studyLine("T", "![imagen](url)", "<script>", false).contains("<script>"))
    }

    @Test
    fun speedReadingKeepsWordsSplitAcrossBlocks() {
        assertEquals(listOf("dos", "árboles"), focusWords(listOf(" dos\n ár", "boles ")))
    }
}
