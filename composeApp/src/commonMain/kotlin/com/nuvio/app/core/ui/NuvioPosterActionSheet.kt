package com.nuvio.app.core.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.Replay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntOffset
import com.nuvio.app.features.home.MetaPreview
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.hero_add_to_library
import nuvio.composeapp.generated.resources.hero_mark_unwatched
import nuvio.composeapp.generated.resources.hero_mark_watched
import nuvio.composeapp.generated.resources.hero_remove_from_library
import nuvio.composeapp.generated.resources.poster_go_to_local_library
import org.jetbrains.compose.resources.stringResource
import dev.chrisbanes.haze.HazeState
import nuvio.composeapp.generated.resources.*

@Composable
fun NuvioPosterActionSheet(
    item: MetaPreview?,
    isSaved: Boolean,
    isWatched: Boolean,
    onDismiss: () -> Unit,
    onToggleLibrary: () -> Unit,
    onToggleWatched: () -> Unit,
    onStartRewatch: (() -> Unit)? = null,
    rewatchLabel: String = "",
    /**
     * Opens this title in the local library settings page. Null when it has no local copy, so the
     * row is only offered for titles that are actually on disk.
     */
    onOpenInLocalLibrary: (() -> Unit)? = null,
    /**
     * Right-click on the library row. Mirrors the details page: a plain click toggles the title in
     * the active library provider, the secondary click opens the list picker instead.
     */
    onOpenLibraryPicker: (() -> Unit)? = null,
    /** Adds the title to the Nuvio library and every connected provider. Null hides the row. */
    onAddToAllLibraries: (() -> Unit)? = null,
    /** Opens the add-to-playlist dialog for this title. Null hides the row. */
    onAddToPlaylist: (() -> Unit)? = null,
    /** Discover's "Not interested": hides the title from every Discover row for good. Null hides the row. */
    onNotInterested: (() -> Unit)? = null,
    zoomAnchor: PosterZoomAnchor? = null,
    zoomHazeState: HazeState? = null,
    /**
     * Where the right-click that opened this landed, from [ContextMenuInvocation]. Set, the actions
     * open as a desktop context menu at the cursor whatever the zoom-preview setting says.
     */
    contextMenuPosition: IntOffset? = null,
) {
    if (item == null) return
    val actions = buildList {
        add(
            PosterZoomOverlayAction(
                icon = if (isSaved) Icons.Default.Check else Icons.Default.Add,
                label = stringResource(if (isSaved) Res.string.hero_remove_from_library else Res.string.hero_add_to_library),
                onSelected = onToggleLibrary,
                onSecondarySelected = onOpenLibraryPicker,
            ),
        )
        onAddToAllLibraries?.let { addToAll ->
            add(
                PosterZoomOverlayAction(
                    icon = Icons.Default.LibraryAdd,
                    label = "Add to all libraries",
                    onSelected = addToAll,
                ),
            )
        }
        add(
            PosterZoomOverlayAction(
                icon = if (isWatched) Icons.Default.CheckCircle else Icons.Default.CheckCircleOutline,
                label = stringResource(if (isWatched) Res.string.hero_mark_unwatched else Res.string.hero_mark_watched),
                onSelected = onToggleWatched,
            ),
        )
        onStartRewatch?.let { startRewatch ->
            add(
                PosterZoomOverlayAction(
                    icon = Icons.Default.Replay,
                    label = rewatchLabel,
                    onSelected = startRewatch,
                ),
            )
        }
        onAddToPlaylist?.let { addToPlaylist ->
            add(
                PosterZoomOverlayAction(
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    label = stringResource(Res.string.poster_actions_add_to_playlist),
                    onSelected = addToPlaylist,
                    group = 1,
                ),
            )
        }
        onNotInterested?.let { notInterested ->
            add(
                PosterZoomOverlayAction(
                    icon = Icons.Default.Block,
                    label = stringResource(Res.string.poster_actions_not_interested),
                    onSelected = notInterested,
                    group = 2,
                ),
            )
        }
        onOpenInLocalLibrary?.let { openLocal ->
            add(
                PosterZoomOverlayAction(
                    icon = Icons.Default.FolderOpen,
                    label = stringResource(Res.string.poster_go_to_local_library),
                    onSelected = openLocal,
                    group = 2,
                ),
            )
        }
    }

    if (contextMenuPosition != null) {
        NuvioContextMenu(windowPosition = contextMenuPosition, actions = actions, onDismiss = onDismiss, title = item.name)
        return
    }
    FanartMenu(item.name, actions, onDismiss)
}
