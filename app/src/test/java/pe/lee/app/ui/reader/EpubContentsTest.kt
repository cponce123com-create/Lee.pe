package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubContentsTest {
    @Test
    fun emptyContentsProduceNoEntries() {
        assertTrue(flattenContents(emptyList()).isEmpty())
    }

    @Test
    fun preservesSiblingOrderAndInitialDepth() {
        val tree = mapOf("A" to listOf("B", "C"), "B" to listOf("D"))
        val actual = mutableListOf<Pair<String, Int>>()
        visitContents(listOf("A", "E"), 2, { tree[it].orEmpty() }) { name, depth -> actual.add(name to depth) }
        assertEquals(listOf("A" to 2, "B" to 3, "D" to 4, "C" to 3, "E" to 2), actual)
    }

    @Test
    fun deeplyNestedContentsDoNotExhaustTheCallStack() {
        var count = 0
        visitContents(listOf(0), 0, { if (it < 19_999) listOf(it + 1) else emptyList() }) { item, level ->
            assertEquals(count, item)
            assertEquals(item, level)
            count++
        }
        assertEquals(20_000, count)
    }
}
