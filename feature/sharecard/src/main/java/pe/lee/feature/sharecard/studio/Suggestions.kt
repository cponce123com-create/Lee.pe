@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun related(quote: String): List<Int> {
    val words = quote.lowercase().split(Regex("[^\\p{L}]+")).toSet()
    val rules = listOf(
        listOf("vida", "tiempo", "muerte", "verdad") to listOf(0, 3, 43),
        listOf("amor", "corazón", "beso", "amar") to listOf(5, 51, 28),
        listOf("mar", "agua", "cielo", "viento") to listOf(2, 19, 37),
        listOf("luna", "noche", "oscuridad", "soledad") to listOf(7, 16, 48),
        listOf("perú", "andes", "tierra", "camino") to listOf(6, 46, 20),
        listOf("libro", "leer", "lluvia", "café") to listOf(1, 24, 25),
    )
    return rules.filter { (keys, _) -> keys.any { it in words } }.flatMap { it.second }.distinct()
}

@Composable
internal fun Suggestions(d: Design, bank: Bank, change: (Design) -> Unit) {
    var ideas by remember(d.quote, bank) { mutableStateOf(bank.recommend(d.quote)) }
    LazyRow {
        item {
            TextButton(onClick = {
                ideas = (bank.recommend(d.quote).shuffled().take(2) + bank.ids.shuffled()).distinct().take(6)
            }) { Text(words("Sorpréndeme", "Surprise me")) }
        }
        item { CoverTone(d, change) }
        item {
            TextButton(onClick = { change(d.copy(size = .85f, shade = .65f, shadow = false, x = .5f, y = .5f)) }) {
                Text(words("Mejorar contraste", "Improve contrast"))
            }
        }
    }
    if (d.shade < .4f) Text(words("Comprueba el contraste sobre la imagen", "Check contrast on this image"))
    LazyRow { items(ideas.size) { i -> Thumb(ideas[i]) { change(preset(d, ideas[i])) } } }
}

@Composable
private fun CoverTone(d: Design, change: (Design) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val tone = withContext(Dispatchers.IO) { runCatching { averageColor(context, uri) }.getOrNull() }
                failed = tone == null
                if (tone != null) change(d.copy(tint = tone, ink = 0, shade = .52f))
            }
        }
    }
    TextButton(onClick = { picker.launch(arrayOf("image/*")) }) {
        Text(words("Color de portada", "Cover tint") + if (failed) " ⚠" else "")
    }
}

private fun averageColor(context: Context, uri: Uri): Int {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    fun decode() = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    decode()
    require(opts.outWidth in 1..50000 && opts.outHeight in 1..50000)
    opts.inJustDecodeBounds = false
    while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > 64) opts.inSampleSize *= 2
    val small = Bitmap.createScaledBitmap(checkNotNull(decode()), 8, 8, true)
    val colors = IntArray(64)
    small.getPixels(colors, 0, 8, 0, 0, 8, 8)
    fun channel(shift: Int) = colors.sumOf { it shr shift and 255 } / colors.size
    return Color.argb(155, channel(16), channel(8), channel(0))
}
