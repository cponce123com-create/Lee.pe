package pe.lee.app.ui.library

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.data.repository.SettingsRepository.Store
import pe.lee.feature.library.R

@Composable
internal fun OnlineBooks(editorial: Boolean, viewModel: LibraryViewModel, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var followedOnly by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val prefs = remember { SettingsRepository(context) }
    var authors by remember { mutableStateOf(prefs.getStringSet(Store.LIBRARY, "authors")) }
    var address by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<EditorialPage?>(null) }
    var page by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val download = rememberEditionDownload(viewModel) { busy = it }
    fun load(number: Int) {
        val url = address
        busy = true
        failed = false
        scope.launch {
            try {
                results = withContext(Dispatchers.IO) {
                    loadBooks(editorial, number, url)
                }
                page = number
                query = ""
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally {
                busy = false
            }
        }
    }
    Dialog(onDismissRequest = { if (!busy) close() }) {
        Surface {
            LazyColumn(Modifier.padding(16.dp)) {
                item { TextButton(onClick = close, enabled = !busy) { Text(stringResource(R.string.action_close)) } }
                item { Text(stringResource(if (editorial) R.string.editorial_notice else R.string.remote_notice)) }
                if (!editorial) {
                    item {
                        OutlinedTextField(
                            value = address,
                            onValueChange = {
                                address = it
                                results = null
                                failed = false
                            },
                            enabled = !busy,
                            label = { Text("HTTPS") },
                            singleLine = true,
                        )
                    }
                }
                item {
                    TextButton(onClick = { load(1) }, enabled = !busy && (editorial || address.isNotBlank())) {
                        Text(stringResource(R.string.remote_load))
                    }
                    if (busy) LinearProgressIndicator()
                    if (failed) Text(stringResource(R.string.remote_error))
                }
                results?.let { data ->
                    val filtered = followedBooks(data, query, followedOnly, authors)
                    if (editorial) item { AuthorFilter(followedOnly) { followedOnly = !followedOnly } }
                    filters(query, filtered.size, { query = it }, page, editorial, data.more, busy, ::load)
                    items(filtered) { entry ->
                        OnlineEntry(entry, busy, download)
                        FollowEntry(entry, authors) {
                            authors = it
                            prefs.apply(Store.LIBRARY) { putStringSet("authors", authors) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineEntry(entry: CatalogLink, busy: Boolean, download: (CatalogLink, String) -> Unit) {
    val context = LocalContext.current
    TextButton(onClick = { context.openExternal(Intent(Intent.ACTION_VIEW, Uri.parse(entry.url))) }, enabled = !busy) {
        Text("${entry.title}\n↗ ${acquisitionHost(entry.url)}")
    }
    if (entry.freeEdition != null) {
        Row {
            for (format in listOf("epub", "pdf")) {
                TextButton(enabled = !busy, onClick = { download(entry, format) }) { Text("↓ ${format.uppercase()}") }
            }
        }
    }
}

private fun LazyListScope.filters(
    query: String,
    count: Int,
    update: (String) -> Unit,
    page: Int,
    editorial: Boolean,
    more: Boolean,
    busy: Boolean,
    load: (Int) -> Unit,
) {
    item {
        OutlinedTextField(
            value = query,
            onValueChange = update,
            label = { Text(stringResource(R.string.catalog_search, count)) },
            singleLine = true,
        )
    }
    if (editorial) {
        item {
            Row {
                TextButton(onClick = { load(page - 1) }, enabled = page > 1 && !busy) { Text("←") }
                Text(stringResource(R.string.online_page, page))
                TextButton(onClick = { load(page + 1) }, enabled = more && !busy) { Text("→") }
            }
        }
    }
}

private fun loadBooks(editorial: Boolean, page: Int, url: String) =
    if (editorial) fetchEditorial(page) else EditorialPage(remoteFeed(url), false)

@Composable
private fun AuthorWatch(name: String, url: String, followed: Boolean, toggle: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { SettingsRepository(context) }
    val key = "seen.$url"
    var seen by remember(url) { mutableStateOf(prefs.contains(Store.LIBRARY, key)) }
    TextButton(onClick = toggle) {
        Text(stringResource(if (followed) R.string.lit_unfollow else R.string.lit_follow, name))
    }
    if (followed && !seen) {
        TextButton(onClick = {
            prefs.apply(Store.LIBRARY) { putBoolean(key, true) }
            seen = true
        }) { Text(stringResource(R.string.lit_new)) }
    }
}

private fun followedBooks(data: EditorialPage, query: String, only: Boolean, authors: Set<String>) =
    filterCatalog(data.books, query).filter { !only || it.author in authors }

@Composable
private fun AuthorFilter(only: Boolean, toggle: () -> Unit) {
    TextButton(onClick = toggle) {
        Text(stringResource(if (only) R.string.lit_all else R.string.lit_only))
    }
}

@Composable
private fun FollowEntry(entry: CatalogLink, authors: Set<String>, update: (Set<String>) -> Unit) {
    val name = entry.author?.takeIf { it.isNotBlank() } ?: return
    AuthorWatch(name, entry.url, name in authors) {
        update(if (name in authors) authors - name else authors + name)
    }
}
