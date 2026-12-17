@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package pe.lee.app.ui.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.outlined.GridView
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pe.lee.feature.library.R

private class ReadingActions(
    val saving: String?,
    val covers: MutableMap<LocalBook, Rect>,
    val dispatch: (LocalBook, LibraryBookAction) -> Unit,
) {
    fun open(book: LocalBook) = dispatch(book, LibraryBookAction.OPEN)
}

internal fun homeSelection(books: List<LocalBook>): List<LocalBook> {
    val newest = compareByDescending<LocalBook> { it.lastOpenedAt ?: it.importedAt }
    val current = books.asSequence().filter { it.lastOpenedAt != null && it.readProgress < 1f }.minWithOrNull(newest)
        ?: books.asSequence().filter { it.lastOpenedAt == null }.minWithOrNull(newest)
        ?: books.minWithOrNull(newest) ?: return emptyList()
    val rest = recentItems(books) { if (it.id == current.id) null else it.lastOpenedAt ?: it.importedAt }
    return listOf(current) + rest.take(3)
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
    notes: @Composable () -> Unit = {},
    thread: @Composable (LocalBook) -> Unit = {},
) {
    val recent by produceState(emptyList<LocalBook>(), books) {
        value = withContext(Dispatchers.Default) { homeSelection(books) }
    }
    val current = recent.firstOrNull()
    var opening by remember { mutableStateOf<LocalBook?>(null) }
    val haptic = LocalHapticFeedback.current
    val covers = remember { mutableMapOf<LocalBook, Rect>() }
    val actions = ReadingActions(saving, covers) { book, type ->
        if (type != LibraryBookAction.OPEN) {
            action(book, type)
        } else if (opening == null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            opening = book
        }
    }
    EditionBars(page)
    MaterialTheme(colorScheme = editionPalette(page)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 18.dp)) {
                header()
                if (search) {
                    OutlinedTextField(
                        value = query.value,
                        onValueChange = { query.value = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            val hint = if (page == Edition.NOTES) R.string.notebook_search else R.string.library_search_placeholder
                            Text(stringResource(hint))
                        },
                        singleLine = true,
                    )
                }
                Box(Modifier.weight(1f).fillMaxWidth().semantics { testTagsAsResourceId = true }) {
                    when {
                        page == Edition.NOTES -> notes()
                        books.isEmpty() -> EmptyLibraryCard(false, addBook)
                        current == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        page == Edition.HOME -> InkHome(current, recent, actions, select, thread)
                        page == Edition.PAPER -> PaperGrid(catalog, actions, sort, sortBy, select)
                        else -> MistList(catalog, actions, select)
                    }
                    opening?.let { target ->
                        OpeningBook(target, actions) {
                            opening = null
                            action(target, LibraryBookAction.OPEN)
                        }
                    }
                }
                EditionNavigation(page, select, notebook)
            }
        }
    }
}

@Composable
private fun Jacket(book: LocalBook, modifier: Modifier, actions: ReadingActions, interactive: Boolean = true) {
    val shape = RoundedCornerShape(6.dp)
    val cover = modifier.aspectRatio(.68f).shadow(5.dp, shape).clip(shape).background(Color(0xFF414B49))
    val tap = if (interactive) Modifier.semantics { contentDescription = book.title }.clickable { actions.open(book) } else Modifier
    DisposableEffect(book, actions.covers) {
        onDispose { actions.covers.remove(book) }
    }
    Box(
        cover.then(tap).onGloballyPositioned {
            val origin = it.positionInRoot()
            actions.covers[book] = Rect(origin.x, origin.y, origin.x + it.size.width, origin.y + it.size.height)
        },
        contentAlignment = Alignment.Center,
    ) {
        JacketImage(book)
    }
}

@Composable
private fun JacketImage(book: LocalBook) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (book.format) {
            "EPUB" -> LocalEpubCover(book.uri, book.offlineCopyUri, Modifier.fillMaxSize())
            "PDF" -> LocalPdfCover(book.uri, book.offlineCopyUri, Modifier.fillMaxSize())
            else -> Text(book.title, Modifier.padding(6.dp), color = Color.White, fontFamily = FontFamily.Serif, maxLines = 3)
        }
    }
}

