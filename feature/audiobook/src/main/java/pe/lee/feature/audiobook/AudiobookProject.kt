package pe.lee.feature.audiobook

import android.content.Context
import java.io.File
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject
import pe.lee.core.domain.audiobook.BookChapter
import pe.lee.core.domain.audiobook.BookParagraph
import pe.lee.core.domain.audiobook.NarrationRole
import pe.lee.core.domain.audiobook.ParagraphKind
import pe.lee.core.domain.audiobook.Pronunciation

/** [dialogue] is null when the narrator also says the dialogue. */
internal data class VoiceCast(val narrator: Int, val quotes: Int, val dialogue: Int?) {
    fun voice(role: NarrationRole): Int = when (role) {
        NarrationRole.NARRATOR -> narrator
        NarrationRole.QUOTE -> quotes
        NarrationRole.DIALOGUE -> dialogue ?: narrator
    }
}

internal data class ProjectBook(val title: String, val author: String?, val chapters: List<BookChapter>)

/** [words] holds how the reader wants some words to sound, by [Pronunciation.key]. */
internal data class ProjectChoices(val cast: VoiceCast, val selected: Set<Int>, val words: Map<String, String> = emptyMap())

/** An audiobook in progress. It lives in private storage so the work survives closing the app. */
internal class AudiobookProject(val folder: File) {
    val id: String = folder.name
    val cover = File(folder, "cover.jpg")
    val result = File(folder, "audiobook.m4b")
    private val bookFile = File(folder, "book.json")
    private val choicesFile = File(folder, "choices.json")

    fun chapterAudio(index: Int) = File(folder, "chapter-$index.m4a")

    fun chapterDraft(index: Int) = File(folder, "chapter-$index.pcm")

    fun checkpoint(index: Int) = File(folder, "chapter-$index.pos")

    fun book(): ProjectBook? = runCatching { ProjectJson.book(JSONObject(bookFile.readText())) }.getOrNull()

    fun choices(): ProjectChoices? = runCatching { ProjectJson.choices(JSONObject(choicesFile.readText())) }.getOrNull()

    fun create(book: ProjectBook, coverBytes: ByteArray?) {
        folder.deleteRecursively()
        folder.mkdirs()
        coverBytes?.let(cover::writeBytes)
        write(bookFile, ProjectJson.of(book).toString())
    }

    /** A new voice invalidates what was recorded; a corrected word, only the chapters that mention it. */
    fun choose(choices: ProjectChoices) {
        val previous = choices()
        if (previous == choices) return
        if (previous?.cast != choices.cast) {
            folder.listFiles { file -> file.name.startsWith("chapter-") }?.forEach { it.delete() }
        } else {
            forget(previous.words.changes(choices.words))
        }
        result.delete()
        write(choicesFile, ProjectJson.of(choices).toString())
    }

    private fun forget(words: Set<String>) {
        if (words.isEmpty()) return
        book()?.chapters?.forEachIndexed { index, chapter ->
            if (Pronunciation.mentions(chapter, words)) {
                listOf(chapterAudio(index), chapterDraft(index), checkpoint(index)).forEach {
                    it.delete()
                }
            }
        }
    }

    private fun Map<String, String>.changes(other: Map<String, String>) = (keys + other.keys).filter { this[it] != other[it] }.toSet()

    fun delete() = folder.deleteRecursively()

    private fun write(file: File, text: String) {
        val partial = File(file.path + ".part")
        partial.writeText(text)
        check(partial.renameTo(file)) { "Could not store ${file.name}" }
    }

    companion object {
        private const val ID_LENGTH = 24

        fun of(context: Context, bookUri: String): AudiobookProject {
            val digest = MessageDigest.getInstance("SHA-256").digest(bookUri.toByteArray())
            return withId(context, digest.joinToString("") { "%02x".format(it) }.take(ID_LENGTH))
        }

        fun withId(context: Context, id: String) = AudiobookProject(File(context.filesDir, "audiobooks/$id"))
    }
}

internal object ProjectJson {
    private const val NO_VOICE = -1

    fun of(book: ProjectBook): JSONObject = JSONObject()
        .put("title", book.title)
        .put("author", book.author.orEmpty())
        .put("chapters", JSONArray(book.chapters.map(::of)))

    private fun of(chapter: BookChapter): JSONObject = JSONObject()
        .put("title", chapter.title)
        .put("paragraphs", JSONArray(chapter.paragraphs.map { JSONArray(listOf(it.kind.name, it.text)) }))

    fun book(json: JSONObject) = ProjectBook(
        title = json.getString("title"),
        author = json.getString("author").ifEmpty { null },
        chapters = json.getJSONArray("chapters").let { list -> List(list.length()) { chapter(list.getJSONObject(it)) } },
    )

    private fun chapter(json: JSONObject): BookChapter {
        val paragraphs = json.getJSONArray("paragraphs")
        return BookChapter(
            json.getString("title"),
            List(paragraphs.length()) { index ->
                val item = paragraphs.getJSONArray(index)
                BookParagraph(item.getString(1), ParagraphKind.valueOf(item.getString(0)))
            },
        )
    }

    fun of(choices: ProjectChoices): JSONObject = JSONObject()
        .put("narrator", choices.cast.narrator)
        .put("quotes", choices.cast.quotes)
        .put("dialogue", choices.cast.dialogue ?: NO_VOICE)
        .put("selected", JSONArray(choices.selected.sorted()))
        .put("words", JSONObject(choices.words))

    fun choices(json: JSONObject) = ProjectChoices(
        cast = VoiceCast(json.getInt("narrator"), json.getInt("quotes"), json.getInt("dialogue").takeIf { it != NO_VOICE }),
        selected = json.getJSONArray("selected").let { list -> List(list.length()) { list.getInt(it) }.toSet() },
        words = json.optJSONObject("words")?.let { words -> words.keys().asSequence().associateWith(words::getString) }.orEmpty(),
    )
}
