package pe.lee.app.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

private const val PAGE_RATIO = .75f

// Large windows and split screen can override the activity orientation.
@Composable
internal fun PortraitPage(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF141616)), contentAlignment = Alignment.Center) {
        val pageWidth = if (maxWidth > maxHeight) maxHeight * PAGE_RATIO else maxWidth
        Box(Modifier.width(pageWidth).fillMaxHeight()) { content() }
    }
}
