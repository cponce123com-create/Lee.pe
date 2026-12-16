package pe.lee.app.ui.library

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.local.CollectionEntity
import pe.lee.app.data.local.LocalBackupSnapshot
import pe.lee.app.data.local.ReadingAnnotationEntity
import pe.lee.app.data.local.ReadingSessionEntity
import pe.lee.app.data.repository.AudioProgressStore
import pe.lee.core.domain.BackupArchiveException
import pe.lee.core.domain.BackupCipherException
import pe.lee.core.domain.LocalBackupCipher

class BackupRoundTripTest {
    private val password = "prueba-local-2026"
    private val epub = BookEntity(uri = "content://epub", title = "Río", format = "EPUB", importedAt = 1, epubLocator = "{}")
    private val pdf = epub.copy(uri = "content://pdf", format = "PDF", epubLocator = null, pdfPageIndex = 42)
    private val audio = epub.copy(uri = "content://audio", format = "Audio", epubLocator = null)
    private val positions = mapOf(AudioProgressStore.positionKey(audio.uri) to 12345L)
    private val snapshot = LocalBackupSnapshot(
        books = listOf(epub, pdf, audio),
        annotations = listOf(
            ReadingAnnotationEntity("one", epub.uri, "UNDERLINE", "{}", selectedText = "línea", createdAt = 1),
            ReadingAnnotationEntity("two", pdf.uri, "UNDERLINE", """{"pageIndex":42}""", colorArgb = -1, createdAt = 2),
        ),
        sessions = listOf(ReadingSessionEntity("2024-02-29", epub.uri, 86400L)),
        collections = listOf(CollectionEntity(name = "Perú", normalizedName = "perú")),
        bookCollectionNames = mapOf(epub.uri to listOf("Perú")),
    )

    private fun encoded(): ByteArray {
        val settings = mapOf(
            "pdf-continuous:" + pdf.uri to true,
            "tts-voice:" + epub.uri to "es-PE",
            "audio-speed:" + audio.uri to 1.5f,
            "private:" + epub.uri to "omit",
        )
        return LocalLibraryBackup.encode(snapshot, settings, positions, 45, password)
    }

    @Test
    fun encryptedArchivePreservesBothReadersAndAudio() {
        val bytes = LocalLibraryBackup.readArchivePayload(encoded().inputStream())
        assertTrue(LocalBackupCipher.isEncrypted(bytes))
        val archive = LocalLibraryBackup.decode(bytes, password)
        assertTrue(bytes.all { it == 0.toByte() })
        assertEquals(snapshot.annotations, archive.snapshot.annotations)
        assertEquals(snapshot.sessions, archive.snapshot.sessions)
        assertEquals(snapshot.collections, archive.snapshot.collections)
        assertEquals(snapshot.bookCollectionNames, archive.snapshot.bookCollectionNames)
        assertEquals(42, archive.snapshot.books[1].pdfPageIndex)
        assertEquals("{}", archive.snapshot.books.first().epubLocator)
        assertEquals(45, archive.dailyGoalMinutes)
        assertTrue(archive.settings.getValue(pdf.uri).getBoolean("pdf-continuous:"))
        assertEquals("es-PE", archive.settings.getValue(epub.uri).getString("tts-voice:"))
        assertFalse(archive.settings.getValue(epub.uri).has("private:"))
        assertEquals(1.5, archive.settings.getValue(audio.uri).getDouble("audio-speed:"), 0.0)
        assertEquals(12345L, archive.settings.getValue(audio.uri).getLong("audioPositionMs"))
    }

    @Test
    fun missingAndIncorrectPasswordsClearConsumedBuffers() {
        val bytes = encoded()
        val copy = bytes.copyOf()
        assertThrows(BackupPasswordRequiredException::class.java) { LocalLibraryBackup.decode(copy, null) }
        assertTrue(copy.all { it == 0.toByte() })
        assertThrows(BackupCipherException::class.java) { LocalLibraryBackup.decode(bytes, "otra-clave") }
        assertTrue(bytes.all { it == 0.toByte() })
    }

