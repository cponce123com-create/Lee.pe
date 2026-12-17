@file:Suppress("MagicNumber")

package pe.lee.app.ui.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@Composable
internal fun JacketImage(book: LocalBook) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (book.format) {
            "EPUB" -> LocalEpubCover(book.uri, book.offlineCopyUri, Modifier.fillMaxSize())
            "PDF" -> LocalPdfCover(book.uri, book.offlineCopyUri, Modifier.fillMaxSize())
            else -> Text(book.title, Modifier.padding(6.dp), color = Color.White, fontFamily = FontFamily.Serif, maxLines = 3)
        }
    }
}

@Composable
internal fun OpeningBook(book: LocalBook, bounds: Rect?, open: () -> Unit) {
    val source = remember(book) { bounds }
    val progress = remember(book) { Animatable(0f) }
    var frame by remember(book) { mutableStateOf(Rect.Zero) }
    LaunchedEffect(book) {
        progress.animateTo(1f, tween(420))
        open()
    }
    Box(
        Modifier.fillMaxSize().onGloballyPositioned {
            val origin = it.positionInRoot()
            frame = Rect(origin.x, origin.y, origin.x + it.size.width, origin.y + it.size.height)
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value * .38f }.background(Color.Black))
        if (frame.width > 0f) {
            val sheet = Modifier.fillMaxWidth(.46f).aspectRatio(.68f)
            Box(
                sheet.graphicsLayer {
                    val t = progress.value
                    val start = source?.width?.div(size.width) ?: .8f
                    scaleX = start + (1f - start) * t
                    scaleY = scaleX
                    translationX = ((source?.center?.x ?: frame.center.x) - frame.center.x) * (1f - t) + size.width * .46f * t
                    translationY = ((source?.center?.y ?: frame.center.y) - frame.center.y) * (1f - t)
                    alpha = (t * 12f).coerceAtMost(1f)
                    shadowElevation = 12.dp.toPx() * t
                },
            ) {
                PaperLeaves(progress)
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val degrees = 158f * progress.value
                        transformOrigin = TransformOrigin(0f, .5f)
                        cameraDistance = size.width * 5f
                        rotationY = -degrees
                        alpha = ((90f - degrees) / 6f).coerceIn(0f, 1f)
                    }.clip(RoundedCornerShape(5.dp)).background(Color(0xFF414B49)),
                ) { JacketImage(book) }
            }
        }
    }
}

@Composable
private fun PaperLeaves(progress: Animatable<Float, *>) {
    val paper = Brush.horizontalGradient(listOf(Color(0xFFAD9778), Color(0xFFFFF9EA), Color(0xFFEADDC6)))
    Box(Modifier.fillMaxSize().background(paper))
    repeat(3) { index ->
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val degrees = (progress.value * 158f - index * 17f).coerceAtLeast(0f)
                transformOrigin = TransformOrigin(0f, .5f)
                cameraDistance = size.width * 5f
                rotationY = -degrees
                shadowElevation = 3.dp.toPx()
            }.background(paper),
        )
    }
}
