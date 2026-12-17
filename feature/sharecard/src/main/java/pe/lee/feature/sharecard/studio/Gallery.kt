@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun preset(d: Design, id: Int): Design {
    val bright = id in listOf(3, 4, 5, 8, 9, 10, 11, 12, 13, 14, 25, 26, 29, 30, 31, 32, 33, 36, 37, 49, 51, 53, 55, 57, 61, 62, 64, 66)
    val face = listOf(0, 2, 0, 0, 2, 0, 1, 4)[id % 8]
    val tone = if (bright) 1 else 0
    val shade = if (id < 8 && d.count < 90) .21f else .51f
    val y = if (id < 8) .23f else .5f
    return d.copy(style = id, photo = "", face = face, ink = tone, shade = shade, y = y, centered = id % 2 == 1)
}

internal val groups = listOf(
    listOf(0, 43, 39), listOf(5, 51, 28), listOf(7, 47), listOf(2, 17, 34),
    listOf(3, 16, 18), listOf(11, 23, 25), listOf(0, 10, 24), listOf(19, 20, 21, 22),
    listOf(16, 5, 48), listOf(0, 15, 43), listOf(2, 37), listOf(5, 41),
    listOf(3, 31, 58), listOf(1, 24, 56), listOf(7, 33), listOf(23, 54),
    listOf(5, 45), listOf(27, 59), listOf(36, 53), listOf(4, 35, 57),
    listOf(14, 52), listOf(6, 46), listOf(6, 42, 44), listOf(40, 41, 59),
)

@Composable
private fun categories(): List<String> = words(
    "Filosofía|Amor|Desamor|Melancolía|Soledad|Clásicos|Estoicismo|Naturaleza|Universo|Renacimiento|Óleo|Surrealismo|" +
        "Minimalismo|Academia|Urbano|Misterio|Fantasía|Ciencia ficción|Espiritualidad|Motivación|" +
        "Psicología|Perú|Latinoamérica|Abstracto",
    "Philosophy|Love|Heartbreak|Melancholy|Solitude|Classics|Stoicism|Nature|Universe|Renaissance|Oil|Surrealism|" +
        "Minimal|Academia|Urban|Mystery|Fantasy|Sci-fi|Spirituality|Motivation|Psychology|Peru|Latin America|Abstract",
).split('|')

@Composable
internal fun Gallery(d: Design, bank: Bank, change: (Design) -> Unit, update: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("studio_bank", Context.MODE_PRIVATE) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("stars", emptySet()).orEmpty()) }
    var recent by remember { mutableStateOf(prefs.getString("last", "").orEmpty().split(',').mapNotNull(String::toIntOrNull)) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(0) }
    val labels = words("Todo|Favoritos|Recientes", "All|Favorites|Recent").split('|') + categories()
    val choices = labels.indices.filter { labels[it].contains(query, true) }
    Field(words("Buscar ambiente", "Find a mood"), query) {
        query = it
        category = labels.indexOfFirst { label -> label.contains(it, true) }.coerceAtLeast(0)
    }
    if (choices.isEmpty()) return
    Options(choices.joinToString("|") { labels[it] }, choices.indexOf(category)) { category = choices[it] }
    val index = category - 3
    Text(words("Fondos disponibles", "Available backgrounds") + " · ${bank.ids.size}/548")
    if (index >= 0 && index !in bank.packs) {
        CollectionButton(listOf(index), labels[category], update)
    }
    if (category == 0 && bank.packs.size < COLLECTIONS) {
        val missing = (0 until COLLECTIONS).filterNot { it in bank.packs }
        CollectionButton(missing, words("Todos · hasta 13 MB", "All · up to 13 MB"), update)
        Text(words("Elige una categoría para descargar 20 fondos", "Pick a category to download 20 backgrounds"))
    }
    val ids = when (category) {
        0 -> bank.gallery
        1 -> favorites.mapNotNull(String::toIntOrNull).filter { it in bank.ids }
        2 -> recent.filter { it in bank.ids }
        else -> bank.category(category - 3)
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(ids.size, key = { ids[it] }) { i ->
            val id = ids[i]
            Thumb(id) {
                recent = (listOf(id) + (recent - id)).take(12)
                prefs.edit().putString("last", recent.joinToString(",")).apply()
                change(preset(d, id))
            }
        }
    }
    LazyRow {
        item {
            val key = d.style.toString()
            TextButton(onClick = {
                favorites = if (key in favorites) favorites - key else favorites + key
                prefs.edit().putStringSet("stars", favorites).apply()
            }) { Text(if (key in favorites) "★" else "☆") }
        }
        item { PersonalPhoto(d, change) }
        if (!bank.peru) item { DownloadPack(update) }
    }
}

@Composable
internal fun Thumb(id: Int, select: () -> Unit) {
    val context = LocalContext.current
    val image by produceState<Bitmap?>(null, id) {
        value = withContext(Dispatchers.IO) {
            val bitmap = Bitmap.createBitmap(162, 216, Bitmap.Config.ARGB_8888)
            val design = Design("", "", "", style = id, brand = 3, shade = 0f, shape = 1)
            runCatching { Poster(context).draw(bitmap, design) }
            bitmap
        }
    }
    val box = Modifier.size(72.dp, 96.dp).clickable(onClick = select)
    image?.let { Image(it.asImageBitmap(), "${id + 1}", box) } ?: Text("…", box)
}

@Composable
private fun PersonalPhoto(d: Design, change: (Design) -> Unit) {
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            change(d.copy(photo = uri.toString(), shade = .55f, ink = 0))
        }
    }
    TextButton(onClick = { pick.launch(arrayOf("image/*")) }) { Text(words("Mi foto", "My photo")) }
}
