package pe.lee.app.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import pe.lee.feature.library.R

private const val MINUTE_MS = 60_000L
private val rates = listOf(120, 180, 240, 300, 360)

internal fun focusWords(blocks: List<String>) = blocks.joinToString("").split(Regex("""\s+""")).filter(String::isNotBlank)

@Composable
internal fun FocusReader(blocks: List<String>, close: () -> Unit) {
    val words = remember(blocks) { focusWords(blocks) }
    if (words.isEmpty()) return
    var index by remember { mutableIntStateOf(0) }
    var speed by remember { mutableIntStateOf(1) }
    var playing by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = close) {
        val active = LocalWindowInfo.current.isWindowFocused
        LaunchedEffect(playing, speed, active) {
            if (playing && active) {
                while (index < words.lastIndex) {
                    delay(MINUTE_MS / rates[speed])
                    index++
                }
                playing = false
            }
        }
        Surface {
            Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                TextButton(onClick = close) { Text(stringResource(R.string.action_close)) }
                Text("${index + 1} / ${words.size}")
                Text(words[index], fontSize = 28.sp, lineHeight = 36.sp)
                Slider(
                    value = index.toFloat(),
                    valueRange = 0f..words.lastIndex.coerceAtLeast(1).toFloat(),
                    onValueChange = {
                        playing = false
                        index = it.toInt().coerceAtMost(words.lastIndex)
                    },
                )
                Row {
                    TextButton(onClick = {
                        if (index == words.lastIndex) index = 0
                        playing = !playing
                    }) { Text(stringResource(if (playing) R.string.focus_pause else R.string.focus_play)) }
                    TextButton(onClick = { speed = (speed + 1) % rates.size }) {
                        Text(stringResource(R.string.focus_rate, rates[speed]))
                    }
                }
            }
        }
    }
}
