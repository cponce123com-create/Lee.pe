package pe.lee.app.ui.library

import org.json.JSONArray
import org.json.JSONObject

private const val MAX_JSON_DEPTH = 32
private const val RELATION = "http://opds-spec.org/acquisition"

internal fun isAcquisition(rel: String): Boolean = rel == RELATION || rel.startsWith("$RELATION/")

internal fun parseCatalog(raw: String): List<CatalogLink> {
    val source = raw.removePrefix("\uFEFF").trim()
    return if (source.startsWith('{')) publicationLinks(source) else catalogLinks(source)
}

private fun validateNesting(raw: String) {
    var depth = 0
    var quoted = false
    var escaped = false
    for (char in raw) {
        when {
            escaped -> escaped = false
            char == '\\' && quoted -> escaped = true
            char == '"' -> quoted = !quoted
            quoted -> Unit
            char in "{[" -> depth++
            char in "}]" -> depth--
            char in "/#'" -> error("Invalid JSON token")
        }
        require(depth in 0..MAX_JSON_DEPTH)
    }
    require(depth == 0 && !quoted)
}

private fun publicationLinks(source: String): List<CatalogLink> {
    validateNesting(source)
    val json = org.json.JSONTokener(source)
    val root = json.nextValue() as JSONObject
    require(json.nextClean() == '\u0000')
    val entries = buildList<CatalogLink> {
        addPublications(root.optJSONArray("publications"))
        val groups = root.optJSONArray("groups")
        if (groups != null) {
            for (index in 0 until groups.length()) {
                addPublications(groups.optJSONObject(index)?.optJSONArray("publications"))
            }
        }
    }
    require(entries.isNotEmpty())
    return entries.distinct()
}

private fun MutableList<CatalogLink>.addPublications(publications: JSONArray?) {
    if (publications == null) return
    for (index in 0 until publications.length()) {
        val book = publications.optJSONObject(index) ?: continue
        val title = publicationTitle(book.optJSONObject("metadata")?.opt("title"))
        val links = book.optJSONArray("links")
        links?.let { addLinks(it, title) }
    }
}

private fun MutableList<CatalogLink>.addLinks(links: JSONArray, title: String) {
    for (pos in 0 until links.length()) {
        val link = links.optJSONObject(pos) ?: continue
        val href = link.opt("href") as? String
        if (href != null && acquisitionRelation(link.opt("rel")) && acquisitionHost(href) != null) {
            add(CatalogLink(title, href))
        }
    }
}

private fun publicationTitle(title: Any?): String = when (title) {
    is String -> title
    is JSONObject -> title.keys().asSequence().sortedBy { it != "es" }
        .mapNotNull { title.opt(it) as? String }.firstOrNull { it.isNotBlank() }.orEmpty()
    else -> ""
}.trim()

private fun acquisitionRelation(rel: Any?) = when (rel) {
    is String -> isAcquisition(rel)
    is JSONArray -> (0 until rel.length()).any { isAcquisition(rel.optString(it)) }
    else -> false
}

internal fun filterCatalog(entries: List<CatalogLink>, query: String): List<CatalogLink> {
    val term = query.trim()
    return if (term.isEmpty()) entries else entries.filter { it.title.contains(term, ignoreCase = true) }
}
