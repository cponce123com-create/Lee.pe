package pe.lee.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModelProvider
import pe.lee.app.data.local.OfflineBookStore
import pe.lee.app.ui.audio.AudioPlayerActivity
import pe.lee.app.ui.library.LibraryScreen
import pe.lee.app.ui.library.LibraryViewModel
import pe.lee.app.ui.reader.PdfReaderActivity
import pe.lee.app.ui.reader.ReaderActivity
import pe.lee.app.ui.theme.LeePeTheme
import pe.lee.feature.audiobook.AudiobookActivity

private val InkBackground = Color(0xFF141F24)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val transparent = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(transparent),
            navigationBarStyle = SystemBarStyle.dark(transparent),
        )
        val container = (application as LeePeApplication).container
        val libraryViewModel = ViewModelProvider(this, container.viewModelFactory)
            .get(LibraryViewModel::class.java)
        setContent {
            LeePeTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = InkBackground) {
                    LibraryScreen(
                        viewModel = libraryViewModel,
                        settings = container.settings,
                        backupRepository = container.backup,
                        onOpenBook = { uri, format, title, offlineCopyUri, locator ->
                            val activity: Class<*> = when (format) {
                                "Audio" -> AudioPlayerActivity::class.java
                                "PDF" -> PdfReaderActivity::class.java
                                else -> ReaderActivity::class.java
                            }
                            val titleExtra = when (format) {
                                "Audio" -> AudioPlayerActivity.EXTRA_TITLE
                                "PDF" -> PdfReaderActivity.EXTRA_TITLE
                                else -> ReaderActivity.EXTRA_TITLE
                            }
                            startActivity(
                                Intent(this, activity)
                                    .setData(uri)
                                    .putExtra(titleExtra, title)
                                    .putExtra(pe.lee.app.ui.reader.NOTEBOOK_LOCATOR, locator)
                                    .putExtra(OfflineBookStore.EXTRA_COPY_URI, offlineCopyUri?.toString()),
                            )
                        },
                        onCreateAudiobook = { uri, format, title, offlineCopyUri ->
                            startActivity(AudiobookActivity.intent(this, uri, offlineCopyUri, title, format))
                        },
                    )
                }
            }
        }
    }
}
