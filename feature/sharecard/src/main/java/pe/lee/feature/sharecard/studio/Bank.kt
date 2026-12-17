@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.content.Context
import java.io.File
import java.text.Normalizer

internal const val FIRST_PRINT = 68
internal const val PRINT_COUNT = 20
internal const val COLLECTIONS = 24
internal const val TILE = 272

internal fun prints(group: Int): List<Int> {
    require(group in 0 until COLLECTIONS)
    return List(PRINT_COUNT) { FIRST_PRINT + group * PRINT_COUNT + it }
}

internal fun collectionFile(context: Context, group: Int) =
    File(context.filesDir, "leepe-v1-$group.webp")

internal fun installedGroups(context: Context) =
    (0 until COLLECTIONS).filter { collectionFile(context, it).isFile }.toSet()

internal data class Bank(val packs: Set<Int>, val peru: Boolean) {
    val ids = (0 until if (peru) FIRST_PRINT else 60).toList() + packs.sorted().flatMap(::prints)

    fun category(index: Int): List<Int> {
        val originals = if (index in packs) prints(index) else emptyList()
        val local = if (peru && index == 21) (60..67).toList() else emptyList()
        return originals + local + groups[index]
    }
}
