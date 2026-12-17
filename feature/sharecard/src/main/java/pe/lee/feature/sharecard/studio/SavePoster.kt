@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@Composable
internal fun SavePoster(d: Design, bank: Bank, change: (Design) -> Unit) {
    var output by remember { mutableStateOf(Output.PNG) }
    var width by remember { mutableStateOf(1080) }
    var duration by remember { mutableStateOf(0) }
    var effect by remember { mutableStateOf(0) }
    var sound by remember { mutableStateOf(Sound()) }
    var ids by remember { mutableStateOf(emptyList<Int>()) }
    Options("PNG|JPEG|WebP|ZIP|MP4|GIF|WebP ↻", output.ordinal) { output = Output.values()[it] }
    val widths = when (output) {
        Output.GIF, Output.ANIMATED -> listOf(360, 540)
        Output.MP4 -> listOf(720, 1080)
        else -> listOf(720, 1080, 1440)
    }
    val pixels = width.coerceAtMost(widths.last()).coerceAtLeast(widths.first())
    Options(widths.joinToString("|") { "$it px" }, widths.indexOf(pixels)) { width = widths[it] }
    val plan = Sequence(d, output, pixels, duration, effect, ids, sound)
    if (plan.series) {
        Text(words("Usa --- en una línea para separar frases", "Use --- on its own line to split quotes"))
        Text(words("Elige hasta 20 fondos en orden", "Choose up to 20 backgrounds in order"))
        FrameChoices(bank, ids) { ids = it }
    }
    if (plan.moving) {
        val times = listOf(0, 5, 10, 15, 30, 60)
        Options("Auto|5s|10s|15s|30s|60s", times.indexOf(duration)) { duration = times[it] }
        Options(words("Corte|Fundido|Zoom", "Cut|Fade|Zoom"), effect) { effect = it }
        Text("${plan.scenes} × ${plan.seconds.toFloat() / plan.scenes} s")
    }
    if (output == Output.MP4) MixPanel(plan) { sound = it }
    Destination(plan)
    Projects(plan) { saved ->
        change(saved.design)
        output = saved.output
        width = saved.width
        sound = saved.sound
        ids = saved.backgrounds
        duration = saved.duration
        effect = saved.effect
    }
}

@Composable
private fun FrameChoices(bank: Bank, ids: List<Int>, update: (List<Int>) -> Unit) {
    LazyRow {
        items(bank.ids.size, key = { bank.ids[it] }) { index ->
            val id = bank.ids[index]
            Thumb(id) {
                if (ids.size < 20) update(ids + id)
            }
        }
    }
    if (ids.isNotEmpty()) {
        TextButton(onClick = { update(ids.dropLast(1)) }) { Text(ids.joinToString(" · ") { (it + 1).toString() } + "  ↶") }
    }
}

@Composable
private fun Destination(plan: Sequence) {
    val context = LocalContext.current
    val activity = LocalActivity.current as? ComponentActivity ?: return
    val task = remember(activity) { ViewModelProvider(activity)[ExportTask::class.java] }
    val error = words("No se pudo exportar. Revisa la extensión y el espacio.", "Export failed. Check length and storage.")
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(plan.output.mime)) { uri ->
        if (uri != null) task.start(context.applicationContext, uri, error)
    }
    if (!task.active) {
        Button(enabled = plan.pages.isNotEmpty() && (!plan.series || plan.scenes <= 20), onClick = {
            task.snapshot = plan
            save.launch("Lee.pe.${plan.output.ext}")
        }) { Text(words("Exportar", "Export")) }
    } else {
        TextButton(onClick = task::cancel) { Text(words("Cancelar", "Cancel")) }
    }
    Text(task.status)
}

internal suspend fun writeDesign(context: Context, plan: Sequence, uri: Uri, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
    val file = File.createTempFile("studio-", ".${plan.output.ext}", context.cacheDir)
    try {
        encode(context, file, plan) {
            ensureActive()
            progress(it)
        }
        ensureActive()
        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { output ->
            file.inputStream().use { it.copyTo(output) }
        }
        record(context, plan, plan.output.name)
        Unit
    } finally {
        file.delete()
    }
}
