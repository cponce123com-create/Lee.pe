@file:Suppress("MagicNumber")

package pe.lee.app.ui.library

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@Composable
internal fun JacketImage(book: LocalBook, ready: (Bitmap?) -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (book.format) {
            "EPUB" -> LocalEpubCover(book.uri, book.offlineCopyUri, Modifier.fillMaxSize(), ready)
            "PDF" -> LocalPdfCover(book.uri, book.offlineCopyUri, Modifier.fillMaxSize(), ready)
            else -> Text(book.title, Modifier.padding(6.dp), color = Color.White, fontFamily = FontFamily.Serif, maxLines = 3)
        }
    }
}

internal class CoverSource {
    var image: Bitmap? = null
    var bounds = Rect.Zero
    val available get() = image?.isRecycled == false && bounds.width > 0f && bounds.height > 0f
}

@Composable
internal fun OpeningBook(book: LocalBook, source: CoverSource?, open: () -> Unit) {
    val bitmap = remember(book) { source?.image }
    val bounds = remember(book) { source?.bounds ?: Rect.Zero }
    val progress = remember(book) { Animatable(0f) }
    var frame by remember(book) { mutableStateOf(Rect.Zero) }
    LaunchedEffect(book) {
        if (bitmap != null && !bitmap.isRecycled && bounds.width > 0f) {
            progress.animateTo(1f, tween(340))
        }
        open()
    }
    if (bitmap == null || bitmap.isRecycled) return
    Box(
        Modifier.fillMaxSize().onGloballyPositioned {
            val origin = it.positionInRoot()
            frame = Rect(origin.x, origin.y, origin.x + it.size.width, origin.y + it.size.height)
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value * .42f }.background(Color.Black))
        if (bounds.overlaps(frame)) {
            val ratio = bitmap.width.toFloat() / bitmap.height
            val sourceWidth = minOf(bounds.width, bounds.height * ratio)
            val fitted = Rect(bounds.center.x - sourceWidth / 2, bounds.top, bounds.center.x + sourceWidth / 2, bounds.bottom)
            val sheet = Modifier.fillMaxWidth(.82f).aspectRatio(ratio)
            Box(
                sheet.graphicsLayer {
                    val pose = openingPose(fitted, frame, size.width, progress.value)
                    scaleX = pose.scale
                    scaleY = pose.scale
                    translationX = pose.x
                    translationY = pose.y
                    alpha = pose.opacity
                    shadowElevation = pose.shadow.dp.toPx()
                },
            ) {
                CoverPanel(bitmap, progress.value)
            }
        }
    }
}

@Composable
internal fun CoverPanel(bitmap: Bitmap, fraction: Float) {
    val shape = RoundedCornerShape(4.dp)
    val light = Brush.horizontalGradient(listOf(Color(0x66000000), Color.Transparent, Color(0x22FFFFFF)))
    val depth = fraction * 5f
    repeat(3) { index ->
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(0f, .5f)
                cameraDistance = size.width * 4f
                rotationY = -leafAngle(fraction, 2 - index)
                translationX = (depth * (3 - index)).dp.toPx()
                alpha = fraction
            }.background(if (index == 1) Color(0xFFA79676) else Color(0xFFF6ECD5), shape),
        )
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            transformOrigin = TransformOrigin(0f, .5f)
            cameraDistance = size.width * 4f
            rotationY = -leafAngle(fraction, 0)
            alpha = frontOpacity(-rotationY)
            shadowElevation = 8.dp.toPx() * fraction
        }.clip(shape),
    ) {
        Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = fraction }.background(light))
    }
}
