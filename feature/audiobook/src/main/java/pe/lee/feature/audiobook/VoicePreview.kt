package pe.lee.feature.audiobook

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pe.lee.core.domain.audiobook.NarrationLine
import pe.lee.core.domain.audiobook.NarrationRole
import pe.lee.core.domain.audiobook.NarrationScript
import pe.lee.core.domain.audiobook.Pronunciation

/** Lets the reader hear the voices and the corrected words before recording. */
internal class VoicePreview(
    private val context: Context,
    private val scope: CoroutineScope,
    private val ui: MutableStateFlow<AudiobookUiState>,
) {
    private var sample: Job? = null

    fun toggle() {
        val choices = ui.value.choices
        val chapter = ui.value.choices?.selected?.minOrNull()?.let { ui.value.book?.chapters?.get(it) }
        if (sample?.isActive == true || choices == null || chapter == null) {
            stop()
            return
        }
        play(choices, NarrationScript.of(chapter, oneVoice = choices.cast.dialogue == null))
    }

    /** Reads a sentence of the book with the word, because the voice stumbles over a loose one. */
    fun hear(word: String, spoken: String) {
        val book = ui.value.book
        val choices = ui.value.choices
        if (sample?.isActive == true || book == null || choices == null) {
            stop()
            return
        }
        val chapters = choices.selected.sorted().mapNotNull(book.chapters::getOrNull)
        val words = if (spoken.isBlank()) choices.words else choices.words + (Pronunciation.key(word) to spoken)
        val line = NarrationLine(Pronunciation.example(chapters, word), NarrationRole.NARRATOR, 0)
        play(choices.copy(words = words), listOf(line))
    }

    private fun play(choices: ProjectChoices, lines: List<NarrationLine>) {
        ui.update { it.copy(sampling = true, error = null) }
        sample = scope.launch(Dispatchers.Default) {
            val outcome = runCatching { VoiceSample.play(context, choices.cast, lines, choices.words) }
            val failure = outcome.exceptionOrNull()?.takeIf { it !is CancellationException }
            failure?.let { android.util.Log.e("LeePeAudiobook", "Sample failed (${it.javaClass.simpleName}: ${it.message})") }
            ui.update { it.copy(sampling = false, error = if (failure != null) R.string.audiobook_error_voice else it.error) }
        }
    }

    fun stop() = sample?.cancel() ?: Unit
}