@Composable
private fun OpeningBook(book: LocalBook, actions: ReadingActions, open: () -> Unit) {
    val source = remember(book) { actions.covers[book] }
    val progress = remember(book) { Animatable(0f) }
    var frame by remember(book) { mutableStateOf(Rect.Zero) }
    LaunchedEffect(book) {
        progress.animateTo(1f, tween(420))
        open()
    }
    Box(
        Modifier.fillMaxSize().onGloballyPositioned {
            val origin = it.positionInRoot()
            frame = Rect(origin.x, origin.y, origin.x + it.size.width, origin.y + it.size.height)
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value * .38f }.background(Color.Black))
        if (frame.width > 0f) {
            val sheet = Modifier.fillMaxWidth(.46f).aspectRatio(.68f)
            Box(
                sheet.graphicsLayer {
                    val t = progress.value
                    val start = source?.width?.div(size.width) ?: .8f
                    scaleX = start + (1f - start) * t
                    scaleY = scaleX
                    translationX = ((source?.center?.x ?: frame.center.x) - frame.center.x) * (1f - t) + size.width * .46f * t
                    translationY = ((source?.center?.y ?: frame.center.y) - frame.center.y) * (1f - t)
                    alpha = (t * 12f).coerceAtMost(1f)
                    shadowElevation = 12.dp.toPx() * t
                },
            ) {
                PaperLeaves(progress)
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val degrees = 158f * progress.value
                        transformOrigin = TransformOrigin(0f, .5f)
                        cameraDistance = size.width * 5f
                        rotationY = -degrees
                        alpha = ((90f - degrees) / 6f).coerceIn(0f, 1f)
                    }.clip(RoundedCornerShape(5.dp)).background(Color(0xFF414B49)),
                ) { JacketImage(book) }
            }
        }
    }
}

@Composable
private fun PaperLeaves(progress: Animatable<Float, *>) {
    val paper = Brush.horizontalGradient(listOf(Color(0xFFAD9778), Color(0xFFFFF9EA), Color(0xFFEADDC6)))
    Box(Modifier.fillMaxSize().background(paper))
    repeat(3) { index ->
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val degrees = (progress.value * 158f - index * 17f).coerceAtLeast(0f)
                transformOrigin = TransformOrigin(0f, .5f)
                cameraDistance = size.width * 5f
                rotationY = -degrees
                shadowElevation = 3.dp.toPx()
            }.background(paper),
        )
    }
}

@Composable
private fun ReadingMeter(book: LocalBook) {
    val progress = book.readProgress.coerceIn(0f, 1f)
    if (!progress.isFinite() || (progress * 100).roundToInt() == 0) return
    Text("${(progress * 100).roundToInt()}%", fontSize = 14.sp)
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}

@Composable
private fun InkHome(
    current: LocalBook,
    recent: List<LocalBook>,
    actions: ReadingActions,
    select: (Edition) -> Unit,
    thread: @Composable (LocalBook) -> Unit,
) {
    val rest = remember(recent, current) { recent.filterNot { it.id == current.id } }
    LazyColumn(Modifier.fillMaxSize().testTag("library_catalog"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            EditionLabel(R.string.edition_reading_now)
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BookTitle(current, featured = true)
                    ReadingMeter(current)
                    Button(onClick = { actions.open(current) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (current.lastOpenedAt == null) R.string.edition_open else R.string.edition_resume))
                    }
                }
                Jacket(current, Modifier.weight(1f), actions)
            }
            thread(current)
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
    }
}

@Composable
private fun ReadingRow(book: LocalBook, actions: ReadingActions) {
    Row(
        Modifier.fillMaxWidth().clickable { actions.open(book) }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Jacket(book, Modifier.width(58.dp), actions)
        Column(Modifier.weight(1f)) {
            BookTitle(book)
            ReadingMeter(book)
        }
        BookActions(book, actions.saving) { actions.dispatch(book, it) }
    }
}

@Composable
private fun GridBook(book: LocalBook, actions: ReadingActions, showActions: () -> Unit) {
    val title = displayDetails(book).first
    val menu = stringResource(R.string.edition_cover_menu, title)
    Column(
        Modifier.fillMaxWidth().combinedClickable(
            onClick = { actions.open(book) },
            onLongClickLabel = menu,
            onLongClick = showActions,
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Jacket(book, Modifier.fillMaxWidth(), actions, interactive = false)
        GridTitle(title, Modifier.fillMaxWidth())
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
        var limit by remember(books) { mutableIntStateOf(60) }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(books.subList(0, minOf(limit, books.size)), key = { it.id }) { book ->
                BookActions(
                    book = book,
                    savingBookUri = actions.saving,
                    trigger = { showActions -> GridBook(book, actions, showActions) },
                    onAction = { actions.dispatch(book, it) },
                )
            }
            if (limit < books.size) {
                item {
                    LaunchedEffect(limit) { limit += 60 }
                    CircularProgressIndicator()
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
