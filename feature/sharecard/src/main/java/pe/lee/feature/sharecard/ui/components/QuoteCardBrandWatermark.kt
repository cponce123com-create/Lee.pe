package pe.lee.feature.sharecard.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import pe.lee.feature.sharecard.R

/** Full Lee.pe artwork, kept legible against both light and dark quote backgrounds. */
@Composable
internal fun QuoteCardBrandWatermark(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(R.drawable.leepe_brand_logo),
            contentDescription = stringResource(R.string.share_card_brand),
            modifier = Modifier.aspectRatio(1f, matchHeightConstraintsFirst = true),
            contentScale = ContentScale.Fit,
        )
        Text(" Lee.pe", fontSize = 10.sp, maxLines = 1)
    }
}
