package pe.lee.app

import android.app.Application
import android.net.Uri
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.local.LeeDatabase
import pe.lee.app.data.repository.AnnotationRepository
import pe.lee.app.data.repository.BookRepository
import pe.lee.app.data.repository.LocalBackupRepository
import pe.lee.app.data.repository.ReadingStatsRepository
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.ui.audio.PlaybackCoordinator
import pe.lee.app.ui.library.releaseLibraryCovers
import pe.lee.feature.audiobook.AudiobookHost
import pe.lee.feature.sharecard.data.QuoteCardCacheCleaner

class LeePeApplication :
    Application(),
    AudiobookHost {
    internal val playback = PlaybackCoordinator()
    private val readerProgressScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    internal val readerProgress = ReaderProgressQueue(readerProgressScope)

    fun persistReaderProgress(uri: String, locator: String, progress: Double?, at: Long) {
        readerProgress.submit(uri) {
            try {
                val knownProgress = container.books.findByUri(uri)?.readProgress ?: 0f
                container.books.saveEpubProgress(
                    uri = uri,
                    locator = locator,
                    progress = pe.lee.core.domain.readingProgressOr(progress, knownProgress),
                    at = at,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: android.database.sqlite.SQLiteException) {
                android.util.Log.e("LeePeTts", "Progress save failed (" + error.javaClass.simpleName + ")")
            }
        }
    }

    internal fun persistPdfProgress(uri: String, page: Int, progress: Float, at: Long) {
        readerProgress.submit(uri) {
            try {
                container.books.savePdfProgress(uri, page, progress, at)
                val legacyKey = "pdf-page:$uri"
                if (container.settings.contains(SettingsRepository.Store.LIBRARY, legacyKey)) {
                    container.settings.apply(SettingsRepository.Store.LIBRARY) { remove(legacyKey) }
                }
            } catch (error: android.database.sqlite.SQLiteException) {
                android.util.Log.e("LeePePdf", "Progress save failed (" + error.javaClass.simpleName + ")")
            }
        }
    }

    private val startupScope = CoroutineScope(SupervisorJob())
    val container: AppContainer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { AppContainer(this) }

    override suspend fun addAudiobook(uri: Uri, title: String) = container.books.insertBooks(
        listOf(BookEntity(uri = uri.toString(), title = title, format = "Audio", importedAt = System.currentTimeMillis())),
    )

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) releaseLibraryCovers()
    }

    override fun onCreate() {
        super.onCreate()
        startupScope.launch {
            runStartupCleanupOnIo {
                QuoteCardCacheCleaner.removeExpired(this@LeePeApplication)
            }
        }
    }
}

class AppContainer(context: Application) {
    val database = LeeDatabase.get(context)
    val settings = SettingsRepository(context)
    val books = BookRepository(database.bookDao()) { id, at ->
        val key = "finished.$id"
        val store = SettingsRepository.Store.LIBRARY
        if (!settings.contains(store, key)) {
            val day = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
            settings.apply(store) {
                putString(key, day.toString())
                putString("celebrate", id)
            }
        }
    }
    val annotations = AnnotationRepository(database.readingAnnotationDao())
    val readingStats = ReadingStatsRepository(database.readingSessionDao())
    val backup = LocalBackupRepository(database.localBackupDao())
    val viewModelFactory by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { AppViewModelFactory(this) }
}
