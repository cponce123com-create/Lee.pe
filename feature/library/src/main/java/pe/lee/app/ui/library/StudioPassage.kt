package pe.lee.app.ui.library

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import pe.lee.feature.sharecard.navigation.ShareCardArgs
import pe.lee.feature.sharecard.navigation.shareCardIntent

@Composable
internal fun StudioPassage(quote: String, title: String, id: String) {
    val context = LocalContext.current
    if (quote.isBlank()) return
    TextButton(onClick = {
        context.startActivity(shareCardIntent(context, ShareCardArgs(quote, id, title, "")))
    }) { Text("Lee.pe Studio") }
}
