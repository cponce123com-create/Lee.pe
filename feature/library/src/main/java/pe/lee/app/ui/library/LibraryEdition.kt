@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package pe.lee.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pe.lee.feature.library.R

private val ink = darkColorScheme(
    surface = Color(0xFF141F24),
    onSurface = Color(0xFFF6ECDC),
    primary = Color(0xFFB9CF97),
    onPrimary = Color(0xFF152316),
    surfaceVariant = Color(0xFF404B4B),
    onSurfaceVariant = Color(0xFFCBCBC0),
    outlineVariant = Color(0xFF465052),
)
private val paper = lightColorScheme(
    surface = Color(0xFFECE2D3),
    onSurface = Color(0xFF282420),
    primary = Color(0xFF435A33),
    surfaceVariant = Color(0xFFD9CEBE),
    onSurfaceVariant = Color(0xFF524C43),
    outlineVariant = Color(0xFFC7BBAA),
)
private val mist = ink.copy(surface = Color(0xFF303536), surfaceVariant = Color(0xFF505657))

private class ReadingActions(val saving: String?, val dispatch: (LocalBook, LibraryBookAction) -> Unit) {
    fun open(book: LocalBook) = dispatch(book, LibraryBookAction.OPEN)
}

private fun editionPalette(page: Edition) = when (page) {
    Edition.PAPER -> paper
    Edition.MIST -> mist
    else -> ink
}

private fun resumeBook(recent: List<LocalBook>): LocalBook? {
    val reading = recent.firstOrNull { it.lastOpenedAt != null && it.readProgress < 1f }
    return reading ?: recent.firstOrNull { it.lastOpenedAt == null } ?: recent.firstOrNull()
}

@Composable
internal fun LibraryEdition(
    page: Edition,
    books: List<LocalBook>,
    catalog: List<LocalBook>,
    search: Boolean,
    query: MutableState<String>,
    sort: LibrarySortMode,
    sortBy: (LibrarySortMode) -> Unit,
    select: (Edition) -> Unit,
    notebook: () -> Unit,
    action: (LocalBook, LibraryBookAction) -> Unit,
    saving: String?,
    header: @Composable () -> Unit,
    addBook: () -> Unit,
) {
    val recent by produceState(emptyList<LocalBook>(), books) {
        value = withContext(Dispatchers.Default) { books.sortedByDescending { it.lastOpenedAt ?: it.importedAt } }
    }
    val current = remember(recent) { resumeBook(recent) }
    val actions = ReadingActions(saving, action)
    MaterialTheme(colorScheme = editionPalette(page)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 18.dp)) {
                header()
                if (search) {
                    OutlinedTextField(
                        value = query.value,
                        onValueChange = { query.value = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.library_search_placeholder)) },
                        singleLine = true,
                    )
                }
                Box(Modifier.weight(1f).fillMaxWidth().semantics { testTagsAsResourceId = true }) {
                    when {
                        books.isEmpty() -> EmptyLibraryCard(false, addBook)
                        current == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        page == Edition.HOME -> InkHome(current, recent, actions, select)
                        page == Edition.PAPER -> PaperGrid(catalog, actions, sort, sortBy, select)
                        else -> MistList(catalog, actions, select)
                    }
                }
                ResumeStrip(page, current, actions, search)
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    Destination(R.string.edition_home, Icons.Outlined.Home, page == Edition.HOME) { select(Edition.HOME) }
                    Destination(R.string.edition_shelf, Icons.AutoMirrored.Outlined.MenuBook, page != Edition.HOME) {
                        select(Edition.PAPER)
                    }
                    Destination(R.string.edition_notes, Icons.Outlined.EditNote, false, notebook)
                }
            }
        }
    }
}

@Composable
private fun ResumeStrip(page: Edition, current: LocalBook?, actions: ReadingActions, search: Boolean) {
    if (page == Edition.PAPER && current != null && !search) {
        ReadingRow(current, actions, compact = true)
    }
}

@Composable
private fun Destination(label: Int, icon: ImageVector, active: Boolean, click: () -> Unit) {
    val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.semantics { selected = active }.clickable(onClick = click).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = color)
        Text(stringResource(label), fontSize = 12.sp, color = color)
    }
}

@Composable
private fun Jacket(book: LocalBook, modifier: Modifier, actions: ReadingActions) {
    val shape = RoundedCornerShape(6.dp)
    val cover = modifier.aspectRatio(.68f).shadow(5.dp, shape).clip(shape).background(Color(0xFF414B49))
        .semantics { contentDescription = book.title }.clickable { actions.open(book) }
    Box(cover, contentAlignment = Alignment.Center) {
        when (book.format) {
            "EPUB" -> LocalEpubCover(book.uri, book.offlineCopyUri, Modifier.fillMaxSize())
            "PDF" -> LocalPdfCover(book.uri, book.offlineCopyUri, Modifier.fillMaxSize())
            else -> Text(book.title, Modifier.padding(6.dp), color = Color.White, fontFamily = FontFamily.Serif, maxLines = 3)
        }
    }
}

@Composable
private fun ReadingMeter(book: LocalBook) {
    val progress = book.readProgress.coerceIn(0f, 1f)
    Text("${(progress * 100).roundToInt()}%", fontSize = 14.sp)
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}

