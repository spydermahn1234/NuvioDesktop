package com.nuvio.app.features.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.nuvio.app.core.ui.nuvio
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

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
