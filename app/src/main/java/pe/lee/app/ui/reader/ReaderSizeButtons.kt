@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package pe.lee.app.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import org.readium.r2.navigator.epub.EpubPreferences
import pe.lee.app.R

@Composable
internal fun ReaderSizeButtons(preferences: EpubPreferences, apply: (EpubPreferences) -> Unit) {
    val size = (preferences.fontSize ?: 1.0).toFloat().coerceIn(MIN_READER_SIZE, MAX_READER_SIZE)
    fun change(next: Float) {
        apply(preferences.copy(fontSize = next.toDouble(), publisherStyles = false))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        SizeAction("A−", stringResource(R.string.reader_smaller), size > MIN_READER_SIZE) {
            change(adjustedTextSize(size, false))
        }
        val large = size >= LARGE_READER_SIZE
        val label = stringResource(if (large) R.string.reader_default_size else R.string.reader_large_size)
        val current = stringResource(R.string.reader_font_size, (size * 100).roundToInt())
        SizeAction(if (large) "100%" else "150%", "$current. $label", true) {
            change(if (large) 1f else LARGE_READER_SIZE)
        }
        SizeAction("A+", stringResource(R.string.reader_larger), size < MAX_READER_SIZE) {
            change(adjustedTextSize(size, true))
        }
    }
}

@Composable
private fun SizeAction(text: String, label: String, enabled: Boolean, click: () -> Unit) {
    TextButton(
        onClick = click,
        enabled = enabled,
        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).semantics { contentDescription = label },
    ) {
        Text(text, color = if (enabled) Color.White else Color.Gray, fontSize = 18.sp)
    }
}
