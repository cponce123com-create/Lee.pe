@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.graphics.Bitmap
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioCollectionsTest {
    private val bank = Bank((0 until COLLECTIONS).toSet(), true)

    @Test
    fun stableIdsIncludeTheOriginalPeruPackAndAllNewPrints() {
        assertEquals((0..547).toList(), bank.ids)
        assertEquals((0..59).toList(), Bank(emptySet(), false).ids)
        assertTrue(bank.category(21).containsAll((60..67).toList()))
        assertEquals(480, (0 until COLLECTIONS).flatMap(::prints).distinct().size)
        assertEquals(24, collectionHashes.distinct().size)
        repeat(COLLECTIONS) { group ->
            val ids = prints(group)
            assertEquals(ids, bank.category(group).take(20))
            val plan = Sequence(Design("Mar", "Ana", "Luz"), Output.GIF, backgrounds = ids)
            assertEquals(ids, (0 until plan.scenes).map { plan.at(it).style })
            assertEquals(plan, restore(plan.serialize()))
        }
    }

    @Test
    fun recommendationsUseWholeWordsAccentsAndInstalledCollections() {
        assertEquals(21, matchingGroups("Peru, LIMA y los Andes").first())
        assertTrue(matchingGroups("mariposa").isEmpty())
        assertEquals(prints(21).first(), bank.recommend("Perú").first())
        assertTrue(Bank(emptySet(), false).recommend("Perú").all { it < 60 })
        assertEquals(listOf(1, 7), matchingGroups("amor, beso y mar"))
    }

    @Test
    fun verifyAllPackagesAndRejectCorruptionBeforeReplacingLocalFiles() {
        val context = RuntimeEnvironment.getApplication()
        val root = generateSequence(File(".").canonicalFile) { it.parentFile }
            .map { File(it, "studio/v1") }.first { it.isDirectory }
        val poster = Poster(context)
        val design = Design("La luna y el mar. ".repeat(10).take(180), "Eva", "Noche")
        repeat(COLLECTIONS) { index ->
            val data = File(root, "$index.webp").readBytes()
            storeCollection(context, index, data)
            assertTrue(runCatching { storeCollection(context, index, byteArrayOf(1)) }.isFailure)
            assertTrue(collectionFile(context, index).readBytes().contentEquals(data))
            prints(index).forEachIndexed { position, id ->
                val shape = position % 5
                val card = preset(design, id).copy(shape = shape)
                val bitmap = Bitmap.createBitmap(162, (162 / card.ratio).toInt(), Bitmap.Config.ARGB_8888)
                assertTrue("group=$index shape=$shape", poster.draw(bitmap, card))
                bitmap.recycle()
            }
        }
        assertEquals(bank.packs, installedGroups(context))
        assertFalse(packFile(context).exists())
    }
}
