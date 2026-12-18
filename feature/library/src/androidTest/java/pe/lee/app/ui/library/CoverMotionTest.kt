package pe.lee.app.ui.library

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CoverMotionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun visibleCoverSurvivesEveryStageOfTheTurn() {
        val book = Bitmap.createBitmap(320, 480, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(book)
        canvas.drawColor(Color.rgb(24, 72, 78))
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        ink.textSize = 32f
        canvas.drawText("LA ORILLA", 42f, 96f, ink)
        canvas.drawCircle(160f, 250f, 70f, ink)
        val fraction = mutableFloatStateOf(0f)
        compose.setContent {
            Box(
                Modifier.size(232.dp, 300.dp).background(androidx.compose.ui.graphics.Color.LightGray).testTag("panel"),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(160.dp, 240.dp)) { CoverPanel(book, fraction.floatValue) }
            }
        }
        repeat(12) { step ->
            compose.runOnIdle { fraction.floatValue = step / 11f }
            val shot = compose.onNodeWithTag("panel").captureToImage().asAndroidBitmap()
            val image = shot.copy(Bitmap.Config.ARGB_8888, false)
            val pixel = image.getPixel(image.width / 4, image.height / 2)
            assertTrue("step=$step", Color.blue(pixel) > Color.red(pixel))
            if (Build.VERSION.SDK_INT >= 35) saveFrame(image, step)
        }
    }

    @androidx.annotation.RequiresApi(35)
    private fun saveFrame(image: Bitmap, step: Int) {
        val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "cover-step-$step.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/LeepeUiPreview")
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        resolver.openOutputStream(uri)?.use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