@Composable
private fun InkHome(current: LocalBook, recent: List<LocalBook>, actions: ReadingActions, select: (Edition) -> Unit) {
    val rest = remember(recent, current) { recent.filterNot { it.id == current.id } }
    LazyColumn(Modifier.fillMaxSize().testTag("library_catalog"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(Modifier.padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val heading = if (current.lastOpenedAt == null) R.string.edition_start else R.string.edition_continue
                    Text(stringResource(heading), fontFamily = FontFamily.Serif, fontSize = 26.sp, lineHeight = 30.sp)
                    Spacer(Modifier.width(32.dp).height(3.dp).background(MaterialTheme.colorScheme.primary))
                    BookTitle(current)
                    ReadingMeter(current)
                    Button(onClick = { actions.open(current) }, shape = RoundedCornerShape(9.dp)) {
                        Text(stringResource(if (current.lastOpenedAt == null) R.string.edition_open else R.string.edition_resume))
                    }
                }
                Jacket(current, Modifier.weight(1f), actions)
            }
        }
        item {
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                val title = if (rest.isEmpty()) R.string.edition_shelf else R.string.edition_recent
                Text(stringResource(title), Modifier.weight(1f), fontFamily = FontFamily.Serif, fontSize = 22.sp)
                TextButton(onClick = { select(Edition.PAPER) }) { Text(stringResource(R.string.edition_view)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) { index ->
                    val book = rest.getOrNull(index)
                    if (book == null) Spacer(Modifier.weight(1f)) else Jacket(book, Modifier.weight(1f), actions)
                }
            }
        }
        item {
            TextButton(onClick = { select(Edition.MIST) }) { Text(stringResource(R.string.edition_list)) }
        }
        items((rest.size - 3).coerceAtLeast(0), key = { rest[it + 3].id }) { ReadingRow(rest[it + 3], actions) }
    }
}

@Composable
private fun BookTitle(book: LocalBook) {
    Text(book.title, fontFamily = FontFamily.Serif, fontSize = 19.sp, lineHeight = 23.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    Text(
        book.collectionNames.firstOrNull() ?: book.format,
        fontStyle = FontStyle.Italic,
        fontFamily = FontFamily.Serif,
        fontSize = 14.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ReadingRow(book: LocalBook, actions: ReadingActions, compact: Boolean = false) {
    val background = if (compact) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
    Row(
        Modifier.fillMaxWidth().background(background, RoundedCornerShape(10.dp)).clickable { actions.open(book) }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Jacket(book, Modifier.width(if (compact) 38.dp else 58.dp), actions)
        Column(Modifier.weight(1f)) {
            BookTitle(book)
            if (!compact) ReadingMeter(book)
        }
        if (compact) {
            Text("${(book.readProgress * 100).roundToInt()}%  ›")
        } else {
            BookActions(book, actions.saving) { actions.dispatch(book, it) }
        }
    }
}

@Composable
private fun PaperGrid(
    books: List<LocalBook>,
    actions: ReadingActions,
    sort: LibrarySortMode,
    sortBy: (LibrarySortMode) -> Unit,
    select: (Edition) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.edition_shelf), fontFamily = FontFamily.Serif, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.shelf_book_count, books.size), Modifier.weight(1f))
            Box {
                TextButton(onClick = { expanded = true }) { Text(stringResource(sort.labelRes)) }
                DropdownMenu(expanded, { expanded = false }) {
                    LibrarySortMode.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(option.labelRes)) },
                            onClick = {
                                expanded = false
                                sortBy(option)
                            },
                        )
                    }
                }
            }
            IconButton(onClick = { select(Edition.MIST) }) {
                Icon(Icons.Outlined.ViewList, stringResource(R.string.edition_list))
            }
        }
        if (books.isEmpty()) Text(stringResource(R.string.edition_empty))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(books, key = { it.id }) { book ->
                Column {
                    Jacket(book, Modifier.fillMaxWidth(), actions)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(book.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Serif)
                        BookActions(book, actions.saving) { actions.dispatch(book, it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MistList(books: List<LocalBook>, actions: ReadingActions, select: (Edition) -> Unit) {
    var saved by rememberSaveable { mutableStateOf(false) }
    val matches = remember(books, saved) {
        books.filter { if (saved) it.isFavorite else it.lastOpenedAt != null && it.readProgress < 1f }
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            listOf(R.string.edition_reading, R.string.edition_saved).forEachIndexed { index, label ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    TextButton(onClick = { saved = index == 1 }) {
                        Text(stringResource(label), fontFamily = FontFamily.Serif, fontSize = 18.sp)
                    }
                    if (saved == (index == 1)) HorizontalDivider(thickness = 3.dp, color = MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = { select(Edition.PAPER) }) {
                Icon(Icons.Outlined.GridView, stringResource(R.string.edition_grid))
            }
        }
        if (matches.isEmpty()) Text(stringResource(R.string.edition_empty))
        LazyColumn {
            items(matches, key = { it.id }) { book ->
                ReadingRow(book, actions)
                HorizontalDivider()
            }
        }
    }
}
