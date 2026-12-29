package pe.lee.feature.audiobook

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pe.lee.app.ui.theme.LeePeTheme

class AudiobookActivity : ComponentActivity() {
    private val viewModel: AudiobookViewModel by viewModels()
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { record() }
    private val destination = registerForActivityResult(ActivityResultContracts.CreateDocument("audio/mp4")) { uri ->
        if (uri != null) viewModel.save(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val source = intent.data
        val project = intent.getStringExtra(EXTRA_PROJECT)?.let { AudiobookProject.withId(this, it) }
            ?: source?.let { AudiobookProject.of(this, intent.getStringExtra(EXTRA_BOOK) ?: it.toString()) }
        if (project == null) {
            finish()
            return
        }
        val title = intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.audiobook_title)
        viewModel.open(project, source, title, intent.getBooleanExtra(EXTRA_PDF, false))
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val recording by AudiobookService.recording.collectAsStateWithLifecycle()
            LaunchedEffect(recording) { if (recording is Recording.Finished) viewModel.recordingFinished() }
            LeePeTheme {
                AudiobookScreen(
                    state = state,
                    recording = recording.takeIf { it.concerns(viewModel.projectId) } ?: Recording.Idle,
                    busyElsewhere = recording is Recording.Running && !recording.concerns(viewModel.projectId),
                    actions = AudiobookActions(
                        close = ::finish,
                        choose = viewModel::choose,
                        download = viewModel::downloadVoices,
                        sample = viewModel.preview::toggle,
                        hear = viewModel.preview::hear,
                        create = ::askAndRecord,
                        pause = { AudiobookService.pause(this) },
                        save = { destination.launch(fileName(state.book?.title ?: title)) },
                    ),
                )
            }
        }
    }

    private fun askAndRecord() {
        if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.TIRAMISU
        ) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            record()
        }
    }

    /** Without the permission Android still allows the work; it only hides the progress notification. */
    private fun record() {
        viewModel.prepareRecording { project ->
            // Android rejects foreground work started from the background.
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) AudiobookService.start(this, project)
        }
    }

    override fun onStop() {
        viewModel.preview.stop()
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing) viewModel.discardIfSaved()
        super.onDestroy()
    }

    private fun fileName(title: String) =
        title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").trim().take(MAX_NAME).ifEmpty { "Audiolibro" } + ".m4b"

    companion object {
        internal const val EXTRA_PROJECT = "pe.lee.audiobook.PROJECT"
        private const val EXTRA_BOOK = "pe.lee.audiobook.BOOK"
        private const val EXTRA_TITLE = "pe.lee.audiobook.TITLE"
        private const val EXTRA_PDF = "pe.lee.audiobook.PDF"
        private const val MAX_NAME = 90

        /** [bookId] identifies the book even when it is read from its offline [copy]. */
        fun intent(context: Context, bookId: Uri, copy: Uri?, title: String, format: String): Intent =
            Intent(context, AudiobookActivity::class.java)
                .setData(copy ?: bookId)
                .putExtra(EXTRA_BOOK, bookId.toString())
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_PDF, format == "PDF")
    }
}

private fun Recording.concerns(projectId: String?): Boolean = when (this) {
    Recording.Idle -> false
    is Recording.Running -> this.projectId == projectId
    is Recording.Paused -> this.projectId == projectId
    is Recording.Finished -> this.projectId == projectId
}
