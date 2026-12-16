@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)
@file:Suppress("MagicNumber")

package pe.lee.app.ui.reader

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.Color
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.Theme
import pe.lee.app.R

private val sounds = listOf(R.string.tools_mute, R.string.tools_thin, R.string.tools_regular, R.string.tools_thick)
private val rooms = listOf(R.string.tools_mute, R.string.tools_rain, R.string.tools_cafe, R.string.tools_fire, R.string.tools_library)
private val papers = listOf(
    R.string.tools_plain,
    R.string.tools_aged,
    R.string.tools_recycled,
    R.string.tools_parchment,
    R.string.tools_ivory,
)
private val shades = listOf(null, 0xFFE8D3AE, 0xFFE1DECF, 0xFFF3DFB4, 0xFFFFF9E6).map { it?.toInt()?.let { value -> Color(value) } }

internal fun paperIndex(prefs: EpubPreferences) = shades.indexOf(prefs.backgroundColor).coerceAtLeast(0)

internal fun paperProfile(prefs: EpubPreferences, index: Int) = prefs.copy(
    theme = Theme.LIGHT,
    backgroundColor = shades.getOrNull(index),
    textColor = if (index == 0) null else Color(0xFF221D18.toInt()),
    publisherStyles = false,
)

internal fun spreadProfile(prefs: EpubPreferences, enabled: Boolean, landscape: Boolean): EpubPreferences = when {
    !enabled || prefs.scroll == true -> prefs
    landscape -> prefs.copy(columnCount = ColumnCount.TWO)
    else -> prefs.copy(columnCount = ColumnCount.ONE)
}

@Composable
internal fun ExperienceOptions(tools: ReadingTools, prefs: EpubPreferences, apply: (EpubPreferences) -> Unit) {
    CycleOption(R.string.tools_sound, sounds, tools[Tool.RUSTLE]) { tools[Tool.RUSTLE] = it }
    CycleOption(R.string.tools_room, rooms, tools[Tool.AMBIENCE]) { tools[Tool.AMBIENCE] = it }
    if (tools[Tool.RUSTLE] != 0 || tools[Tool.AMBIENCE] != 0) {
        ToolRange(stringResource(R.string.tools_level), tools, Tool.LEVEL)
    }
    CycleOption(R.string.tools_paper, papers, paperIndex(prefs)) { apply(paperProfile(prefs, it)) }
    ToggleLine(stringResource(R.string.tools_spread), tools.enabled(Tool.SPREAD)) { enabled ->
        tools.toggle(Tool.SPREAD, enabled)
        apply(prefs.copy(scroll = if (enabled) false else prefs.scroll, columnCount = ColumnCount.ONE))
    }
    ToolToggle(R.string.tools_estimate, tools, Tool.ESTIMATE)
    ToolToggle(R.string.tools_edges, tools, Tool.EDGES)
    ToolToggle(R.string.tools_immersive, tools, Tool.IMMERSIVE)
}

@Composable
private fun CycleOption(label: Int, options: List<Int>, index: Int, change: (Int) -> Unit) {
    Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
    TextButton(modifier = Modifier.fillMaxWidth(), onClick = { change((index + 1) % options.size) }) {
        Text(stringResource(options[index]) + "  ›")
    }
}
