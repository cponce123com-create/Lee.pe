@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.widget.VideoView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@Composable
internal fun MixPanel(plan: Sequence, update: (Sound) -> Unit) {
    var preview by remember { mutableStateOf(false) }
    val sound = plan.sound
    Options(words("Silencio|Melodía|Lluvia|Mar|Bosque|Fuego", "Silent|Melody|Rain|Sea|Forest|Fire"), sound.bed) {
        update(sound.copy(bed = it))
    }
    Text(words("Volumen del ambiente", "Background volume"))
    Slider(sound.volume, { update(sound.copy(volume = it)) })
    Text(words("Narrar con voz local en español", "Narrate with a local Spanish voice"))
    Checkbox(sound.voice, { update(sound.copy(voice = it)) })
    TextButton(onClick = { preview = true }, enabled = plan.pages.isNotEmpty() && plan.scenes <= 20) {
        Text(words("Previsualizar video", "Preview video"))
    }
    if (preview) {
        Dialog(onDismissRequest = { preview = false }) { MoviePreview(plan) }
    }
}

@Composable
private fun MoviePreview(plan: Sequence) {
    val context = LocalContext.current
    val temp = remember { File.createTempFile("preview-", ".mp4", context.cacheDir) }
    var progress by remember { mutableStateOf(0) }
    val view = remember { VideoView(context) }
    DisposableEffect(Unit) {
        onDispose {
            view.stopPlayback()
            temp.delete()
        }
    }
    LaunchedEffect(plan) {
        val success = runCatching {
            withContext(Dispatchers.IO) {
                encode(context, temp, plan.copy(width = 540)) {
                    ensureActive()
                    progress = it.coerceAtMost(99)
                }
            }
        }.isSuccess
        ensureActive()
        progress = if (success) 100 else -1
    }
    if (progress == 100) {
        AndroidView(factory = {
            view.apply {
                setVideoPath(temp.absolutePath)
                setOnPreparedListener { player ->
                    player.isLooping = true
                    start()
                }
            }
        }, modifier = Modifier.fillMaxWidth().height(420.dp))
    } else {
        Text(if (progress < 0) words("Revisa la voz y la duración", "Check voice and duration") else "$progress%")
    }
}
