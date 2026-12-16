package pe.lee.app.ui.library

import android.content.Intent
import android.net.Uri
import android.util.Xml
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import pe.lee.feature.library.R

private const val MAX_DEPTH = 64

private fun parseBookXml(raw: String, root: String, read: (XmlPullParser) -> Unit) {
    require(!raw.contains("<!DOCTYPE", true) && !raw.contains("<!ENTITY", true))
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
    parser.setInput(raw.reader())
    require(parser.nextTag() == XmlPullParser.START_TAG && parser.name == root)
    var closed = false
    while (parser.next() != XmlPullParser.END_DOCUMENT) {
        if (closed) {
            require(parser.eventType == XmlPullParser.TEXT && parser.isWhitespace)
            continue
        }
        require(parser.depth <= MAX_DEPTH)
        closed = parser.eventType == XmlPullParser.END_TAG && parser.depth == 1 && parser.name == root
        read(parser)
    }
    require(closed)
}

internal fun fictionText(raw: String): String = buildString {
    var body = false
    parseBookXml(raw, "FictionBook") { xml ->
        when (xml.eventType) {
            XmlPullParser.START_TAG -> if (xml.name == "body") body = true
            XmlPullParser.TEXT -> if (body) append(xml.text)
            XmlPullParser.END_TAG -> when (xml.name) {
                "body" -> body = false
                "p", "v", "subtitle", "empty-line" -> if (body) appendLine()
            }
        }
    }
}

internal fun acquisitionHost(url: String): String? = runCatching {
    val uri = URI(url)
    uri.host?.takeIf { uri.scheme == "https" && uri.rawUserInfo == null && it.isNotBlank() }
}.getOrNull()

internal fun catalogLinks(raw: String, base: URI? = null): List<CatalogLink> = buildList {
    var title = ""
    var inEntry = false
    val links = mutableListOf<String>()
    parseBookXml(raw, "feed") { xml ->
        when (xml.eventType) {
            XmlPullParser.START_TAG -> when (xml.name) {
                "entry" -> {
                    title = ""
                    links.clear()
                    inEntry = true
                }
                "title" -> if (inEntry) title = xml.nextText().trim()
                "link" -> {
                    val rel = xml.getAttributeValue(null, "rel").orEmpty()
                    val href = resolveLink(base, xml.getAttributeValue(null, "href"))
                    if (isAcquisition(rel) && href != null) links.add(href)
                }
            }
            XmlPullParser.END_TAG -> if (xml.name == "entry" && inEntry) {
                links.forEach { add(CatalogLink(title, it)) }
                inEntry = false
            }
        }
    }
    require(isNotEmpty())
}

@Composable
internal fun rememberCatalog(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var links by remember { mutableStateOf(emptyList<CatalogLink>()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri?.scheme == "content") {
            scope.launch {
                try {
                    links = withContext(Dispatchers.IO) {
                        val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use(::previewBytes)
                        parseCatalog(bytes.decodeToString(throwOnInvalidSequence = true))
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    Toast.makeText(context, R.string.catalog_error, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    if (links.isNotEmpty()) {
        var query by remember(links) { mutableStateOf("") }
        val results = remember(links, query) { filterCatalog(links, query) }
        Dialog(onDismissRequest = { links = emptyList() }) {
            Surface {
                LazyColumn(Modifier.padding(16.dp)) {
                    item { TextButton(onClick = { links = emptyList() }) { Text(stringResource(R.string.action_close)) } }
                    item {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            label = { Text(stringResource(R.string.catalog_search, results.size)) },
                        )
                    }
                    items(results) { entry ->
                        TextButton(onClick = { context.openExternal(Intent(Intent.ACTION_VIEW, Uri.parse(entry.url))) }) {
                            Text("${entry.title}\n↗ ${acquisitionHost(entry.url)}")
                        }
                    }
                }
            }
        }
    }
    return { picker.launch(arrayOf("*/*")) }
}
