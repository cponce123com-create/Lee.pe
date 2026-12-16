@file:Suppress("MagicNumber")
@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package pe.lee.app.ui.reader

import android.graphics.Rect
import android.view.View
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import pe.lee.app.R

internal fun readingStep(height: Int, seconds: Int): Float = height.coerceAtLeast(0) * .032f / seconds.coerceIn(5, 120)

internal fun audibleRoom(room: Int, level: Int): Boolean = room > 0 && level > 0

internal fun volumeAllowed(enabled: Boolean, reading: Boolean, audio: Boolean): Boolean = enabled && reading && !audio

@Composable
internal fun ReadingAssist(
    activity: ReaderActivity,
    session: EpubReaderSessionState,
    tools: ReadingTools,
    viewport: View?,
    turn: (Boolean) -> Boolean,
) {
    val reading = readingAvailable(session, tools)
    val talking = session.ttsIsPlaying.value
    val currentTurn = rememberUpdatedState(turn)
    val ambience = audibleRoom(tools[Tool.AMBIENCE], tools[Tool.LEVEL])
    val useKeys = volumeAllowed(tools.enabled(Tool.VOLUME), reading, talking || ambience)
    DisposableEffect(activity, useKeys) {
        if (useKeys) activity.volumeTurn = { currentTurn.value(it) }
        onDispose { activity.volumeTurn = null }
    }
    val active = tools.automatic && reading && !talking
    val seconds = tools[Tool.PACE].coerceAtLeast(5)
    val scroll = session.epubPreferences.value.scroll == true
    LaunchedEffect(active, viewport, seconds, scroll) {
        if (active && viewport != null) {
            activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (isActive) {
                    if (scroll) scrollScreen(viewport, seconds) else delay(seconds * 1000L)
                    if (!currentTurn.value(true)) {
                        tools.automatic = false
                        break
                    }
                    if (scroll) delay(800L)
                }
            }
        }
    }
    BreakReminder(activity, tools[Tool.BREAK], !session.loading.value)
}

private suspend fun scrollScreen(viewport: View, seconds: Int) {
    val rect = Rect()
    var remainder = 0f
    while (viewport.getGlobalVisibleRect(rect)) {
        val page = viewport.visiblePage(rect.centerX(), rect.centerY())?.takeIf { it.canScrollVertically(1) } ?: break
        remainder += readingStep(page.height, seconds)
        page.scrollBy(0, remainder.toInt())
        remainder -= remainder.toInt()
        delay(32L)
    }
    delay(1000L)
}

@Composable
private fun BreakReminder(activity: ReaderActivity, interval: Int, ready: Boolean) {
    LaunchedEffect(interval, ready) {
        if (interval > 0 && ready) {
            activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (isActive) {
                    delay(interval * 300_000L)
                    Toast.makeText(activity, R.string.tools_rest, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

@Composable
internal fun ReadingGuide(tools: ReadingTools) {
    Canvas(Modifier.fillMaxSize()) {
        val warmth = tools[Tool.WARMTH]
        if (warmth > 0) drawRect(Color(0xFFFF9120).copy(alpha = warmth * .035f))
        if (tools.enabled(Tool.GUIDE)) {
            val center = size.height * tools[Tool.POSITION].coerceAtLeast(10) / 100f
            val half = (10 + 7 * tools[Tool.BAND]).toFloat() * density
            val bottom = (center + half).coerceAtMost(size.height)
            val shade = Color.Black.copy(alpha = .48f)
            drawRect(shade, size = Size(size.width, (center - half).coerceAtLeast(0f)))
            drawRect(shade, Offset(0f, bottom), Size(size.width, size.height - bottom))
        }
    }
}

private fun readingAvailable(session: EpubReaderSessionState, tools: ReadingTools): Boolean {
    val busy = session.loading.value || session.selectingText.value
    return !busy && !session.chromeVisible.value && !tools.open
}
