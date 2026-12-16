package pe.lee.app.ui.library

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.local.LocalBackupSnapshot
import pe.lee.app.data.local.ReadingAnnotationEntity
import pe.lee.app.data.local.ReadingSessionEntity
import pe.lee.core.domain.BackupArchiveException

class LocalLibraryBackupTest {
    @Test
    fun stalledBackupIsClosedAndRejectedWithoutRetryingForever() {
        var closed = false
        var calls = 0
        val input = object : java.io.ByteArrayInputStream(byteArrayOf(1)) {
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                check(calls++ == 0)
                return 0
            }

            override fun close() {
                closed = true
            }
        }
        assertThrows(BackupArchiveException::class.java) { LocalLibraryBackup.readArchivePayload(input) }
        assertTrue(closed)
    }

    private fun root(books: String = "[]", notes: String = "[]", settings: String = "{}") =
        """{"schema":"lee.pe.local-library","version":1,"books":$books,"annotations":$notes,"sessions":[],"settings":$settings}"""

    private val book = """
        {"uri":"content://example/test","title":"Mi libro","format":"EPUB",
        "importedAt":1,"lastOpenedAt":2,"epubLocator":null,
        "readProgress":0.5,"pdfPageIndex":0,"isFavorite":true,"collectionId":null}
    """.trimIndent()

    @Test
    fun notebookRestorePreservesQuotesAndRejectsDuplicateIds() {
        val entry = """
            {"id":"first","bookUri":"content://example/test","kind":"HIGHLIGHT",
             "locatorJson":"{}","selectedText":"árbol","noteText":"nota","createdAt":1,"updatedAt":2}
        """.trimIndent()
        val result = LocalLibraryBackup.parse(root("[$book]", "[$entry]")).snapshot.annotations.single()
        assertEquals("árbol", result.selectedText)
        assertEquals("nota", result.noteText)
        assertThrows(BackupArchiveException::class.java) {
            LocalLibraryBackup.parse(root("[$book]", "[$entry,$entry]"))
        }
    }

    @Test
    fun restoresAudioSpeedIndependentlyOfNarrationVoice() {
        val audio = book.replace("EPUB", "Audio")
        val extras = """{"content://example/test":{"audio-speed:":1.25,"tts-speed:":0.75,"audioPositionMs":12000}}"""
        val saved = LocalLibraryBackup.parse(root(books = "[$audio]", settings = extras)).settings.getValue("content://example/test")
        assertEquals(1.25, saved.getDouble("audio-speed:"), 0.0)
        assertEquals(0.75, saved.getDouble("tts-speed:"), 0.0)
        assertEquals(12000L, saved.getLong("audioPositionMs"))
    }

    @Test
    fun rejectsUnsupportedAudioSpeedRangeAndTypes() {
        for (speed in listOf("0", "2.1", "true", "\"fast\"")) {
            val extras = """{"content://example/test":{"audio-speed:":$speed}}"""
            assertThrows(IOException::class.java) { LocalLibraryBackup.parse(root(books = "[$book]", settings = extras)) }
        }
    }

    @Test
    fun pdfPageRejectsFractionalOrWrappedIndices() {
        for (raw in listOf("1.5", "-0.5", "4294967296", "1e30")) {
            val invalid = book.replace("\"pdfPageIndex\":0", "\"pdfPageIndex\":$raw")
            assertThrows(IOException::class.java) { LocalLibraryBackup.parse(root(books = "[$invalid]")) }
        }
    }

    @Test
    fun pdfPageAndContinuousModeSurviveParsing() {
        val pdf = book.replace("EPUB", "PDF").replace("\"pdfPageIndex\":0", "\"pdfPageIndex\":42")
        val settings = """{"content://example/test":{"pdf-continuous:":true}}"""
        val archive = LocalLibraryBackup.parse(root(books = "[$pdf]", settings = settings))
        assertEquals(42, archive.snapshot.books.single().pdfPageIndex)
        assertTrue(archive.settings.getValue("content://example/test").getBoolean("pdf-continuous:"))
    }

    @Test
    fun invalidReaderSettingsAreRejectedBeforeMerge() {
        val entries = listOf(
            "\"pdf-continuous:\":1",
            "\"tts-speed:\":0",
            "\"reader-brightness:\":2",
            "\"audioPositionMs\":-0.5",
            "\"audioPositionMs\":1.25",
        )
        for (entry in entries) {
            val settings = """{"content://example/test":{$entry}}"""
            assertThrows(IOException::class.java) { LocalLibraryBackup.parse(root(books = "[$book]", settings = settings)) }
        }
    }

    @Test
    fun repeatedUriCannotOverwriteAnotherReaderPosition() {
        assertThrows(IOException::class.java) { LocalLibraryBackup.parse(root(books = "[$book,$book]")) }
    }

    @Test
    fun validEmptyBackupIsAllowed() {
        val archive = LocalLibraryBackup.parse(root())
        assertEquals(0, archive.snapshot.books.size)
        assertEquals(0, archive.snapshot.annotations.size)
    }

    @Test
    fun validBookRestoresProgressMetadata() {
        val archive = LocalLibraryBackup.parse(root(books = "[$book]"))
        assertEquals(1, archive.snapshot.books.size)
        assertEquals(0.5f, archive.snapshot.books.single().readProgress, 0.00001f)
    }

    @Test
    fun unsupportedVersionIsRejected() {
        assertThrows(IOException::class.java) {
            LocalLibraryBackup.parse(root().replace("\"version\":1", "\"version\":99"))
        }
    }

    @Test
    fun invalidProgressIsRejectedBeforeDatabaseWrites() {
        assertThrows(IOException::class.java) {
            LocalLibraryBackup.parse(root(books = "[${book.replace("\"readProgress\":0.5", "\"readProgress\":2.0")}]"))
        }
    }

    @Test
    fun unknownAnnotationBookIsRejected() {
        val note = """
            {"id":"n1","bookUri":"content://not-imported","kind":"NOTE",
             "locatorJson":"{}","selectedText":null,"noteText":"Nota",
             "colorArgb":null,"createdAt":2,"updatedAt":2}
        """.trimIndent()
        assertThrows(IOException::class.java) {
            LocalLibraryBackup.parse(root(books = "[$book]", notes = "[$note]"))
        }
    }

    @Test
    fun invalidVoiceSettingsDoNotReachRestore() {
        val settings = """{"content://example/test":{"tts-speed:":100}}"""
        assertThrows(IOException::class.java) {
            LocalLibraryBackup.parse(root(books = "[$book]", settings = settings))
        }
    }

    @Test
    fun versionOneStillReadsWithoutCollections() {
        val archive = LocalLibraryBackup.parse(root(books = "[$book]"))
        assertEquals(1, archive.snapshot.books.size)
        assertTrue(archive.snapshot.collections.isEmpty())
        assertTrue(archive.snapshot.bookCollectionNames.isEmpty())
    }

    @Test
    fun versionTwoRestoresEveryCollectionOfABook() {
        val v2 = """
            {"schema":"lee.pe.local-library","version":2,"books":[{
              "uri":"content://example/test","title":"Mi libro","format":"EPUB",
              "importedAt":1,"lastOpenedAt":2,"epubLocator":null,
              "readProgress":0.5,"pdfPageIndex":0,"isFavorite":true,
              "collectionId":"Novela","collections":["Novela","Perú"]
            }],"annotations":[],"sessions":[],"settings":{},
            "collections":[{"name":"Novela","sortOrder":0},{"name":"Perú","sortOrder":1},{"name":"Vacía","sortOrder":2}]}
        """.trimIndent()
        val archive = LocalLibraryBackup.parse(v2)
        assertEquals(
            listOf("Novela", "Perú"),
            archive.snapshot.bookCollectionNames["content://example/test"],
        )
        assertEquals(
            listOf("Novela", "Perú", "Vacía"),
            archive.snapshot.collections.map { it.name },
        )
    }

    @Test
    fun versionTwoRejectsInvalidCollectionNames() {
        val v2 = """
            {"schema":"lee.pe.local-library","version":2,"books":[{
              "uri":"content://example/test","title":"Mi libro","format":"EPUB",
              "importedAt":1,"lastOpenedAt":2,"epubLocator":null,
              "readProgress":0.5,"pdfPageIndex":0,"isFavorite":true,
              "collectionId":null,"collections":["   "]
            }],"annotations":[],"sessions":[],"settings":{},"collections":[]}
        """.trimIndent()
        assertThrows(IOException::class.java) { LocalLibraryBackup.parse(v2) }
    }

    @Test
    fun futureVersionIsStillRejected() {
        assertThrows(IOException::class.java) {
            LocalLibraryBackup.parse(root().replace("\"version\":1", "\"version\":3"))
        }
    }

    @Test
    fun oversizedAnnotationTextIsShortenedInsteadOfBlockingExport() {
        val longText = "x".repeat(12_001)
        val sanitized = LocalLibraryBackup.sanitizeSnapshot(
            LocalBackupSnapshot(
                books = listOf(BookEntity(uri = "content://example/test", title = "Mi libro", format = "EPUB", importedAt = 1)),
                annotations = listOf(
                    ReadingAnnotationEntity(
                        id = "n1",
                        bookUri = "content://example/test",
                        kind = "NOTE",
                        locatorJson = "{}",
                        noteText = longText,
                        createdAt = 1,
                    ),
                ),
                sessions = emptyList(),
            ),
        )

        assertEquals(1, sanitized.adjustedRecords)
        assertEquals(12_000, sanitized.snapshot.annotations.single().noteText?.length)
        val exportedNote = sanitized.snapshot.annotations.single().noteText
        val json = root(
            books = "[$book]",
            notes = """[{
                "id":"n1","bookUri":"content://example/test","kind":"NOTE","locatorJson":"{}",
                "selectedText":null,"noteText":"$exportedNote","colorArgb":null,"createdAt":1,"updatedAt":1
            }]""",
        )
        assertEquals(12_000, LocalLibraryBackup.parse(json).snapshot.annotations.single().noteText?.length)
    }

    @Test
    fun rejectsImpossibleSessionDay() {
        val session = """{"dayKey":"2026-13-45","bookUri":"content://example/test","durationSeconds":60}"""
        assertThrows(IOException::class.java) {
            LocalLibraryBackup.parse(root(books = "[$book]").replace("\"sessions\":[]", "\"sessions\":[$session]"))
        }
    }

    @Test
    fun acceptsRealSessionDaysIncludingLeapYears() {
        for (day in listOf("2026-11-05", "2024-02-29", "2000-02-29")) {
            assertTrue("Should accept real day: $day", LocalLibraryBackup.isValidBackupDayKey(day))
            val session = """{"dayKey":"$day","bookUri":"content://example/test","durationSeconds":60}"""
            val json = root(books = "[$book]").replace("\"sessions\":[]", "\"sessions\":[$session]")
            val restored = LocalLibraryBackup.parse(json)
            assertEquals(day, restored.snapshot.sessions.single().dayKey)
        }
    }

    @Test
    fun rejectsMalformedOrNonexistentSessionDays() {
        val invalidDays = listOf(
            "dddd-dd-dd",
            "2026-2-05",
            "2026-02-5",
            "2026-02-30",
            "2026-13-01",
            "2025-02-29",
            "2026-00-01",
            "2026-01-00",
            "2026-11-05x",
        )
        for (day in invalidDays) {
            assertFalse("Should reject invalid day: $day", LocalLibraryBackup.isValidBackupDayKey(day))
            val session = """{"dayKey":"$day","bookUri":"content://example/test","durationSeconds":60}"""
            val json = root(books = "[$book]").replace("\"sessions\":[]", "\"sessions\":[$session]")
            assertThrows(IOException::class.java) { LocalLibraryBackup.parse(json) }
        }
    }

    @Test
    fun rejectsPdfPageOutsideSupportedRange() {
        val invalid = book.replace("\"pdfPageIndex\":0", "\"pdfPageIndex\":1000001")
        assertThrows(IOException::class.java) { LocalLibraryBackup.parse(root(books = "[$invalid]")) }
    }

    @Test
    fun archiveReaderStopsAtSixteenMegabytes() {
        val source = object : java.io.InputStream() {
            private var remaining = MAX_ARCHIVE_BYTES + 1
            override fun read(): Int = if (remaining-- > 0) 0 else -1
            override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
                if (remaining <= 0) return -1
                val count = minOf(length, remaining)
                bytes.fill(0, offset, offset + count)
                remaining -= count
                return count
            }
        }
        assertThrows(IOException::class.java) { LocalLibraryBackup.readArchivePayload(source) }
    }

    @Test
    fun truncatedBooksDoNotLeaveOrphanedBackupRecords() {
        val books = List(20_001) { index ->
            BookEntity(uri = "content://books/$index", title = "Libro $index", format = "EPUB", importedAt = 1L)
        }
        val omittedUri = books.last().uri
        val snapshot = LocalBackupSnapshot(
            books = books,
            annotations = listOf(
                ReadingAnnotationEntity(
                    id = "omitted-note", bookUri = omittedUri, kind = "NOTE", locatorJson = "{}",
                    selectedText = null, noteText = "Nota", colorArgb = null, createdAt = 1L, updatedAt = 1L,
                ),
            ),
            sessions = listOf(ReadingSessionEntity("2026-11-05", omittedUri, 30L)),
            bookCollectionNames = mapOf(omittedUri to listOf("Novela")),
        )
        val sanitized = LocalLibraryBackup.sanitizeSnapshot(snapshot)
        assertEquals(20_000, sanitized.snapshot.books.size)
        assertTrue(sanitized.snapshot.annotations.isEmpty())
        assertTrue(sanitized.snapshot.sessions.isEmpty())
        assertTrue(sanitized.snapshot.bookCollectionNames.isEmpty())
        assertTrue(sanitized.adjustedRecords >= 3)
    }
}
