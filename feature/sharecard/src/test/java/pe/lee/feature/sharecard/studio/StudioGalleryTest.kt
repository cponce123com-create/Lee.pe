@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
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
class StudioGalleryTest {
    @Test
    fun galleryKeepsCreditsAndReplacesCustomPhoto() {
        val poster = Poster(RuntimeEnvironment.getApplication())
        val source = Design("Luna sobre los Andes", "Eva", "Perú", photo = "content://example/photo", shape = 2)
        assertEquals(24, groups.size)
        assertTrue(groups.all { group -> group.isNotEmpty() && group.all { it in 0..59 } })
        val image = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        try {
            repeat(60) { id ->
                val card = preset(source, id)
                assertEquals(id, card.style)
                assertEquals("", card.photo)
                assertEquals(source.credits, card.credits)
                assertTrue("design=$id", poster.draw(image, card))
            }
            Artwork.invalidatePack()
            assertTrue(poster.draw(image, preset(source, 60)))
        } finally {
            image.recycle()
        }
    }
}
