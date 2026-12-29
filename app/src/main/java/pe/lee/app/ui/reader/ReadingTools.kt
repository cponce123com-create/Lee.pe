package pe.lee.app.ui.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.data.repository.SettingsRepository.Store

internal enum class Tool(val maximum: Int = 1, val initial: Int = 0) {
    SIMPLE,
    REDUCE_MOTION,
    GUIDE,
    POSITION(90, 50),
    BAND(5, 2),
    PACE(120, 30),
    VOLUME,
    LEFT,
    WARMTH(5),
    BREAK(12),
    RUSTLE(3),
    AMBIENCE(4),
    LEVEL(10, 3),
    SPREAD,
    ESTIMATE,
    EDGES,
    IMMERSIVE,
}

internal class ReadingTools(private val settings: SettingsRepository, private val book: String? = null) {
    private val values = mutableStateMapOf<Tool, Int>()
    var open by mutableStateOf(false)
    var automatic by mutableStateOf(false)

    private fun key(tool: Tool): String {
        val base = "reader.tools.${tool.name}"
        return if (book != null && (tool == Tool.SIMPLE || tool == Tool.GUIDE)) "$base:$book" else base
    }

    init {
        for (tool in Tool.entries) {
            val legacy = settings.getInt(Store.LIBRARY, "reader.tools.${tool.name}", tool.initial)
            values[tool] = settings.getInt(Store.LIBRARY, key(tool), legacy).coerceIn(0, tool.maximum)
        }
    }

    operator fun get(tool: Tool): Int = values.getValue(tool)

    operator fun set(tool: Tool, value: Int) {
        val bounded = value.coerceIn(0, tool.maximum)
        values[tool] = bounded
        settings.apply(Store.LIBRARY) { putInt(key(tool), bounded) }
    }

    fun enabled(tool: Tool) = get(tool) == 1

    fun toggle(tool: Tool, enabled: Boolean) {
        this[tool] = if (enabled) 1 else 0
    }
}
