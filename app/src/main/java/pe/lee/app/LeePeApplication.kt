package pe.lee.app

import android.app.Application
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pe.lee.app.data.local.LeeDatabase
import pe.lee.app.data.repository.AnnotationRepository
import pe.lee.app.data.repository.BookRepository
import pe.lee.app.data.repository.LocalBackupRepository
import pe.lee.app.data.repository.ReadingStatsRepository
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.feature.sharecard.data.QuoteCardCacheCleaner

class LeePeApplication : Application() {
    private val readerProgressScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val readerProgressMutex = Mutex()

    fun persistReaderProgress(uri: String, locator: String, progress: Double?, at: Long) {
        readerProgressScope.launch {
            try {
                readerProgressMutex.withLock {
                    val knownProgress = container.books.findByUri(uri)?.readProgress ?: 0f
                    container.books.saveEpubProgress(
                        uri = uri,
                        locator = locator,
                        progress = pe.lee.core.domain.readingProgressOr(progress, knownProgress),
                        at = at,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: android.database.sqlite.SQLiteException) {
                android.util.Log.e("LeePeTts", "Progress save failed", error)
            }
        }
    }

    internal fun persistPdfProgress(uri: String, page: Int, progress: Float, at: Long) {
        readerProgressScope.launch {
            try {
                readerProgressMutex.withLock {
                    container.books.savePdfProgress(uri, page, progress, at)
                    val legacyKey = "pdf-page:$uri"
                    if (container.settings.contains(SettingsRepository.Store.LIBRARY, legacyKey)) {
                        container.settings.apply(SettingsRepository.Store.LIBRARY) { remove(legacyKey) }
                    }
                }
            } catch (error: android.database.sqlite.SQLiteException) {
                android.util.Log.e("LeePePdf", "Progress save failed", error)
            }
        }
    }

    private val startupScope = CoroutineScope(SupervisorJob())
    val container: AppContainer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { AppContainer(this) }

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
    val books = BookRepository(database.bookDao())
    val annotations = AnnotationRepository(database.readingAnnotationDao())
    val readingStats = ReadingStatsRepository(database.readingSessionDao())
    val backup = LocalBackupRepository(database.localBackupDao())
    val viewModelFactory by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { AppViewModelFactory(this) }
}
