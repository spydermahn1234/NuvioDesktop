package com.nuvio.app.core.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import dev.chrisbanes.haze.HazeState
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.cw_action_go_to_details
import nuvio.composeapp.generated.resources.cw_action_remove
import nuvio.composeapp.generated.resources.cw_action_resync
import nuvio.composeapp.generated.resources.cw_action_start_from_beginning
import nuvio.composeapp.generated.resources.play_choose_source
import org.jetbrains.compose.resources.stringResource
import nuvio.composeapp.generated.resources.*

@Composable
fun NuvioContinueWatchingActionSheet(
    item: ContinueWatchingItem?,
    primaryPlayLabel: String? = null,
    alternatePlayLabel: String? = null,
    showDetailsOption: Boolean = true,
    onDismiss: () -> Unit,
    onOpenDetails: () -> Unit,
    onPrimaryPlay: (() -> Unit)? = null,
    onStartFromBeginning: (() -> Unit)? = null,
    onAlternatePlay: (() -> Unit)? = null,
    // Separate from [onAlternatePlay] on purpose: the source picker is not the "other" of the two
    // local-library routes, it is the one that overrides stream auto-play, so it is offered
    // whether or not this item has a local file to alternate to.
    onChooseSource: (() -> Unit)? = null,
    /**
     * This title's own plain-click override ("Always play local file for this title" and so on),
     * built by the caller since which entries apply depends on the configured preference. Shown as
     * their own group after the play entries; empty for a title with no local copy.
     */
    titlePlaybackActions: List<PosterZoomOverlayAction> = emptyList(),
    onResync: () -> Unit,
    onRemove: () -> Unit,
    /** Marks the card's episode or film watched (and so takes it off the row). Null hides the row. */
    onMarkWatched: (() -> Unit)? = null,
    /** Queues this card in a playlist. Null hides the row. */
    onAddToPlaylist: (() -> Unit)? = null,
    /** Queues every card in this card's row, e.g. all of Next Up. Null hides the row. */
    onAddRowToPlaylist: (() -> Unit)? = null,
    addRowToPlaylistLabel: String = "",
    zoomAnchor: PosterZoomAnchor? = null,
    zoomHazeState: HazeState? = null,
    /** See [NuvioPosterActionSheet]'s parameter of the same name. */
    contextMenuPosition: IntOffset? = null,
) {
    if (item == null) return
    val actions = buildList {
        if (showDetailsOption) {
            add(
                PosterZoomOverlayAction(
                    icon = Icons.Default.Info,
                    label = stringResource(Res.string.cw_action_go_to_details),
                    onSelected = onOpenDetails,
                ),
            )
        }
        if (primaryPlayLabel != null && onPrimaryPlay != null) {
            add(PosterZoomOverlayAction(Icons.Default.PlayArrow, primaryPlayLabel, onSelected = onPrimaryPlay, group = 1))
        }
        if (alternatePlayLabel != null && onAlternatePlay != null) {
            add(PosterZoomOverlayAction(Icons.Default.PlayArrow, alternatePlayLabel, onSelected = onAlternatePlay, group = 1))
        }
        if (onChooseSource != null) {
            add(
                PosterZoomOverlayAction(
                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    label = stringResource(Res.string.play_choose_source),
                    onSelected = onChooseSource,
                    group = 1,
                ),
            )
        }
        if (!item.isNextUp && onStartFromBeginning != null) {
            add(
                PosterZoomOverlayAction(
                    icon = Icons.Default.Replay,
                    label = stringResource(Res.string.cw_action_start_from_beginning),
                    onSelected = onStartFromBeginning,
                    group = 1,
                ),
            )
        }
        addAll(titlePlaybackActions)
        onAddToPlaylist?.let { addToPlaylist ->
            add(
                PosterZoomOverlayAction(
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    label = stringResource(Res.string.playlist_add_to_playlist),
                    onSelected = addToPlaylist,
                    group = 2,
                ),
            )
        }
        onAddRowToPlaylist?.let { addRow ->
            add(
                PosterZoomOverlayAction(
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    label = addRowToPlaylistLabel,
                    onSelected = addRow,
                    group = 2,
                ),
            )
        }
        add(
            PosterZoomOverlayAction(
                icon = Icons.Default.Refresh,
                label = stringResource(Res.string.cw_action_resync),
                onSelected = onResync,
                group = 3,
            ),
        )
        onMarkWatched?.let { markWatched ->
            add(
                PosterZoomOverlayAction(
                    icon = Icons.Default.CheckCircle,
                    label = stringResource(Res.string.hero_mark_watched),
                    onSelected = markWatched,
                    group = 4,
                ),
            )
        }
        add(
            PosterZoomOverlayAction(
                icon = Icons.Default.DeleteOutline,
                label = stringResource(Res.string.cw_action_remove),
                isDestructive = true,
                onSelected = onRemove,
                group = 4,
            ),
        )
    }

    if (contextMenuPosition != null) {
        NuvioContextMenu(windowPosition = contextMenuPosition, actions = actions, onDismiss = onDismiss, title = item.title)
        return
    }
    FanartMenu(item.title, actions, onDismiss)
}
