@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)
@file:Suppress("MagicNumber")

package pe.lee.app.ui.reader

import android.os.SystemClock
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.delay
import pe.lee.app.R

@Composable
internal fun BookSurface(paper: Int, edges: Boolean, progress: Float, rtl: Boolean) {
    if (!edges && paper == 0) return
    Canvas(Modifier.fillMaxSize()) {
        if (paper != 0) grain(paper)
        if (edges) {
            gutter(rtl)
            val read = (progress.coerceIn(0f, 1f) * 6).roundToInt()
            val left = if (rtl) 6 - read else read
            repeat(left) { edge(it * density, 1f) }
            repeat(6 - left) { edge(size.width - it * density, -1f) }
        }
    }
}

private fun DrawScope.gutter(rtl: Boolean) {
    val spine = if (rtl) size.width else 0f
    val span = minOf(22f * density, size.width * .08f) * if (rtl) -1 else 1
    if (span == 0f) return
    val shades = listOf(Color(0x30000000), Color(0x0D000000), Color.Transparent)
    drawRect(Brush.horizontalGradient(shades, startX = spine, endX = spine + span))
}

private fun DrawScope.edge(x: Float, side: Float) {
    val mark = x + side * density / 2
    drawLine(Color(0x99826E56), Offset(mark, 0f), Offset(mark, size.height), density * .65f)
}

private fun DrawScope.grain(paper: Int) {
    val random = Random(paper)
    val count = when (paper) {
        1 -> 480
        2 -> 800
        3 -> 300
        else -> 120
    }
    repeat(count) {
        val start = Offset(random.nextFloat() * size.width, random.nextFloat() * size.height)
        val end = start + Offset(density * paper, density * random.nextFloat())
        drawLine(Color(0x10664422), start, end, density * .6f)
    }
}

@Composable
internal fun RemainingTime(activity: ReaderActivity, session: EpubReaderSessionState, modifier: Modifier) {
    val pace = remember(session) { ReadingPace() }
    var minutes by remember(session) { mutableStateOf<Int?>(null) }
    val navigator = session.navigator.value
    val paused = session.loading.value || session.ttsIsPlaying.value || session.chromeVisible.value
    LaunchedEffect(navigator, paused) {
        if (!paused && navigator != null) {
            activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                pace.pause()
                navigator.currentLocator.collect { locator ->
                    locator.locations.totalProgression?.let { minutes = pace.record(it, SystemClock.elapsedRealtime()) }
                }
            }
        }
    }
    if (!paused) {
        Surface(
            modifier = modifier.statusBarsPadding().padding(top = 12.dp),
            color = Color(0xDA0A1423),
            shape = RoundedCornerShape(12.dp),
        ) {
            val label = minutes?.let { stringResource(R.string.tools_remaining, it) } ?: stringResource(R.string.tools_learning)
            Text(label, Modifier.padding(6.dp), color = Color.White)
        }
    }
}

@Composable
internal fun HideIdleChrome(enabled: Boolean, hide: () -> Unit) {
    val activity = LocalActivity.current as? ReaderActivity
    LaunchedEffect(enabled, activity) {
        if (enabled && activity != null) {
            val opened = SystemClock.elapsedRealtime()
            do {
                delay(1000L)
            } while (SystemClock.elapsedRealtime() - maxOf(opened, activity.lastInteraction) < 8000L)
            hide()
        }
    }
}
