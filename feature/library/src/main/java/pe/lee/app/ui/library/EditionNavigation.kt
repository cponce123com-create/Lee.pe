@file:Suppress("MagicNumber")

package pe.lee.app.ui.library

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import pe.lee.feature.library.R

private val ink = darkColorScheme(
    surface = Color(0xFF141F24),
    onSurface = Color(0xFFF6ECDC),
    primary = Color(0xFFB9CF97),
    onPrimary = Color(0xFF152316),
    surfaceVariant = Color(0xFF404B4B),
    onSurfaceVariant = Color(0xFFCBCBC0),
    outlineVariant = Color(0xFF465052),
)
private val paper = lightColorScheme(
    surface = Color(0xFFECE2D3),
    onSurface = Color(0xFF282420),
    primary = Color(0xFF435A33),
    surfaceVariant = Color(0xFFD9CEBE),
    onSurfaceVariant = Color(0xFF524C43),
    outlineVariant = Color(0xFFC7BBAA),
)
private val mist = ink.copy(surface = Color(0xFF303536), surfaceVariant = Color(0xFF505657))

internal fun editionPalette(page: Edition) = when (page) {
    Edition.PAPER -> paper
    Edition.MIST -> mist
    else -> ink
}

@Composable
internal fun EditionBars(page: Edition) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    SideEffect {
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = page == Edition.PAPER
        bars.isAppearanceLightNavigationBars = page == Edition.PAPER
    }
}

@Composable
internal fun EditionLabel(label: Int) {
    Text(
        stringResource(label),
        color = MaterialTheme.colorScheme.primary,
        fontSize = 12.sp,
        letterSpacing = 2.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

@Composable
internal fun EditionNavigation(page: Edition, select: (Edition) -> Unit, notebook: () -> Unit) {
    HorizontalDivider()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
        Destination(R.string.edition_home, Icons.Outlined.Home, page == Edition.HOME) { select(Edition.HOME) }
        val library = page == Edition.PAPER || page == Edition.MIST
        Destination(R.string.edition_shelf, Icons.AutoMirrored.Outlined.MenuBook, library) { select(Edition.PAPER) }
        Destination(R.string.edition_notes, Icons.Outlined.EditNote, page == Edition.NOTES, notebook)
    }
}

@Composable
private fun Destination(label: Int, icon: ImageVector, active: Boolean, click: () -> Unit) {
    val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.semantics { selected = active }.clickable(onClick = click).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = color)
        Text(stringResource(label), fontSize = 12.sp, color = color)
        val mark = if (active) color else Color.Transparent
        Spacer(Modifier.width(22.dp).height(2.dp).background(mark))
    }
}
