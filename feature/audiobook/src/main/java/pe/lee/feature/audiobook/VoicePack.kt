package pe.lee.feature.audiobook

import android.content.Context
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The voices weigh too much for the APK: they are downloaded once, when the reader asks for them. */
internal object VoicePack {
    const val MEGABYTES = 128

    /** Invented names, in the order of the `voz_N.bin` files. */
    val NAMES = listOf("Camila", "Mateo", "Valeria", "Diego", "Lucía", "Bruno", "Daniela", "Renzo")
    const val DEFAULT_NARRATOR = 5
    const val DEFAULT_QUOTES = 3

    private class Item(val name: String, val bytes: Long, val sha256: String)

    private const val SOURCE =
        "https://raw.githubusercontent.com/cponce123com-create/Lee.pe/e88edae934fc6a3884e91784822d9ff6c210bf17/es/"
    private const val VERSION = "pocket-es-1"
    private const val TIMEOUT_MS = 30_000
    private val ITEMS = listOf(
        Item("lm_main.int8.onnx", 76_029_518, "2b35b4726a796566f44d8593c31c36741e2b3665c81d34ed9366dea7fd20daac"),
        Item("decoder.int8.onnx", 22_693_618, "7affe623fe702d645319de1e6f05bea5def3a65920ff0e6135bdef6b4b7b413e"),
        Item("text_conditioner.onnx", 16_390_355, "717258e197e578b109962d645bc8ec3e17b7723193683d191b2fca3881323177"),
        Item("lm_flow.int8.onnx", 10_220_691, "ecb677bef7aea0bc8aa4af1c6e9cf1b00fc3a187bb6d7c1c9e8ebca1f3c6d458"),
        Item("token_scores.json", 129_132, "1f79a4269f4715d97a5f9479f494cde5ad105c484ad6b03d09fb5aa3a8ea2c24"),
        Item("vocab.json", 75_301, "e9d81f1bceecfc1b19c08f44844f7c7f95b1fd1b6f72c7c50a20370d9cd7d1ce"),
        Item("encoder.onnx", 171, "68cdfb5d1411ee8fbcafed90750b1f23e091a0d8e6a92831ea915a66f7422497"),
        Item("voz_0.bin", 421_888, "b746cdaf53f51110dd7a3ccf666cf7d82a81ee185f105933b0971ea2a5faeca7"),
        Item("voz_1.bin", 303_104, "545810c19e8be63064ede0c2e9787ef18e82bb1ea3674254458a8bbb9ce9ca86"),
        Item("voz_2.bin", 307_200, "5c7d8fe26fdf6e39c7ec01bd5cf0ade083e61df62cffa2f8169007030bfa5308"),
        Item("voz_3.bin", 303_104, "4fc0976dd29324ded1c0408f64f11fc60987e2fdffa06e9aadfed572fdbc567a"),
        Item("voz_4.bin", 278_528, "92016ee660d027c6595c3ca4ff2cf65009048c50100ebb82da001247548c5720"),
        Item("voz_5.bin", 282_624, "0a22f825356eb7bbd0749b194d8941a5fbf05e838606a9a6aaf93dbd4df7b3f8"),
        Item("voz_6.bin", 323_584, "84b8c54eef97c5b27a617803d16da19547978b6b0a8a7236a16b1688bb6f16eb"),
        Item("voz_7.bin", 401_408, "7e95caa600ffcf5bcb06c8afa40b723d269735e32775a48752788f8102f72b08"),
    )

    fun folder(context: Context): File = File(context.filesDir, "voices/$VERSION")

    fun isReady(context: Context): Boolean = folder(context).let { folder -> ITEMS.all { File(folder, it.name).length() == it.bytes } }

    suspend fun download(context: Context, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val folder = folder(context).apply { mkdirs() }
        val total = ITEMS.sumOf { it.bytes }.toFloat()
        if (folder.usableSpace < total * 2) throw InsufficientSpaceException()
        var done = 0L
        ITEMS.forEach { item ->
            val target = File(folder, item.name)
            if (target.length() != item.bytes) fetch(item, target) { onProgress((done + it) / total) }
            done += item.bytes
            onProgress(done / total)
        }
    }

    /** A file only gets its final name after its content is verified. */
    private suspend fun fetch(item: Item, target: File, onBytes: (Long) -> Unit) {
        val partial = File(target.path + ".part")
        val connection = URL(SOURCE + item.name).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            val found = connection.inputStream.use { input -> partial.outputStream().use { copy(input, it, item.bytes, onBytes) } }
            if (found != item.sha256 || !partial.renameTo(target)) throw IOException("Unexpected content: ${item.name}")
        } finally {
            connection.disconnect()
            partial.delete()
        }
    }

    /** Copies at most [limit] bytes and returns their SHA-256. */
    private suspend fun copy(input: InputStream, output: OutputStream, limit: Long, onBytes: (Long) -> Unit): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
        var written = 0L
        while (true) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            written += count
            if (written > limit) throw IOException("Unexpected size")
            digest.update(buffer, 0, count)
            output.write(buffer, 0, count)
            onBytes(written)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

internal class InsufficientSpaceException : IOException("Not enough space")
