package pe.lee.feature.audiobook

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pe.lee.core.domain.audiobook.NarrationScript

/** Implemented by the application, which owns the library. */
interface AudiobookHost {
    suspend fun addAudiobook(uri: Uri, title: String)
}

internal data class AudiobookUiState(
    val book: ProjectBook? = null,
    val choices: ProjectChoices? = null,
    val reading: Float? = null,
    val voicesReady: Boolean = false,
    val downloading: Float? = null,
    val sampling: Boolean = false,
    val finished: Boolean = false,
    val saving: Boolean = false,
    val savedUri: Uri? = null,
    val error: Int? = null,
)

internal class AudiobookViewModel(application: Application) : AndroidViewModel(application) {
    private val ui = MutableStateFlow(AudiobookUiState(voicesReady = VoicePack.isReady(application)))
    val state: StateFlow<AudiobookUiState> = ui.asStateFlow()
    private var project: AudiobookProject? = null
    private var sample: Job? = null
    private var work: Job? = null
    val projectId: String? get() = project?.id

    fun open(source: AudiobookProject, uri: Uri?, title: String, pdf: Boolean) {
        if (project != null) return
        project = source
        ui.update { it.copy(reading = 0f) }
        attempt(R.string.audiobook_error_reading) {
            val book = withContext(Dispatchers.IO) {
                source.book() ?: BookTextReader.read(getApplication(), requireNotNull(uri), pdf) { fraction ->
                    ui.update { it.copy(reading = fraction) }
                }.let { text -> ProjectBook(title, text.author, text.chapters).also { source.create(it, text.cover) } }
            }
            val choices = source.choices() ?: ProjectChoices(
                VoiceCast(VoicePack.DEFAULT_NARRATOR, VoicePack.DEFAULT_QUOTES, dialogue = null),
                book.chapters.indices.filter { book.chapters[it].isNarrative }.ifEmpty { book.chapters.indices }.toSet(),
            )
            ui.update { it.copy(book = book, choices = choices, reading = null, finished = source.result.exists()) }
        }
    }

    fun choose(choices: ProjectChoices) {
        stopSample()
        ui.update { it.copy(choices = choices, finished = false, savedUri = null) }
    }

    fun downloadVoices() {
        if (work?.isActive == true) return
        ui.update { it.copy(downloading = 0f, error = null) }
        attempt(R.string.audiobook_error_download) {
            VoicePack.download(getApplication()) { fraction -> ui.update { it.copy(downloading = fraction) } }
            ui.update { it.copy(downloading = null, voicesReady = true) }
        }
    }

    /** Saves the choices before handing the work to the service. */
    fun prepareRecording(start: (projectId: String) -> Unit) {
        val choices = ui.value.choices
        val source = project
        if (choices == null || source == null || work?.isActive == true) return
        stopSample()
        ui.update { it.copy(error = null) }
        attempt(R.string.audiobook_error_voice) {
            withContext(Dispatchers.IO) { AudiobookService.files.withLock { source.choose(choices) } }
            start(source.id)
        }
    }

    fun recordingFinished() = ui.update { it.copy(finished = project?.result?.exists() == true) }

    fun toggleSample() {
        val cast = ui.value.choices?.cast
        val chapter = ui.value.choices?.selected?.minOrNull()?.let { ui.value.book?.chapters?.get(it) }
        if (sample?.isActive == true || cast == null || chapter == null) {
            stopSample()
            return
        }
        ui.update { it.copy(sampling = true, error = null) }
        sample = viewModelScope.launch(Dispatchers.Default) {
            val outcome = runCatching { VoiceSample.play(getApplication(), cast, NarrationScript.of(chapter)) }
            val failed = outcome.exceptionOrNull().let { it != null && it !is CancellationException }
            ui.update { it.copy(sampling = false, error = if (failed) R.string.audiobook_error_voice else it.error) }
        }
    }

    fun stopSample() = sample?.cancel() ?: Unit

    fun save(target: Uri) {
        val source = project ?: return
        val title = ui.value.book?.title ?: return
        ui.update { it.copy(saving = true, error = null) }
        attempt(R.string.audiobook_error_saving) {
            withContext(Dispatchers.IO) {
                val resolver = getApplication<Application>().contentResolver
                val output = resolver.openOutputStream(target, "wt") ?: throw IOException("The destination is not available")
                output.use { stream -> source.result.inputStream().use { it.copyTo(stream) } }
                resolver.takePersistableUriPermission(target, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            (getApplication<Application>() as AudiobookHost).addAudiobook(target, title)
            ui.update { it.copy(saving = false, savedUri = target) }
        }
    }

    /** Frees the space used by the project once the audiobook is in the library. */
    fun discardIfSaved() {
        if (ui.value.savedUri != null) project?.delete()
    }

    private fun attempt(message: Int, block: suspend () -> Unit) {
        work = viewModelScope.launch {
            val error = runCatching { block() }.exceptionOrNull() ?: return@launch
            if (error is CancellationException) throw error
            android.util.Log.e("LeePeAudiobook", "Operation failed (${error.javaClass.simpleName}: ${error.message})")
            val shown = if (error is InsufficientSpaceException) R.string.audiobook_error_space else message
            ui.update { it.copy(reading = null, downloading = null, saving = false, error = shown) }
        }
    }

    override fun onCleared() = stopSample()
}
