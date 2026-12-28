package pe.lee.app.ui.library

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.lee.feature.library.R

/** Compact library header styled after the Lee.pe bookshelf reference. */
@Composable
internal fun LibraryDashboardHeader(
    totalBooks: Int,
    viewModel: LibraryViewModel,
    busy: Boolean,
    onImport: () -> Unit,
    onScan: () -> Unit,
    onNotebook: () -> Unit,
    onDiscover: () -> Unit,
    onMemory: () -> Unit,
    onStats: () -> Unit,
    onBackup: () -> Unit,
    onDuplicates: () -> Unit,
    classic: Boolean,
    notes: Boolean,
    onSwitch: () -> Unit,
    onSearch: () -> Unit = {},
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var editorial by remember { mutableStateOf(false) }
    var online by remember { mutableStateOf<Boolean?>(null) }
    online?.let { OnlineBooks(it, viewModel) { online = null } }
    if (editorial) EditorialDialog(onImport, { online = true }) { editorial = false }
    val openText = rememberOpenText()
    val catalog = rememberCatalog()
    val openComic = rememberOpenComic()
    val appVersion = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Image(
                    painterResource(R.drawable.leepe_logo),
                    contentDescription = stringResource(R.string.accessibility_library_more_options),
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Fit,
                )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.lit_memory)) },
                    onClick = {
                        menuExpanded = false
                        onMemory()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(if (classic) R.string.edition_home else R.string.edition_classic)) },
                    onClick = {
                        menuExpanded = false
                        onSwitch()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.leepe_privacy_policy)) },
                    onClick = {
                        menuExpanded = false
                        val policy = android.net.Uri.parse(context.getString(R.string.leepe_privacy_url))
                        context.openExternal(Intent(Intent.ACTION_VIEW, policy))
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.discover_shelf)) },
                    onClick = {
                        menuExpanded = false
                        onDiscover()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.notebook_title)) },
                    onClick = {
                        menuExpanded = false
                        onNotebook()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.accessibility_reading_statistics)) },
                    onClick = {
                        menuExpanded = false
                        onStats()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.comic_open)) },
                    onClick = {
                        menuExpanded = false
                        openComic()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.txt_preview)) },
                    onClick = {
                        menuExpanded = false
                        openText()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.catalog_local)) },
                    onClick = {
                        menuExpanded = false
                        catalog()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.remote_title)) },
                    onClick = {
                        menuExpanded = false
                        online = false
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.open_editorial)) },
                    onClick = {
                        menuExpanded = false
                        editorial = true
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.library_version, appVersion)) },
                    enabled = false,
                    onClick = {},
                )
                DropdownMenuItem(
                    text = { Text(stringResource(if (busy) R.string.library_scanning else R.string.library_scan)) },
                    enabled = !busy,
                    onClick = {
                        menuExpanded = false
                        onScan()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.library_duplicates_search)) },
                    onClick = {
                        menuExpanded = false
                        onDuplicates()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.library_backup_restore)) },
                    onClick = {
                        menuExpanded = false
                        onBackup()
                    },
                )
            }
        }
        Spacer(Modifier.size(6.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Lee.pe",
                fontSize = 23.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (classic) {
                Text(
                    stringResource(R.string.shelf_book_count, totalBooks),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onSearch, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Default.Search, stringResource(R.string.accessibility_search), tint = MaterialTheme.colorScheme.primary)
        }
        if (!notes) {
            IconButton(onClick = onImport) {
                Icon(Icons.Default.Add, stringResource(R.string.accessibility_library_add_book), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** Two-state selector for the cover grid and mixed bookshelf. */
@Composable
internal fun LibraryViewModeSelector(viewMode: LibraryViewMode, onModeChange: (LibraryViewMode) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = Color(0x77342217),
    ) {
        Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            LibraryViewMode.entries.forEach { mode ->
                val selected = viewMode == mode
                val label = stringResource(
                    if (mode == LibraryViewMode.COVERS) {
                        R.string.library_view_covers
                    } else {
                        R.string.library_view_mixed
                    },
                )
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            this.selected = selected
                            role = Role.RadioButton
                        }
                        .clickable(onClickLabel = label, onClick = { onModeChange(mode) }),
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) Color(0xFF007C69) else Color(0x77342217),
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Color.White else Color(0xFFFFE7B3),
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorialDialog(onImport: () -> Unit, browse: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val destinations = listOf(
        R.string.editorial_catalog to "catalogo",
        R.string.editorial_blog to "blog",
        R.string.editorial_search to "#buscar",
        R.string.editorial_saved to "#guardados",
        R.string.editorial_tools to "#herramientas",
    )
    androidx.compose.material3.AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.open_editorial)) },
        text = {
            androidx.compose.foundation.lazy.LazyColumn {
                item { Text(stringResource(R.string.editorial_steps)) }
                item {
                    androidx.compose.material3.TextButton(onClick = {
                        close()
                        browse()
                    }) { Text(stringResource(R.string.editorial_direct)) }
                }
                destinations.forEach { (label, path) ->
                    item {
                        androidx.compose.material3.TextButton(onClick = {
                            val site = android.net.Uri.parse("$EDITORIAL/$path")
                            context.openExternal(Intent(Intent.ACTION_VIEW, site))
                        }) { Text(stringResource(label)) }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                close()
                onImport()
            }) { Text(stringResource(R.string.editorial_import)) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = close) { Text(stringResource(R.string.action_close)) }
        },
    )
}
