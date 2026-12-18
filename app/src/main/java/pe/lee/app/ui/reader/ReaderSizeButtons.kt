@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package pe.lee.app.ui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import org.readium.r2.navigator.epub.EpubPreferences
import pe.lee.app.R

@Composable
internal fun ReaderSizeButtons(preferences: EpubPreferences, apply: (EpubPreferences) -> Unit, ink: Color = Color.White) {
    val saved = (preferences.fontSize ?: 1.0).toFloat().coerceIn(MIN_READER_SIZE, MAX_READER_SIZE)
    var size by remember(saved) { mutableFloatStateOf(saved) }
    fun change(next: Float) {
        size = next
        apply(preferences.copy(fontSize = (next * 100).roundToInt() / 100.0, publisherStyles = false))
    }
    val current = stringResource(R.string.reader_font_size, (size * 100).roundToInt())
    val scaleLabel = stringResource(R.string.access_text_scale)
    val large = size >= LARGE_READER_SIZE
    val label = stringResource(if (large) R.string.reader_default_size else R.string.reader_large_size)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(current, modifier = Modifier.weight(1f), color = ink)
            TextButton(onClick = { change(if (large) 1f else LARGE_READER_SIZE) }) {
                Text(label, color = ink)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SizeAction("A−", stringResource(R.string.reader_smaller), size > MIN_READER_SIZE, ink) {
                change(adjustedTextSize(size, false))
            }
            Slider(
                value = size,
                onValueChange = { size = it },
                onValueChangeFinished = { change(size) },
                valueRange = MIN_READER_SIZE..MAX_READER_SIZE,
                modifier = Modifier.weight(1f).semantics {
                    contentDescription = scaleLabel
                    stateDescription = current
                },
            )
            SizeAction("A+", stringResource(R.string.reader_larger), size < MAX_READER_SIZE, ink) {
                change(adjustedTextSize(size, true))
            }
        }
    }
}

@Composable
private fun SizeAction(text: String, label: String, enabled: Boolean, ink: Color, click: () -> Unit) {
    TextButton(
        onClick = click,
        enabled = enabled,
        modifier = Modifier.sizeIn(minWidth = 56.dp, minHeight = 56.dp).semantics { contentDescription = label },
    ) {
        Text(text, color = if (enabled) ink else ink.copy(alpha = .5f), fontSize = 18.sp)
    }
}
