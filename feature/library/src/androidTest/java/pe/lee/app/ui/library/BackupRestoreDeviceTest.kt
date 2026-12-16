package pe.lee.app.ui.library

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room3.Room
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.app.data.local.BackupTargetsChangedException
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.local.CollectionEntity
import pe.lee.app.data.local.LeeDatabase
import pe.lee.app.data.local.LocalBackupSnapshot
import pe.lee.app.data.local.ReadingAnnotationEntity
import pe.lee.app.data.local.ReadingSessionEntity
import pe.lee.app.data.repository.AudioProgressStore
import pe.lee.app.data.repository.LocalBackupRepository
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.data.repository.SettingsRepository.Store

class BackupRestoreDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val key = UUID.randomUUID().toString()
    private val name = "restore-$key.db"
    private val original = BookEntity(uri = "content://old/pdf", title = "Perú", format = "PDF", importedAt = 1)
    private val local = original.copy(id = "local", uri = "content://new/pdf")
    private val audio = BookEntity(uri = "content://audio/one", title = "Audio", format = "Audio", importedAt = 1)
    private val snapshot = LocalBackupSnapshot(
        books = listOf(original.copy(lastOpenedAt = 50, pdfPageIndex = 7, readProgress = 0.7f, isFavorite = true), audio),
        annotations = listOf(ReadingAnnotationEntity("note", original.uri, "UNDERLINE", "{}", selectedText = "texto", createdAt = 1)),
        sessions = listOf(ReadingSessionEntity("2026-12-01", original.uri, 120)),
        collections = listOf(CollectionEntity(name = "Vacía", normalizedName = "vacía")),
        bookCollectionNames = mapOf(original.uri to listOf("Viajes")),
    )

    // Isolate the preference files as well as the database from the rest of the suite.
    private val isolated = object : ContextWrapper(context) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = context.getSharedPreferences("$key-$name", mode)
    }

    private suspend fun withDatabase(block: suspend (LeeDatabase) -> Unit) {
        val db = Room.databaseBuilder<LeeDatabase>(context, name).build()
        try {
            block(db)
        } finally {
            db.close()
        }
    }

    private fun scenario(block: suspend (Uri) -> Unit) = runBlocking {
        val file = File.createTempFile("restore", ".backup", context.cacheDir)
        try {
            block(Uri.fromFile(file))
        } finally {
            file.delete()
            context.deleteDatabase(name)
            Store.entries.forEach { context.deleteSharedPreferences("$key-" + it.fileName) }
        }
    }

    @Test
    fun backupCredentialSurvivesReopeningOnlyInItsOwnFolderUntilDisabled() {
        val alias = "test-backup-$key"
        val credential = BackupCredential(alias)
        val folder = "content://example/tree/one"
        val password = "respaldo de prueba 📖"
        val token = try {
            val wrapped = credential.protect(password, folder)
            assertEquals(password, BackupCredential(alias).unlock(wrapped, folder))
            assertTrue(runCatching { credential.unlock(wrapped, folder + "2") }.isFailure)
            wrapped
        } finally {
            credential.clear()
        }
        assertTrue(runCatching { credential.unlock(token, folder) }.isFailure)
    }

    @Test
    fun annotationTransferKeepsLocalChangesAndDoesNotRestoreOtherData() = scenario { _ ->
        withDatabase { db ->
            db.bookDao().insertAll(listOf(local))
            val repo = LocalBackupRepository(db.localBackupDao())
            val before = repo.snapshot()
            val targets = mapOf(original.uri to pe.lee.app.data.local.BackupTarget(local.id, local.uri))
            val note = snapshot.annotations.single()
            val incoming = snapshot.copy(annotations = listOf(note, note.copy(id = "missing", bookUri = audio.uri)))
            val first = repo.syncAnnotations(incoming, targets)
            assertEquals(1, first.added)
            assertEquals(1, first.unmatched)
            assertEquals(1, repo.syncAnnotations(incoming, targets).unchanged)
            val changed = snapshot.copy(annotations = listOf(note.copy(noteText = "Otra versión")))
            assertEquals(1, repo.syncAnnotations(changed, targets).conflicts)
            assertEquals(before.copy(annotations = listOf(note.copy(bookUri = local.uri))), repo.snapshot())
            val stale = runCatching { repo.syncAnnotations(snapshot, emptyMap()) }
            assertTrue(stale.exceptionOrNull() is BackupTargetsChangedException)
        }
    }

    @Test
    fun encryptedBackupRestoresAfterDatabaseOnlyCommitAndCanBeRepeated() = scenario { uri ->
        val password = "integration-test"
        val settings = SettingsRepository(isolated)
        withDatabase { db ->
            db.bookDao().insertAll(listOf(original, audio))
            db.localBackupDao().merge(snapshot)
            settings.update(Store.LIBRARY) {
                putBoolean("pdf-continuous:" + original.uri, true)
                putFloat("pdf-zoom:" + original.uri, 2.5f)
                putInt("pdf-rotation:" + original.uri, 270)
            }
            settings.update(Store.AUDIO_PROGRESS) { putLong(AudioProgressStore.positionKey(audio.uri), 4500L) }
            val source = LocalBackupRepository(db.localBackupDao())
            assertEquals(0, LocalLibraryBackup.save(isolated, uri, source, password, verify = true))
        }
        context.deleteDatabase(name)
        settings.update(Store.LIBRARY) { clear() }
        settings.update(Store.AUDIO_PROGRESS) { clear() }
        withDatabase { db ->
            db.bookDao().insertAll(listOf(local, audio))
            val repo = LocalBackupRepository(db.localBackupDao())
            val preview = LocalLibraryBackup.preview(isolated, uri, repo, password)
            assertEquals(1, preview.exactMatches)
            assertEquals(1, preview.titleMatches)
            // Simulate process death after the Room commit, before writing preferences.
            val first = repo.merge(preview.archive.snapshot, preview.targets)
            assertEquals(1, first.addedAnnotations)
            assertEquals(1, first.restoredSessionDays)
        }
        withDatabase { db ->
            val repo = LocalBackupRepository(db.localBackupDao())
            val preview = LocalLibraryBackup.preview(isolated, uri, repo, password)
            val before = repo.snapshot()
            repeat(2) {
                val result = LocalLibraryBackup.restore(isolated, preview, repo)
                assertTrue(result.preferencesPersisted)
                assertEquals(0, result.merge.addedAnnotations)
                assertEquals(0, result.merge.restoredSessionDays)
                assertEquals(before, repo.snapshot())
            }
            assertEquals(local.uri, before.annotations.single().bookUri)
            assertEquals(120L, before.sessions.single().durationSeconds)
            assertEquals(listOf("Viajes"), before.bookCollectionNames[local.uri])
            assertTrue(before.collections.any { it.name == "Vacía" })
            assertEquals(7, db.bookDao().findByUri(local.uri)?.pdfPageIndex)
            assertTrue(settings.getBoolean(Store.LIBRARY, "pdf-continuous:" + local.uri))
            assertEquals(2.5f, settings.getFloat(Store.LIBRARY, "pdf-zoom:" + local.uri), 0f)
            assertEquals(270, settings.getInt(Store.LIBRARY, "pdf-rotation:" + local.uri))
            assertEquals(4500L, AudioProgressStore.get(isolated, audio.uri))
        }
    }

    @Test
    fun damagedSettingsAreReportedAndLocalViewWinsOnRestore() = scenario { uri ->
        val settings = SettingsRepository(isolated)
        val store = Store.LIBRARY
        withDatabase { db ->
            db.bookDao().insert(original)
            val repo = LocalBackupRepository(db.localBackupDao())
            settings.update(store) {
                putString("pdf-continuous:" + original.uri, "invalid")
                putFloat("reader-brightness:" + original.uri, Float.NaN)
                putFloat("pdf-zoom:" + original.uri, 2f)
                putInt("pdf-rotation:" + original.uri, 180)
            }
            assertEquals(2, LocalLibraryBackup.save(isolated, uri, repo, "test-backup"))
            val preview = LocalLibraryBackup.preview(isolated, uri, repo, "test-backup")
            settings.update(store) {
                clear()
                putFloat("pdf-zoom:" + original.uri, 1f)
                putInt("pdf-rotation:" + original.uri, 0)
            }
            assertTrue(LocalLibraryBackup.restore(isolated, preview, repo).preferencesPersisted)
            assertEquals(1f, settings.getFloat(store, "pdf-zoom:" + original.uri), 0f)
            assertEquals(0, settings.getInt(store, "pdf-rotation:" + original.uri, -1))
            assertTrue(!settings.contains(store, "pdf-continuous:" + original.uri))
            assertTrue(!settings.contains(store, "reader-brightness:" + original.uri))
        }
    }

    @Test
    fun legacyTypesCannotPreventOpeningTheReader() = scenario {
        val settings = SettingsRepository(isolated)
        val store = Store.LIBRARY
        settings.update(store) {
            putInt("voice", 7)
            putBoolean("page", true)
            putString("continuous", "true")
            putString("position", "120")
            putInt("collections", 42)
            putString("title", "Perú")
        }
        assertEquals("system", settings.getString(store, "voice", "system"))
        assertEquals(3, settings.getInt(store, "page", 3))
        assertEquals(false, settings.getBoolean(store, "continuous", false))
        assertEquals(30L, settings.getLong(store, "position", 30L))
        assertEquals(setOf("A"), settings.getStringSet(store, "collections", setOf("A")))
        assertEquals("Perú", settings.getString(store, "title"))
        assertEquals(7, settings.getInt(store, "voice"))
    }

    @Test
    fun replacementWithSameUriAndTitleInvalidatesPreviewWithoutWriting() = scenario { uri ->
        val payload = LocalLibraryBackup.encode(snapshot, emptyMap<String, Any>(), emptyMap<String, Any>(), 45, "test-backup")
        requireNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(payload) }
        withDatabase { db ->
            val repo = LocalBackupRepository(db.localBackupDao())
            db.bookDao().insert(local)
            val preview = LocalLibraryBackup.preview(isolated, uri, repo, "test-backup")
            db.bookDao().deleteByUri(local.uri)
            db.bookDao().insert(local.copy(id = "replacement"))
            val before = repo.snapshot()
            val error = runCatching { LocalLibraryBackup.restore(isolated, preview, repo) }.exceptionOrNull()
            assertTrue(error is BackupTargetsChangedException)
            assertEquals(before, repo.snapshot())
            assertTrue(SettingsRepository(isolated).all(Store.READING_STATS).isEmpty())
        }
    }

    @Test
    fun lateSessionWriteFailureRollsBackBooksCollectionsAndAnnotations() = scenario {
        withDatabase { db -> db.bookDao().insert(local) }
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { sql ->
            sql.execSQL(
                "CREATE TRIGGER fail_restore BEFORE INSERT ON reading_sessions " +
                    "BEGIN SELECT RAISE(ABORT, 'interrupted restore'); END",
            )
        }
        withDatabase { db ->
            val dao = db.localBackupDao()
            val before = dao.snapshot()
            val error = runCatching { dao.merge(snapshot) }.exceptionOrNull()
            assertTrue(generateSequence(error) { it.cause }.any { it.message.orEmpty().contains("interrupted restore") })
            assertEquals(before, dao.snapshot())
        }
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { it.execSQL("DROP TRIGGER fail_restore") }
        withDatabase { db ->
            val report = db.localBackupDao().merge(snapshot)
            assertEquals(1, report.addedAnnotations)
            assertEquals(1, report.restoredSessionDays)
        }
    }

    @Test
    fun legacyAndLocalShelvesSurviveWhileNewerLocalProgressWins() = scenario {
        withDatabase { db ->
            db.bookDao().insert(local)
            db.bookDao().updateCollection(local.uri, "Local")
            db.bookDao().savePdfProgress(local.uri, 12, 0.9f, 100L)
            val legacy = snapshot.copy(
                books = listOf(snapshot.books.first().copy(collectionId = "Anterior")),
                bookCollectionNames = emptyMap(),
            )
            val dao = db.localBackupDao()
            repeat(2) { dao.merge(legacy) }
            val restored = dao.allBooks().single()
            assertEquals(12, restored.pdfPageIndex)
            assertEquals("Local", restored.collectionId)
            assertEquals(setOf("Local", "Anterior"), dao.linkedCollectionNames(local.id).toSet())
        }
    }
}
