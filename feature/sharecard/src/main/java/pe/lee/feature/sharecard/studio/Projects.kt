@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.content.Context
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.json.JSONArray

internal fun Sequence.serialize(): String {
    val data = JSONArray()
    with(design) {
        listOf(quote, author, book, highlight, style, photo, face, shape, ink, brand, position, x, y, size, shade, shadow)
            .forEach { data.put(it) }
        data.put(centered).put(tint).put(signature)
    }
    data.put(output.name).put(width).put(duration).put(effect).put(JSONArray(backgrounds))
    return data.put(sound.bed).put(sound.voice).put(sound.volume.toDouble()).toString()
}

internal fun restore(data: String): Sequence {
    val row = JSONArray(data)
    fun number(i: Int) = row.getDouble(i).toFloat()
    val design = Design(
        row.getString(0), row.getString(1), row.getString(2), row.getString(3), row.getInt(4),
        row.getString(5), row.getInt(6), row.getInt(7), row.getInt(8), row.getInt(9), row.getInt(10),
        number(11), number(12), number(13), number(14), row.getBoolean(15), row.getBoolean(16), row.getInt(17), row.getString(18),
    )
    val ids = row.getJSONArray(23)
    return Sequence(
        design,
        Output.valueOf(row.getString(19)),
        row.getInt(20),
        row.getInt(21),
        row.getInt(22),
        List(ids.length()) { ids.getInt(it) },
        Sound(row.getInt(24), row.getBoolean(25), number(26)),
    )
}

internal fun record(context: Context, plan: Sequence, name: String) {
    val prefs = context.getSharedPreferences("studio_projects", Context.MODE_PRIVATE)
    val ids = prefs.all.keys.sortedDescending()
    val key = "${System.currentTimeMillis()} · $name"
    val edit = prefs.edit().putString(key, plan.serialize())
    ids.drop(29).forEach { edit.remove(it) }
    edit.apply()
}

@Composable
internal fun Projects(plan: Sequence, load: (Sequence) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("studio_projects", Context.MODE_PRIVATE) }
    var name by remember { mutableStateOf("") }
    var list by remember { mutableStateOf(emptyList<String>()) }
    var expanded by remember { mutableStateOf(false) }
    TextButton(onClick = {
        expanded = !expanded
        list = prefs.all.keys.sortedDescending()
    }) { Text(words("Proyectos e historial · últimos 30", "Projects and history · last 30")) }
    if (!expanded) return
    Field(words("Nombre del proyecto", "Project name"), name) { name = it.take(48) }
    TextButton(enabled = name.isNotBlank(), onClick = {
        record(context, plan, name)
        list = prefs.all.keys.sortedDescending()
    }) { Text(words("Guardar proyecto", "Save project")) }
    for (key in list) {
        val saved = remember(key) { runCatching { restore(prefs.getString(key, "").orEmpty()) }.getOrNull() }
        Text(key.substringAfter(" · ") + " — " + saved?.design?.quote.orEmpty().take(40))
        LazyRow {
            item {
                TextButton(onClick = { saved?.let(load) }) { Text(words("Abrir", "Open")) }
            }
            item {
                TextButton(onClick = {
                    saved?.design?.let { style ->
                        val card = plan.design
                        load(plan.copy(design = style.copy(quote = card.quote, author = card.author, book = card.book)))
                    }
                }) { Text(words("Usar estilo", "Apply style")) }
            }
            item {
                TextButton(onClick = {
                    prefs.edit().remove(key).apply()
                    list = list - key
                }) { Text(words("Eliminar", "Delete")) }
            }
        }
    }
}
