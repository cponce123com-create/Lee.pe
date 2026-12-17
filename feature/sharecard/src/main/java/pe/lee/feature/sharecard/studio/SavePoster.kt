@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.Text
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

@Composable
internal fun SavePoster(d: Design) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    val error = words("No se pudo exportar. Revisa la frase y el espacio.", "Check text length and storage.")
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) {
            scope.launch {
                status = "…"
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val target = Bitmap.createBitmap(1080, (1080 / d.ratio).toInt(), Bitmap.Config.ARGB_8888)
                        check(Poster(context).draw(target, d))
                        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                            check(target.compress(Bitmap.CompressFormat.PNG, 100, it))
                        }
                    }
                }
                status = if (result.isSuccess) "✓" else error
            }
        }
    }
    Button(onClick = { save.launch("Lee.pe.png") }, enabled = status != "…") { Text("PNG") }
    Text(status)
}