    @Test
    fun savedPhrasesSurviveEncryptedBackupInBothReaders() {
        val phrases = snapshot.annotations.map { it.copy(kind = "PHRASE", selectedText = "Frase del libro") }
        val source = snapshot.copy(annotations = phrases)
        val payload = LocalLibraryBackup.encode(source, emptyMap<String, Any>(), positions, 30, password)
        assertEquals(phrases, LocalLibraryBackup.decode(payload, password).snapshot.annotations)
    }

    @Test
    fun unknownAnnotationKindStillFailsBeforeEncryption() {
        val invalid = snapshot.copy(annotations = listOf(snapshot.annotations.first().copy(kind = "UNKNOWN")))
        assertThrows(BackupArchiveException::class.java) {
            LocalLibraryBackup.encode(invalid, emptyMap<String, Any>(), positions, 30, password)
        }
    }

    @Test
    fun legacyPlaintextWithoutPasswordStillOpens() {
        val bytes = """{"schema":"lee.pe.local-library","version":1,"books":[],"annotations":[],"sessions":[]}""".toByteArray()
        assertTrue(LocalLibraryBackup.decode(bytes, null).snapshot.books.isEmpty())
        assertTrue(bytes.all { it == 0.toByte() })
    }

    @Test
    fun missingAudioPositionsUseRelinkedUriAndRespectLocalZero() {
        val local = "content://new"
        val key = AudioProgressStore.positionKey(local)
        val mapping = mapOf(audio.uri to local)
        val archive = LocalBackupArchive(snapshot, mapOf(audio.uri to JSONObject().put("audioPositionMs", 99)), null)
        val empty = emptyMap<String, Long>()
        assertEquals(mapOf(key to 99L), LocalLibraryBackup.missingAudioPositions(archive, mapping, empty))
        assertEquals(empty, LocalLibraryBackup.missingAudioPositions(archive, mapping, mapOf(key to 0L)))
        assertEquals(empty, LocalLibraryBackup.missingAudioPositions(archive, emptyMap(), empty))
    }

    @Test
    fun nullAudioPositionAndNonAudioBooksAreIgnored() {
        val settings = mapOf(
            audio.uri to JSONObject().put("audioPositionMs", JSONObject.NULL),
            pdf.uri to JSONObject().put("audioPositionMs", 500),
        )
        val archive = LocalBackupArchive(snapshot, settings, null)
        val mapping = snapshot.books.associate { it.uri to it.uri }
        val result = LocalLibraryBackup.missingAudioPositions(archive, mapping, emptyMap<String, Long>())
        assertTrue(result.isEmpty())
    }

    @Test
    fun rejectsTruncatedOrWrappedVersionDurationAndGoal() {
        val book = JSONObject().put("uri", epub.uri).put("title", epub.title).put("format", epub.format)
            .put("importedAt", 1).put("pdfPageIndex", 0).put("readProgress", 0).put("isFavorite", false)
        val session = JSONObject().put("dayKey", "2024-02-29").put("bookUri", epub.uri).put("durationSeconds", 1)
        val root = JSONObject().put("schema", "lee.pe.local-library").put("version", 2)
            .put("books", JSONArray().put(book)).put("annotations", JSONArray()).put("sessions", JSONArray().put(session))
        assertEquals(1L, LocalLibraryBackup.parse(root.toString()).snapshot.sessions.single().durationSeconds)
        for (invalid in listOf<Number>(1.5, 4294967297L)) {
            for ((target, field) in listOf(root to "version", root to "dailyGoalMinutes", session to "durationSeconds")) {
                target.put(field, invalid)
                assertThrows(BackupArchiveException::class.java) { LocalLibraryBackup.parse(root.toString()) }
                target.put(field, 1)
            }
        }
    }
}
