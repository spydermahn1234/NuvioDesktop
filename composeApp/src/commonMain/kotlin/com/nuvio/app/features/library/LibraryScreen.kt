package com.nuvio.app.features.library

import com.nuvio.app.core.ui.LocalScreenCovered
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.secondaryClick
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun LibraryNavigationContextMenu(
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        content(Modifier.secondaryClick { expanded = true })
        LibraryDisplayDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false })
    }
}

// The library sort menu is styled after the floating search bar's discover picker, so the two
// navbar menus read as one system: same translucent surface, hairline border and row metrics.
internal val LibraryNavMenuBorderColor = Color.White.copy(alpha = 0.13f)
private val LibraryNavMenuRowSelectedColor = Color.White.copy(alpha = 0.1f)

@Composable
internal fun libraryNavMenuSurfaceColor(): Color {
    // fork:home-style menus - the drop-down menus (sort, library display) are true black like the
    // other menus; the translucent theme surface was the last rounded purple-tinted menu.
    if (com.nuvio.app.core.ui.homeLookOn()) return com.nuvio.app.core.ui.HomeStyle.Panel
    val tokens = MaterialTheme.nuvio
    return tokens.colors.surface.copy(alpha = tokens.opacity.strong)
}

/**
 * Standalone popup form, used where the menu has no bar to hang off (bottom navigation bar,
 * desktop hover sidebar). The floating top bar attaches [LibraryQuickAccessMenuPanel] under the
 * pill instead.
 */
@Composable
fun LibraryDisplayDropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit) {
    DropdownMenu(
        expanded = expanded && !LocalScreenCovered.current,
        onDismissRequest = onDismissRequest,
        shape = if (com.nuvio.app.core.ui.homeLookOn()) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(20.dp), // fork:home-style menus
        containerColor = libraryNavMenuSurfaceColor(),
        tonalElevation = 0.dp,
        shadowElevation = MaterialTheme.nuvio.elevation.overlay,
        border = BorderStroke(0.5.dp, LibraryNavMenuBorderColor),
        modifier = Modifier.width(260.dp),
    ) {
        com.nuvio.app.core.ui.KeyRouteLayer("library menu") // the focus router leaves an open menu alone
        LibraryQuickAccessMenuItems(onDismissRequest = onDismissRequest)
    }
}

/**
 * The menu body without a container, for hosts that supply their own surface — the floating top
 * bar hangs this off the bottom of the nav pill exactly like the discover picker.
 */
@Composable
fun LibraryQuickAccessMenuPanel(
    shape: Shape,
    modifier: Modifier = Modifier,
    onDismissRequest: () -> Unit = {},
) {
    Surface(
        color = libraryNavMenuSurfaceColor(),
        shape = shape,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(0.5.dp, LibraryNavMenuBorderColor),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            LibraryQuickAccessMenuItems(onDismissRequest = onDismissRequest)
        }
    }
}

/** fork:fanart-look - the same shortcuts as the look's menu, for its bar (App.kt). */
@Composable
internal fun FanartLibraryQuickMenu(onDismiss: () -> Unit) {
    val local = stringResource(Res.string.library_menu_local_library)
    val settings = stringResource(Res.string.library_menu_local_library_settings)
    com.nuvio.app.core.ui.FanartMenu(
        title = "Library",
        actions = listOf(
            com.nuvio.app.core.ui.PosterZoomOverlayAction(Icons.Rounded.VideoLibrary, local, onSelected = { LibraryQuickAccess.open(LibraryQuickAccessTarget.LocalLibrary) }),
            com.nuvio.app.core.ui.PosterZoomOverlayAction(Icons.Rounded.Settings, settings, onSelected = { LibraryQuickAccess.open(LibraryQuickAccessTarget.LocalLibrarySettings) }),
        ),
        onDismiss = onDismiss,
    )
}

/**
 * Right-click on the Library nav item. Sorting moved to the Library's own filter bar, so the menu
 * is now a shortcut into the local (folder-scanned) library: its browser, or its settings page.
 */
@Composable
private fun LibraryQuickAccessMenuItems(onDismissRequest: () -> Unit) {
    LibraryQuickAccessItem(
        icon = Icons.Rounded.VideoLibrary,
        label = stringResource(Res.string.library_menu_local_library),
    ) {
        onDismissRequest()
        LibraryQuickAccess.open(LibraryQuickAccessTarget.LocalLibrary)
    }
    LibraryQuickAccessItem(
        icon = Icons.Rounded.Settings,
        label = stringResource(Res.string.library_menu_local_library_settings),
    ) {
        onDismissRequest()
        LibraryQuickAccess.open(LibraryQuickAccessTarget.LocalLibrarySettings)
    }
}

@Composable
private fun LibraryQuickAccessItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = Color.White.copy(alpha = 0.72f),
        )
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun LibraryMenuItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) LibraryNavMenuRowSelectedColor else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Kept in the layout even when unselected so every label starts on the same column.
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = if (selected) Color.White else Color.Transparent,
        )
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
