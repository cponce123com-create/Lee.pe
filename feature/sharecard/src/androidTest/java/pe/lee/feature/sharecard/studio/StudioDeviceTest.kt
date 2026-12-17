package pe.lee.feature.sharecard.studio

import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioDeviceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun allCollectionsAreAvailableWithoutNetwork() {
        val bank = offlineBank(context)
        assertEquals((0..547).toList(), bank.ids)
        assertEquals((68..547).toList(), bank.gallery.take(480))
        repeat(COLLECTIONS) { index ->
            context.assets.open("v1/$index.webp").use { assertTrue(it.read() >= 0) }
        }
    }

    @Test
    fun allBuiltInDesignsFit180CharactersAndIndependentCredits() {
        val poster = Poster(context)
        val quote = "Cuando el cielo guarda silencio, la ciudad escucha a los libros. ".repeat(3).take(180)
        assertEquals(180, quote.length)
        val design = Design(quote, "Nombre de la autora", "Una extensa historia de los Andes")
        repeat(60) { id ->
            repeat(5) { shape ->
                val card = preset(design, id).copy(shape = shape)
                val bitmap = Bitmap.createBitmap(270, (270 / card.ratio).toInt(), Bitmap.Config.ARGB_8888)
                assertTrue("style=$id shape=$shape", poster.draw(bitmap, card))
                bitmap.recycle()
            }
        }
    }

    @Test
    fun animatedFilesAndAudioTracksAreReadable() = runBlocking {
        val design = Design("Café y lluvia", "Ana", "Libro", shape = 2)
        val plan = Sequence(design, Output.MP4, 320, 2, 1, listOf(1, 2), Sound(2))
        assertEquals(plan, restore(plan.serialize()))
        val file = File.createTempFile("studio", ".mp4", context.cacheDir)
        try {
            encode(context, file, plan) {}
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(file.absolutePath)
                val types = (0 until extractor.trackCount).map { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) }
                assertTrue("video/avc" in types)
                assertTrue("audio/mp4a-latm" in types)
            } finally {
                extractor.release()
            }
            encode(context, file, plan.copy(output = Output.GIF)) {}
            assertEquals("GIF89a", file.readBytes().take(6).toByteArray().decodeToString())
            encode(context, file, plan.copy(output = Output.ANIMATED)) {}
            assertEquals("WEBP", file.readBytes().copyOfRange(8, 12).decodeToString())
        } finally {
            file.delete()
        }
    }
}
