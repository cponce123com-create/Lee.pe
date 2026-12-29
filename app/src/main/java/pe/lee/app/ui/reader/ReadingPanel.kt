@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)
@file:Suppress("MagicNumber")

package pe.lee.app.ui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlin.math.roundToInt
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.EpubPreferencesSerializer
import pe.lee.app.R
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.data.repository.SettingsRepository.Store

@Composable
internal fun ReadingPanel(
    tools: ReadingTools,
    settings: SettingsRepository,
    book: String,
    prefs: EpubPreferences,
    apply: (EpubPreferences) -> Unit,
    close: () -> Unit,
) {
    Dialog(onDismissRequest = close) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.tools_title), style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    ProfileButtons(tools, settings, book, prefs, apply)
                    ToolToggle(R.string.access_reduce_motion, tools, Tool.REDUCE_MOTION)
                    ToolToggle(R.string.tools_simple, tools, Tool.SIMPLE)
                    ToolToggle(R.string.tools_guide, tools, Tool.GUIDE)
                    if (tools.enabled(Tool.GUIDE)) {
                        ToolRange(stringResource(R.string.tools_position), tools, Tool.POSITION, 10)
                        ToolRange(stringResource(R.string.tools_width), tools, Tool.BAND, 1)
                    }
                    ToggleLine(stringResource(R.string.tools_auto), tools.automatic) { tools.automatic = it }
                    if (tools.automatic) {
                        ToolRange(stringResource(R.string.tools_seconds, tools[Tool.PACE]), tools, Tool.PACE, 5)
                        Text(stringResource(R.string.tools_pause))
                    }
                    ToolToggle(R.string.tools_volume, tools, Tool.VOLUME)
                    ToolToggle(R.string.tools_left, tools, Tool.LEFT)
                    ToolRange(stringResource(R.string.tools_warmth), tools, Tool.WARMTH)
                    val minutes = tools[Tool.BREAK] * 5
                    val label = if (minutes == 0) stringResource(R.string.tools_off) else stringResource(R.string.tools_breaks, minutes)
                    ToolRange(label, tools, Tool.BREAK)
                    ExperienceOptions(tools, prefs, apply)
                }
                Button(onClick = close, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.tools_read))
                }
            }
        }
    }
}

@Composable
private fun ProfileButtons(
    tools: ReadingTools,
    settings: SettingsRepository,
    book: String,
    prefs: EpubPreferences,
    apply: (EpubPreferences) -> Unit,
) {
    val key = "reader.profile.before:$book"
    val serializer = remember { EpubPreferencesSerializer() }
    var previous by remember(key) {
        val saved = settings.getString(Store.LIBRARY, key)
        mutableStateOf(saved?.let { runCatching { serializer.deserialize(it) }.getOrNull() })
    }
    val original = previous ?: prefs
    fun save() {
        if (previous == null) {
            val simple = tools[Tool.SIMPLE]
            val guide = tools[Tool.GUIDE]
            settings.apply(Store.LIBRARY) {
                putString(key, serializer.serialize(original))
                putInt("$key:simple", simple)
                putInt("$key:guide", guide)
            }
        }
        previous = original
    }
    Button(
        onClick = {
            save()
            tools.toggle(Tool.SIMPLE, true)
            apply(seniorProfile(prefs))
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { Text(stringResource(R.string.tools_senior)) }
    Button(
        onClick = {
            save()
            tools.toggle(Tool.GUIDE, true)
            apply(dyslexiaProfile(prefs))
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { Text(stringResource(R.string.tools_dyslexia)) }
    TextButton(enabled = previous != null, onClick = {
        tools[Tool.SIMPLE] = settings.getInt(Store.LIBRARY, "$key:simple", 0)
        tools[Tool.GUIDE] = settings.getInt(Store.LIBRARY, "$key:guide", 0)
        previous = null
        apply(original)
        settings.apply(Store.LIBRARY) {
            remove(key)
            remove("$key:simple")
            remove("$key:guide")
        }
    }) { Text(stringResource(R.string.tools_restore)) }
    ContrastOptions(prefs) {
        save()
        apply(it)
    }
    val label = stringResource(R.string.tools_spacing)
    var spacing by remember(prefs.letterSpacing) { mutableIntStateOf(spacingLevel(prefs)) }
    Text(label)
    Slider(
        value = spacing.toFloat(),
        onValueChange = { spacing = it.roundToInt() },
        onValueChangeFinished = {
            save()
            apply(spacedProfile(prefs, spacing))
        },
        valueRange = 0f..SPACING_LEVELS.toFloat(),
        steps = SPACING_LEVELS - 1,
        modifier = Modifier.semantics { contentDescription = label },
    )
}

@Composable
internal fun ToolToggle(label: Int, tools: ReadingTools, tool: Tool) {
    ToggleLine(stringResource(label), tools.enabled(tool)) { tools.toggle(tool, it) }
}

@Composable
internal fun ToggleLine(label: String, checked: Boolean, update: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(checked, role = Role.Switch, onValueChange = update),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
internal fun ToolRange(label: String, tools: ReadingTools, tool: Tool, minimum: Int = 0) {
    var value by remember(tools[tool]) { mutableIntStateOf(tools[tool].coerceAtLeast(minimum)) }
    Text(label)
    Slider(
        value = value.toFloat(),
        onValueChange = { value = it.roundToInt() },
        onValueChangeFinished = { tools[tool] = value },
        valueRange = minimum.toFloat()..tool.maximum.toFloat(),
        steps = tool.maximum - minimum - 1,
        modifier = Modifier.semantics { contentDescription = label },
    )
}
