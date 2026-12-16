package pe.lee.app.ui.library

import java.net.URI
import org.json.JSONArray
import org.json.JSONObject

private const val MAX_JSON_DEPTH = 32
private const val RELATION = "http://opds-spec.org/acquisition"

internal fun isAcquisition(rel: String): Boolean = rel == RELATION || rel.startsWith("$RELATION/")

internal fun parseCatalog(raw: String, base: URI? = null): List<CatalogLink> {
    val source = raw.removePrefix("\uFEFF").trim()
    return if (source.startsWith('{')) publicationLinks(source, base) else catalogLinks(source, base)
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

internal fun catalogJson(source: String): JSONObject {
    validateNesting(source)
    val json = org.json.JSONTokener(source)
    val root = json.nextValue() as JSONObject
    require(json.nextClean() == '\u0000')
    return root
}

private fun publicationLinks(source: String, base: URI?): List<CatalogLink> {
    val root = catalogJson(source)
    val entries = buildList<CatalogLink> {
        addPublications(root.optJSONArray("publications"), base)
        val groups = root.optJSONArray("groups")
        if (groups != null) {
            for (index in 0 until groups.length()) {
                addPublications(groups.optJSONObject(index)?.optJSONArray("publications"), base)
            }
        }
    }
    require(entries.isNotEmpty())
    return entries.distinct()
}

private fun MutableList<CatalogLink>.addPublications(publications: JSONArray?, base: URI?) {
    if (publications == null) return
    for (index in 0 until publications.length()) {
        val book = publications.optJSONObject(index) ?: continue
        val title = publicationTitle(book.optJSONObject("metadata")?.opt("title"))
        val links = book.optJSONArray("links")
        links?.let { addLinks(it, title, base) }
    }
}

private fun MutableList<CatalogLink>.addLinks(links: JSONArray, title: String, base: URI?) {
    for (pos in 0 until links.length()) {
        val link = links.optJSONObject(pos) ?: continue
        val href = resolveLink(base, link.opt("href") as? String)
        if (href != null && acquisitionRelation(link.opt("rel"))) {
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
