@file:Suppress("MagicNumber")

package pe.lee.app.ui.library

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.data.repository.SettingsRepository.Store
import pe.lee.feature.library.R

private enum class ClubPost(val label: Int, val template: Int) {
    INVITE(R.string.discover_invite, R.string.discover_msg_invite),
    RECOMMEND(R.string.discover_recommend, R.string.discover_msg_recommend),
    POLL(R.string.discover_poll, R.string.discover_msg_poll),
    DEBATE(R.string.discover_debate, R.string.discover_msg_debate),
    REVIEW(R.string.discover_review, R.string.discover_msg_review),
    CHALLENGE(R.string.discover_challenge, R.string.discover_msg_challenge),
}

internal fun weekRead(keys: List<String>, today: LocalDate): Int {
    val days = keys.toHashSet()
    return (0L..6L).count { today.minusDays(it).toString() in days }
}

@Composable
private fun ClubNumbers(max: Int, current: Int, change: (Int) -> Unit) {
    LazyRow {
        items(max) { index ->
            val option = index + 1
            FilterChip(current == option, { change(option) }, { Text(option.toString()) }, Modifier.padding(end = 6.dp))
        }
    }
}

@Composable
private fun ClubBooks(books: List<LocalBook>, selected: String?, change: (String) -> Unit) {
    LazyRow {
        items(books, key = { it.id }) { book ->
            FilterChip(
                selected = book.id == selected,
                onClick = { change(book.id) },
                label = { Text(book.title.take(80)) },
                modifier = Modifier.padding(end = 6.dp),
            )
        }
    }
}

@Composable
internal fun ReadingClub(books: List<LocalBook>, hidden: Set<String>, viewModel: LibraryViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val settings = remember(context) { SettingsRepository(context) }
    val visible = remember(books, hidden) { books.filterNot { it.id in hidden } }
    var goal by remember { mutableIntStateOf(settings.getInt(Store.LIBRARY, "club.goal", 3).coerceIn(1, 7)) }
    val keys = rememberLibraryReadingState(viewModel).dayKeys
    val today = LocalDate.now()
    val count = remember(keys, today) { weekRead(keys, today) }
    val streak = remember(keys, today) { streakThrough(keys, today) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val book = visible.firstOrNull { it.id == selected }
    DiscoveryPanel(R.string.discover_club, close) {
        LazyColumn {
            item {
                Text(stringResource(R.string.discover_goal, count, goal))
                ClubNumbers(7, goal) {
                    goal = it
                    settings.apply(Store.LIBRARY) { putInt("club.goal", it) }
                }
                Text(stringResource(R.string.discover_streak, streak))
                Text(stringResource(R.string.discover_pick), style = MaterialTheme.typography.titleMedium)
                ClubBooks(visible, selected) { selected = it }
                TextButton(onClick = {
                    context.openExternal(Intent(Intent.ACTION_VIEW, Uri.parse("$EDITORIAL/catalogo")))
                }) { Text(stringResource(R.string.discover_catalog)) }
            }
            if (book != null) item(key = book.id) { ClubDraft(book, visible, goal) }
        }
    }
}

@Composable
private fun ClubDraft(book: LocalBook, books: List<LocalBook>, goal: Int) {
    var post by rememberSaveable { mutableStateOf(ClubPost.INVITE) }
    var second by rememberSaveable { mutableStateOf<String?>(null) }
    var stars by rememberSaveable { mutableIntStateOf(4) }
    var body by rememberSaveable(post) { mutableStateOf("") }
    LazyRow {
        items(ClubPost.entries) { option ->
            FilterChip(post == option, { post = option }, { Text(stringResource(option.label)) }, Modifier.padding(end = 6.dp))
        }
    }
    val other = books.firstOrNull { it.id == second && it.id != book.id }
    if (post == ClubPost.POLL) {
        Text(stringResource(R.string.discover_second))
        ClubBooks(remember(books, book) { books.filterNot { it.id == book.id } }, second) { second = it }
    }
    if (post == ClubPost.REVIEW) {
        Text(stringResource(R.string.discover_stars, stars))
        ClubNumbers(5, stars) { stars = it }
    }
    val title = book.title.take(240)
    val start = when (post) {
        ClubPost.POLL -> other?.let { stringResource(post.template, title, it.title.take(240)) }
        ClubPost.REVIEW -> stringResource(post.template, title, stars)
        ClubPost.CHALLENGE -> stringResource(post.template, title, goal)
        else -> stringResource(post.template, title)
    }
    OutlinedTextField(body, { body = it.take(2000) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.discover_comment)) })
    if (start != null) ClubPreview(listOf(start, body.trim()).filter { it.isNotEmpty() }.joinToString("\n\n"))
}

@Composable
private fun ClubPreview(draft: String) {
    var alias by rememberSaveable { mutableStateOf("") }
    var stamp by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = alias,
        onValueChange = { alias = it.take(60) },
        label = { Text(stringResource(R.string.discover_alias)) },
        singleLine = true,
    )
    InputChip(stamp, { stamp = !stamp }, { Text(stringResource(R.string.discover_stamp)) })
    val message = signedPost(draft, alias, stamp)
    val context = LocalContext.current
    Text(stringResource(R.string.discover_preview), style = MaterialTheme.typography.labelLarge)
    Text(message)
    TextButton(onClick = {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
        context.openExternal(Intent.createChooser(send, null))
    }) { Text(stringResource(R.string.discover_send)) }
    WritingHandoff(message)
}

internal fun signedPost(draft: String, alias: String, stamp: Boolean): String = buildString {
    append(draft)
    val name = alias.lineSequence().first().trim().take(60)
    if (name.isNotEmpty()) append("\n— ").append(name)
    if (stamp) append("\n📖 Lee.pe")
}
