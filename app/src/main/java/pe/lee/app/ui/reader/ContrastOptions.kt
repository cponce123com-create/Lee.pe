@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package pe.lee.app.ui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.Color
import org.readium.r2.navigator.preferences.Theme
import pe.lee.app.R

internal fun contrasted(prefs: EpubPreferences, dark: Boolean) = prefs.copy(
    publisherStyles = false,
    theme = if (dark) Theme.DARK else Theme.LIGHT,
    textColor = Color(if (dark) android.graphics.Color.WHITE else android.graphics.Color.BLACK),
    backgroundColor = Color(if (dark) android.graphics.Color.BLACK else android.graphics.Color.WHITE),
)

@Composable
internal fun ContrastOptions(prefs: EpubPreferences, apply: (EpubPreferences) -> Unit) {
    Column {
        for (dark in listOf(false, true)) {
            TextButton(
                onClick = { apply(contrasted(prefs, dark)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(stringResource(if (dark) R.string.access_dark else R.string.access_light))
            }
        }
    }
}
