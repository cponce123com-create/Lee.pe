@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StudioProjectTest {
    @Test
    fun savedProjectsRetainLayoutSoundAndUnicode() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("studio_projects", Context.MODE_PRIVATE)
        val design = Design("Luna 🌙\n---\nCafé", "Ana", "Viaje", size = .75f, centered = true, signature = "A.")
        val plan = Sequence(design, Output.MP4, 720, 15, 2, listOf(3, 7), Sound(3, true, .5f))
        assertEquals(plan, restore(plan.serialize()))
        repeat(31) { record(context, plan, "Libro $it") }
        assertEquals(30, prefs.all.size)
        assertTrue(prefs.all.keys.any { it.endsWith(" · Libro 30") })
        prefs.all.values.forEach { assertEquals(plan, restore(it as String)) }
    }
}
