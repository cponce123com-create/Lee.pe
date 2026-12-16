package pe.lee.app.ui.library

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.repository.AudioProgressStore
import pe.lee.core.domain.BackupArchiveException

class BackupPreferencesTest {
    private val pdf = BookEntity(uri = "content://source/pdf", title = "Libro", format = "PDF", importedAt = 1)
    private val empty = emptyMap<String, Any>()

    @Test
    fun relinkedSettingsKeepTypedValuesAndNeverReplaceLocalChoices() {
        val uri = "content://folder/new:book"
        val source = JSONObject()
            .put("pdf-rotation:", 270.0)
            .put("pdf-zoom:", 2.5)
            .put("pdf-continuous:", true)
            .put("reader-brightness:", .7)
            .put("keep-screen-on:", false)
            .put("epub-preferences:", "{}")
            .put("tts-voice:", "es-PE")
            .put("tts-speed:", 1)
            .put("audio-speed:", 1.25)
            .put("unrelated:", "ignore")
        val local = mapOf("reader-brightness:$uri" to 0f, "pdf-continuous:$uri" to false)
        val updates = missingReaderSettings(source, uri, local)
        assertEquals(7, updates.size)
        assertEquals(270, updates["pdf-rotation:$uri"])
        assertEquals(2.5f, updates["pdf-zoom:$uri"])
        assertEquals(false, updates["keep-screen-on:$uri"])
        assertEquals("{}", updates["epub-preferences:$uri"])
        assertEquals("es-PE", updates["tts-voice:$uri"])
        assertEquals(1f, updates["tts-speed:$uri"])
        assertEquals(1.25f, updates["audio-speed:$uri"])
        assertEquals(empty, missingReaderSettings(source, uri, local + updates))
    }

    @Test
    fun acceptsAllQuarterTurnsAndZoomLimits() {
        for (angle in listOf(0, 90, 180, 270)) {
            for (zoom in listOf(1f, 1.25f, 2.875f, 3f)) {
                val data = mapOf("pdf-zoom:" + pdf.uri to zoom, "pdf-rotation:" + pdf.uri to angle)
                val result = bookPreferences(pdf, data, empty) { error("valid value omitted") }
                validateBackupPreferences(result)
                assertEquals(angle, result.getInt("pdf-rotation:"))
                assertEquals(zoom.toDouble(), result.getDouble("pdf-zoom:"), 0.0)
            }
        }
    }

    @Test
    fun acceptsMissingOrNullSettingsFromEarlierVersions() {
        validateBackupPreferences(JSONObject())
        validateBackupPreferences(JSONObject().put("pdf-zoom:", JSONObject.NULL).put("pdf-rotation:", JSONObject.NULL))
    }

    @Test
    fun invalidValuesAreRejectedOnImportAndOmittedOnExport() {
        val invalid = mapOf(
            "pdf-rotation:" to listOf(-90, 1, 90.5, 360, 4_294_967_296L, "90", true),
            "pdf-zoom:" to listOf(0.9, 3.01, false, "2.5"),
            "pdf-continuous:" to listOf(0, "false"),
            "epub-preferences:" to listOf(2, "x".repeat(32_001)),
            "reader-brightness:" to listOf(-2, 1.01, "0"),
            "keep-screen-on:" to listOf(1, "true"),
            "tts-voice:" to listOf(false, "x".repeat(513)),
            "tts-speed:" to listOf(0.49, 2.01, "1.5"),
            "audio-speed:" to listOf(0.5, 3, "1"),
        )
        for ((key, values) in invalid) {
            for (value in values) {
                val failure = assertThrows(BackupArchiveException::class.java) {
                    validateBackupPreferences(JSONObject().put(key, value))
                }
                assertEquals(BackupArchiveException.Reason.INVALID_DATA, failure.reason)
                var count = 0
                val result = bookPreferences(pdf, mapOf(key + pdf.uri to value), empty) { count++ }
                assertEquals(1, count)
                assertFalse(result.has(key))
            }
        }
    }

    @Test
    fun nonFiniteSettingsDoNotDiscardOtherValuesOrLeakOtherBooks() {
        val settings = mapOf(
            "pdf-zoom:" + pdf.uri to Float.NaN,
            "tts-speed:" + pdf.uri to Float.POSITIVE_INFINITY,
            "reader-brightness:" + pdf.uri to Float.NEGATIVE_INFINITY,
            "pdf-rotation:" + pdf.uri to 180,
            "pdf-zoom:other" to 2.5f,
            "private:" + pdf.uri to "hidden",
        )
        var count = 0
        val result = bookPreferences(pdf, settings, empty) { count++ }
        assertEquals(3, count)
        assertEquals(1, result.length())
        assertEquals(180, result.getInt("pdf-rotation:"))
    }

    @Test
    fun audioPositionHonorsLimitsAndRejectsCorruption() {
        val audio = pdf.copy(format = "Audio")
        val key = AudioProgressStore.positionKey(audio.uri)
        for (position in listOf(0L, 1L, 315_360_000_000L)) {
            val result = bookPreferences(audio, empty, mapOf(key to position)) { error("valid position omitted") }
            assertEquals(position, result.getLong("audioPositionMs"))
        }
        for (position in listOf(-1L, 315_360_000_001L, 1.5, "0", Float.NaN)) {
            var count = 0
            val result = bookPreferences(audio, empty, mapOf(key to position)) { count++ }
            assertFalse(result.has("audioPositionMs"))
            assertEquals(1, count)
        }
    }
}
