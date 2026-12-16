package pe.lee.app.ui.library

import org.json.JSONObject

internal const val EDITORIAL = "https://editorialnoparatodos.onrender.com"
private const val PER_PAGE = 12
private val workKey = Regex("[A-Za-z0-9_-]{1,128}")

internal data class EditorialPage(val books: List<CatalogLink>, val more: Boolean)

internal fun editorialPage(raw: String, page: Int): EditorialPage {
    val root = catalogJson(raw)
    val items = root.getJSONArray("works")
    val pagination = root.getJSONObject("pagination")
    require(page > 0 && pagination.getInt("page") == page)
    val books = buildList {
        for (index in 0 until items.length()) {
            val work = items.getJSONObject(index)
            val id = work.opt("id") as? String ?: ""
            val title = work.opt("title") as? String ?: ""
            if (work.optString("kind") == "Libro" && workKey.matches(id) && title.isNotBlank()) {
                val author = work.optJSONObject("author")?.opt("name") as? String
                val label = listOfNotNull(title, author).joinToString(" · ")
                val free = (work.opt("cents") as? Number)?.toDouble() == 0.0
                add(CatalogLink(label, "$EDITORIAL/obra/$id", if (free) id else null))
            }
        }
    }
    return EditorialPage(books, page.toLong() * PER_PAGE < pagination.getLong("total"))
}

internal fun fetchEditorial(page: Int): EditorialPage {
    val bytes = readRemote("$EDITORIAL/api/catalog?pagina=$page", "application/json") { input, _ -> previewBytes(input) }
    return editorialPage(bytes.decodeToString(throwOnInvalidSequence = true), page)
}

internal fun editionUrl(id: String, format: String): String {
    require(workKey.matches(id) && format in setOf("epub", "pdf"))
    return "$EDITORIAL/api/$format/$id"
}
