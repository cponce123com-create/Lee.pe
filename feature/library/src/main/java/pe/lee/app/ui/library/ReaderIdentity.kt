@file:Suppress("MagicNumber")

package pe.lee.app.ui.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.data.repository.SettingsRepository.Store
import pe.lee.feature.library.R

@Composable
internal fun RavenGreeting(title: String?) {
    val context = LocalContext.current
    val prefs = remember { SettingsRepository(context) }
    var first by remember { mutableStateOf(!prefs.contains(Store.LIBRARY, "raven.welcome")) }
    var dismissed by remember { mutableStateOf<String?>(null) }
    if (!first && (title == null || dismissed == title)) return
    val scale = remember { Animatable(.75f) }
    LaunchedEffect(title) { scale.animateTo(1f, tween(280)) }
    fun close() {
        prefs.apply(Store.LIBRARY) { putBoolean("raven.welcome", true) }
        first = false
        dismissed = title
    }
    AlertDialog(
        onDismissRequest = ::close,
        icon = {
            Image(
                painterResource(R.drawable.leepe_logo),
                null,
                Modifier.size(72.dp).graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                },
            )
        },
        title = { Text(if (title == null) stringResource(R.string.lit_hi) else stringResource(R.string.lit_done, title)) },
        confirmButton = { TextButton(onClick = ::close) { Text(stringResource(R.string.action_close)) } },
    )
}

@Composable
internal fun BookmarkBadge(id: String, expanded: Boolean) {
    val context = LocalContext.current
    val prefs = remember { SettingsRepository(context) }
    val key = "badge.$id"
    var badge by remember(id) { mutableStateOf(prefs.getString(Store.LIBRARY, key)) }
    if (!expanded) {
        badge?.let { Text(it) }
        return
    }
    Row {
        for (symbol in listOf("★", "♥", "⚑", "✎")) {
            TextButton(onClick = {
                badge = symbol
                prefs.apply(Store.LIBRARY) { putString(key, symbol) }
            }) { Text(if (badge == symbol) "✓ $symbol" else symbol) }
        }
    }
}
