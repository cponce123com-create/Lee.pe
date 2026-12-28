package pe.lee.feature.audiobook

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import pe.lee.core.domain.audiobook.AudiobookTags
import pe.lee.core.domain.audiobook.BookChapter
import pe.lee.core.domain.audiobook.ChapterMark
import pe.lee.core.domain.audiobook.Mp4Chapters
import pe.lee.core.domain.audiobook.NarrationScript
import pe.lee.core.domain.audiobook.SpeechAudio

/** Narrates a project line by line. Stopping at any point loses, at most, the line in progress. */
internal class AudiobookMaker(
    private val project: AudiobookProject,
    private val voiceNote: String,
    private val speak: (text: String, voice: Int, words: Map<String, String>) -> ShortArray,
    private val isActive: () -> Boolean,
    private val onProgress: (chapter: String, fraction: Float) -> Unit,
) {
    fun run(): File {
        val book = checkNotNull(project.book()) { "Missing book" }
        val choices = checkNotNull(project.choices()) { "Missing choices" }
        val selected = choices.selected.sorted().filter { it in book.chapters.indices }
        check(selected.isNotEmpty()) { "Nothing to narrate" }
        val total = selected.sumOf { book.chapters[it].characters }.coerceAtLeast(1).toFloat()
        var done = 0
        selected.forEach { index ->
            val chapter = book.chapters[index]
            if (!project.chapterAudio(index).exists()) {
                narrate(index, chapter, choices) { characters -> onProgress(chapter.title, (done + characters) / total) }
            }
            done += chapter.characters
            onProgress(chapter.title, done / total)
        }
        return assemble(book, selected)
    }

    private fun narrate(index: Int, chapter: BookChapter, choices: ProjectChoices, onCharacters: (Int) -> Unit) {
        val lines = NarrationScript.of(chapter, oneVoice = choices.cast.dialogue == null)
        val draft = project.chapterDraft(index)
        val checkpoint = project.checkpoint(index)
        RandomAccessFile(draft, "rw").use { audio ->
            val first = resume(audio, checkpoint)
            var characters = lines.take(first).sumOf { it.text.length }
            lines.drop(first).forEachIndexed { offset, line ->
                if (!isActive()) throw InterruptedException()
                audio.write(bytes(speak(line.text, choices.cast.voice(line.role), choices.words)))
                audio.write(bytes(SpeechAudio.silence(line.pauseMs, VoiceEngine.SAMPLE_RATE)))
                checkpoint.writeText("${first + offset + 1} ${audio.filePointer} $SCRIPT_VERSION")
                characters += line.text.length
                onCharacters(characters.coerceAtMost(chapter.characters))
            }
        }
        AudioFiles.encode(draft, project.chapterAudio(index), VoiceEngine.SAMPLE_RATE, isActive)
        draft.delete()
        checkpoint.delete()
    }

    /** Drops whatever was written after the last complete line. */
    private fun resume(audio: RandomAccessFile, checkpoint: File): Int {
        val saved = runCatching { checkpoint.readText().split(' ') }.getOrNull()
        val line = saved?.getOrNull(0)?.toIntOrNull() ?: 0
        val length = saved?.getOrNull(1)?.toLongOrNull() ?: 0L
        val valid = saved?.getOrNull(2) == SCRIPT_VERSION && line > 0 && length in 1..audio.length()
        audio.setLength(if (valid) length else 0L)
        audio.seek(audio.length())
        return if (valid) line else 0
    }

    private fun bytes(samples: ShortArray): ByteArray {
        val buffer = ByteBuffer.allocate(samples.size * Short.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        buffer.asShortBuffer().put(samples)
        return buffer.array()
    }

    private fun assemble(book: ProjectBook, selected: List<Int>): File {
        val partial = File(project.folder, "audiobook.part")
        val starts = AudioFiles.join(selected.map(project::chapterAudio), partial, VoiceEngine.SAMPLE_RATE, isActive)
        Mp4Chapters.write(
            partial,
            starts.zip(selected) { start, index -> ChapterMark(start, book.chapters[index].title) },
            AudiobookTags(book.title, book.author, voiceNote, project.cover.takeIf { it.exists() }?.readBytes()),
        )
        check(partial.renameTo(project.result)) { "Could not store the audiobook" }
        return project.result
    }

    private companion object {
        /** Changes whenever a chapter is divided into different lines: the old position would skip or repeat text. */
        const val SCRIPT_VERSION = "2"
    }
}
