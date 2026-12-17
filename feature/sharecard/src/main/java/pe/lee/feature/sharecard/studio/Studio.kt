@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pe.lee.feature.sharecard.domain.model.QuoteCard

@Composable
internal fun words(es: String, en: String) = if (LocalConfiguration.current.locales[0].language == "en") en else es

@Composable
internal fun Studio(card: QuoteCard, initialStyle: Int? = null, close: () -> Unit) {
    BackHandler(onBack = close)
    val context = LocalContext.current
    var bank by remember { mutableStateOf(offlineBank(context)) }
    val changes = remember { Changes(card) }
    var d by remember {
        val selected = initialStyle?.takeIf { it in bank.ids }
        mutableStateOf(if (selected == null) changes.current else changes.add(preset(changes.original, selected)))
    }
    val change: (Design) -> Unit = { d = changes.add(it) }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item { TextButton(onClick = close) { Text("‹ Lee.pe Studio") } }
                item { TextButton(onClick = { d = changes.move(-1) }) { Text(words("Deshacer", "Undo")) } }
                item { TextButton(onClick = { d = changes.move(1) }) { Text(words("Rehacer", "Redo")) } }
                item { TextButton(onClick = { change(changes.original) }) { Text(words("Restaurar", "Reset")) } }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Proof(d, bank, change) }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Gallery(d, bank, change) { bank = offlineBank(context) }
                Suggestions(d, bank, change)
                Typography(d, change)
                SavePoster(d, bank, change)
            }
        }
    }
}

@Composable
private fun Proof(d: Design, bank: Bank, change: (Design) -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(d)
    var proof by remember { mutableStateOf<Pair<Bitmap, Boolean>?>(null) }
    LaunchedEffect(d, bank) {
        proof = withContext(Dispatchers.Default) {
            val bitmap = Bitmap.createBitmap(540, (540 / d.ratio).toInt(), Bitmap.Config.ARGB_8888)
            bitmap to runCatching { Poster(context).draw(bitmap, d) }.getOrDefault(false)
        }
    }
    proof?.let { (image, fits) ->
        Image(
            image.asImageBitmap(),
            d.quote,
            Modifier.aspectRatio(d.ratio).pointerInput(Unit) {
                detectDragGestures { event, movement ->
                    event.consume()
                    val x = (latest.x + movement.x / size.width * 6).coerceIn(0f, 1f)
                    val y = (latest.y + movement.y / size.height * 2).coerceIn(0f, 1f)
                    change(latest.copy(x = x, y = y))
                }
            },
        )
        if (!fits) Surface { Text(words("Divide la cita o acorta los créditos", "Split the quote or shorten credits")) }
    }
}

@Composable
internal fun Options(labels: String, selected: Int, choose: (Int) -> Unit) {
    val list = labels.split('|')
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(list.size) { i -> FilterChip(selected == i, { choose(i) }, { Text(list[i]) }) }
    }
}

@Composable
internal fun Field(label: String, value: String, edit: (String) -> Unit) {
    OutlinedTextField(value, edit, Modifier.fillMaxWidth().padding(vertical = 4.dp), label = { Text(label) })
}

@Composable
private fun Typography(d: Design, change: (Design) -> Unit) {
    Options("9:16|4:5|1:1|16:9|2:3", d.shape) { change(d.copy(shape = it)) }
    Field(words("Frase", "Quote") + " · ${d.count}", d.quote) { change(d.copy(quote = it)) }
    Field(words("Autor", "Author"), d.author) { change(d.copy(author = it)) }
    Field(words("Obra", "Book"), d.book) { change(d.copy(book = it)) }
    Field(words("Resaltar", "Highlight"), d.highlight) { change(d.copy(highlight = it)) }
    Field(words("Firma", "Signature"), d.signature) { change(d.copy(signature = it.replace("\n", " ").take(22))) }
    Options(words("Margen|Centrado", "Start|Centered"), if (d.centered) 1 else 0) { change(d.copy(centered = it == 1)) }
    Options("Serif|Sans|Black|Mono|Italic", d.face) { change(d.copy(face = it)) }
    Text(words("Tamaño máximo", "Maximum size"))
    Slider(d.size, { change(d.copy(size = it)) }, valueRange = .35f..1.6f)
    Options(words("Blanco|Negro|Marfil", "White|Black|Ivory"), d.ink) { change(d.copy(ink = it)) }
    Text(words("Contraste del fondo", "Background contrast"))
    Slider(d.shade, { change(d.copy(shade = it)) })
    TextButton(onClick = { change(d.copy(shadow = !d.shadow)) }) { Text(words("Alternar sombra", "Toggle shadow")) }
    Options(words("Firma|Símbolo|Nombre|Sin firma", "Signature|Symbol|Name|None"), d.brand) { change(d.copy(brand = it)) }
    Options(words("Izquierda|Centro|Derecha", "Left|Center|Right"), d.position) { change(d.copy(position = it)) }
}
