package pe.lee.app.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle

internal data class LibraryReadingState(val todaySeconds: Long, val dayKeys: List<String>)

/** Refreshes the observed day at midnight and collects only while the screen is active. */
@Composable
internal fun rememberLibraryReadingState(viewModel: LibraryViewModel): LibraryReadingState {
    val days = remember { readingDays() }
    val todayKey by days.collectAsStateWithLifecycle(initialValue = readingDayKey(System.currentTimeMillis()))
    // A fresh Flow instance per recomposition restarted the Room subscription on
    // every keystroke (P-01); remember it for the lifetime of the day.
    val todaySecondsFlow = remember(viewModel, todayKey) { viewModel.observeDurationForDay(todayKey) }
    val readingDayKeysFlow = remember(viewModel) { viewModel.observeReadingDayKeys() }
    val todaySeconds by todaySecondsFlow.collectAsStateWithLifecycle(initialValue = 0L)
    val readingDayKeys by readingDayKeysFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    return LibraryReadingState(todaySeconds, readingDayKeys)
}
