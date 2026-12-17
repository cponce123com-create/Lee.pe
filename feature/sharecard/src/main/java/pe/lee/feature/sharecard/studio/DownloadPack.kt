@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val ROOT = "https://raw.githubusercontent.com/cponce123com-create/Lee.pe/main/studio/"

internal fun packFile(context: Context) = File(context.filesDir, "studio-peru.webp")

private fun fetch(name: String, limit: Int): ByteArray {
    val request = URL(ROOT + name).openConnection() as HttpsURLConnection
    request.instanceFollowRedirects = false
    request.connectTimeout = 10000
    request.readTimeout = 15000
    try {
        check(request.responseCode == 200)
        val output = ByteArrayOutputStream()
        request.inputStream.use { stream ->
            val buffer = ByteArray(8192)
            var count = stream.read(buffer)
            while (count > 0) {
                require(output.size() + count <= limit)
                output.write(buffer, 0, count)
                count = stream.read(buffer)
            }
        }
        return output.toByteArray()
    } finally {
        request.disconnect()
    }
}

private fun install(context: Context) {
    val meta = JSONObject(fetch("catalog.json", 4096).decodeToString())
    require(meta.getString("license") == "Lee.pe-Studio")
    val data = fetch("peru.webp", 2_000_000)
    val hash = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
    require(hash == meta.getString("sha256"))
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
    require(bounds.outWidth == 1536 && bounds.outHeight == 1024 && bounds.outMimeType == "image/webp")
    val temp = File.createTempFile("peru", ".tmp", context.filesDir)
    try {
        temp.writeBytes(data)
        check(temp.renameTo(packFile(context)))
        Artwork.invalidatePack()
    } finally {
        temp.delete()
    }
}

@Composable
internal fun DownloadPack(done: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf("") }
    TextButton(enabled = state != "…", onClick = {
        state = "…"
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { install(context) }.isSuccess }
            state = if (ok) "✓" else "⚠"
            if (ok) done()
        }
    }) { Text(words("Descargar / actualizar Perú", "Download / update Peru") + " $state") }
}

internal fun storeCollection(context: Context, index: Int, data: ByteArray) {
    val digest = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
    require(digest == collectionHashes[index])
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
    require(bounds.outWidth == TILE * 4 && bounds.outHeight == TILE * 5 && bounds.outMimeType == "image/webp")
    val temp = File.createTempFile("studio", ".tmp", context.filesDir)
    try {
        temp.writeBytes(data)
        check(temp.renameTo(collectionFile(context, index)))
    } finally {
        temp.delete()
    }
}

@Composable
internal fun CollectionButton(indices: List<Int>, label: String, done: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val action = words("Descargar fondos", "Download backgrounds")
    val retry = words("Reintentar", "Retry")
    TextButton(enabled = !busy, onClick = {
        busy = true
        scope.launch {
            for ((position, index) in indices.withIndex()) {
                state = "${position + 1}/${indices.size}"
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        storeCollection(context, index, fetch("v1/$index.webp", 2_000_000))
                    }.isSuccess
                }
                if (!ok) {
                    state = retry
                    break
                }
                state = ""
                done()
            }
            busy = false
        }
    }) { Text("${state.ifEmpty { action }} · $label") }
}
