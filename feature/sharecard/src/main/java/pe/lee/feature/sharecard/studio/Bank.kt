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

internal fun collectionFile(context: Context, group: Int) = File(context.filesDir, "leepe-v1-$group.webp")

internal fun installedGroups(context: Context): Set<Int> {
    val bundled = context.assets.list("v1").orEmpty().toSet()
    return (0 until COLLECTIONS).filter { "$it.webp" in bundled || collectionFile(context, it).isFile }.toSet()
}

internal fun offlineBank(context: Context) = Bank(
    installedGroups(context),
    packFile(context).isFile || "peru.webp" in context.assets.list("").orEmpty(),
)

internal data class Bank(val packs: Set<Int>, val peru: Boolean) {
    val ids = (0 until if (peru) FIRST_PRINT else 60).toList() + packs.sorted().flatMap(::prints)

    val gallery = ids.filter { it >= FIRST_PRINT } + ids.filter { it < FIRST_PRINT }

    fun category(index: Int): List<Int> {
        val originals = if (index in packs) prints(index) else emptyList()
        val local = if (peru && index == 21) (60..67).toList() else emptyList()
        return originals + local + groups[index]
    }
}

private fun tokens(text: String): Set<String> = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "")
    .split(Regex("[^a-z]+"))
    .filter { it.isNotBlank() }
    .toSet()

private val vocabulary = listOf(
    "vida tiempo muerte verdad pensar destino razón existencia",
    "amor corazón beso amar abrazo cariño pasión",
    "desamor ruptura adiós olvido abandono despedida",
    "tristeza melancolía lluvia recuerdo nostalgia pasado",
    "solo sola soledad silencio vacío distancia",
    "libro leer letras literatura poesía historia",
    "fortaleza calma virtud paciencia estoicismo valor",
    "mar agua cielo viento bosque tierra flor",
    "luna universo estrellas galaxia planeta sol",
    "renacimiento belleza arte mármol fresco",
    "óleo pintura color pincel lienzo",
    "sueño sueños imposible surrealismo absurdo",
    "simple sencillo espacio minimalismo paz",
    "café estudio aprender biblioteca escuela",
    "ciudad calles calle urbano tren",
    "noche misterio sombras oscuridad miedo",
    "magia fantasía dragón hechizo reino",
    "futuro robot tecnología ciencia máquina",
    "alma fe espíritu espiritualidad luz",
    "meta fuerza camino avanzar esperanza lucha",
    "mente memoria emociones ansiedad sentir",
    "perú andes lima cusco amazonía inca",
    "latinoamérica américa méxico argentina caribe",
    "formas abstracto caos geometría ritmo",
).map(::tokens)

internal fun matchingGroups(text: String): List<Int> {
    val terms = tokens(text)
    val scores = vocabulary.map { keys -> keys.count { it in terms } }
    return scores.indices.filter { scores[it] > 0 }.sortedByDescending { scores[it] }
}

internal fun Bank.recommend(text: String): List<Int> {
    val matches = matchingGroups(text)
    val best = matches.flatMap { category(it).take(3) }
    return (best + related(text)).distinct().take(12)
}
