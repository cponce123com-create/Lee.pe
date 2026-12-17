@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.graphics.BitmapFactory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioExportTest {
    private val card = Design("Cielo\n---\nMar", "Eva", "Viaje", shape = 2)
    private val plan = Sequence(card, Output.GIF, 128, 2, 1, listOf(0, 1))

    private fun export(output: Output, verify: (File) -> Unit) {
        val context = RuntimeEnvironment.getApplication()
        val file = File.createTempFile("studio", ".${output.ext}", context.cacheDir)
        try {
            val steps = mutableListOf<Int>()
            runBlocking { encode(context, file, plan.copy(output = output)) { steps.add(it) } }
            assertEquals(100, steps.last())
            assertEquals(steps.sorted(), steps)
            verify(file)
        } finally {
            file.delete()
        }
    }

    @Test
    fun animationsContainBothScenesAndValidContainerLengths() {
        assertEquals("Cielo", plan.at(0).quote)
        assertEquals("Mar", plan.at(1).quote)
        export(Output.GIF) {
            val bytes = it.readBytes()
            assertEquals("GIF89a", String(bytes, 0, 6, Charsets.US_ASCII))
            assertEquals(59, bytes.last().toInt())
        }
        export(Output.ANIMATED) {
            val bytes = it.readBytes()
            assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
            assertEquals(bytes.size - 8, ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(4))
            assertTrue(String(bytes, Charsets.ISO_8859_1).contains("ANMF"))
        }
    }

    @Test
    fun imagesAndArchiveDecodeAtRequestedSize() {
        for (output in listOf(Output.PNG, Output.JPEG, Output.WEBP)) {
            export(output) { assertEquals(128, BitmapFactory.decodeFile(it.path).width) }
        }
        export(Output.ZIP) { file ->
            ZipFile(file).use { zip ->
                assertEquals(2, zip.size())
                for (index in 1..2) {
                    zip.getInputStream(zip.getEntry("Lee.pe-$index.png")).use {
                        assertEquals(128, BitmapFactory.decodeStream(it).height)
                    }
                }
            }
        }
    }
}
