package pe.lee.app.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pe.lee.app.R

private val readerErrorBackground = Color(0xFF07111F)
private val readerErrorText = Color(0xFFD3DCEC)

@Composable
internal fun ReaderErrorScreen(title: String, message: String, onRetry: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(readerErrorBackground)
            .readerSafeDrawingInsets()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, textAlign = TextAlign.Center)
        if (message != title) Text(message, color = readerErrorText, textAlign = TextAlign.Center)
        Button(onClick = onRetry, modifier = Modifier.testTag("reader-retry")) {
            Text(stringResource(R.string.reader_retry))
        }
        Button(onClick = onBack, modifier = Modifier.testTag("reader-return")) {
            Text(stringResource(R.string.epub_back_to_library))
        }
    }
}
