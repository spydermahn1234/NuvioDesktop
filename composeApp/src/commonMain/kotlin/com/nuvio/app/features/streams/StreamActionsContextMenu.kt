package com.nuvio.app.features.streams

import androidx.compose.runtime.staticCompositionLocalOf

/** Handlers for a stream row's desktop right-click menu, supplied via [LocalStreamRowActions]. */
internal data class StreamRowActions(
    val onCopyUrl: (StreamItem) -> Unit,
    val onDownload: ((StreamItem) -> Unit)?,
    /**
     * Whether a Usenet row can be downloaded: only into a library folder, so only when one exists.
     * Other rows fall back to the browser without one.
     */
    val canDownloadUsenet: Boolean = false,
    val onOpenInBrowser: ((StreamItem) -> Unit)? = null,
    val onOpenExternal: (StreamItem) -> Unit,
    /** Sends the stream to a TV or player on the network; null where casting is unavailable. */
    val onCastToDevice: ((StreamItem) -> Unit)? = null,
    /**
     * Grabs a whole season into the local library.
     *
     * One action, two routes, chosen by the handler: read the source's file listing in a single
     * provider call where that is possible, otherwise re-query the addon per episode. These used to
     * be separate menu entries, from when only the second existed for most sources — now that the
     * season route takes the listing whenever it can, offering both would be offering the same
     * outcome twice and asking the user to know which mechanism their provider supports.
     */
    val onDownloadSeason: ((StreamItem) -> Unit)? = null,
    /**
     * Opens the source's file listing on a row not detected as a pack. It only ever shows the
     * listing: it used to share [onDownloadSeason], so where the listing could not be read it ran
     * the season search instead and queued episodes the user had only asked to look at.
     */
    val onInspectSource: ((StreamItem) -> Unit)? = null,
    /**
     * Season the stream list is being browsed for, or null when it is not a season view. Lets the
     * menu hide the pack route on a pack that covers some *other* season — that action opens this
     * specific torrent, so an S01 pack cannot serve an S03 episode.
     */
    val browsedSeason: Int? = null,
    /**
     * Whether the list is being browsed for an episode at all. Distinct from [browsedSeason], which
     * is null both for a movie and for an episode with no franchise season.
     */
    val isEpisodeView: Boolean = false,
)

internal val LocalStreamRowActions = staticCompositionLocalOf<StreamRowActions?> { null }
