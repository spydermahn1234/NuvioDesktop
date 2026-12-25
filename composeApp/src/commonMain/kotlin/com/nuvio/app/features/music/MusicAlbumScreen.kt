package com.nuvio.app.features.music

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material.icons.rounded.Album // fork:side-a-side-b
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * The channel to look up in the background when [album] is opened, or null to skip it. Compilations
 * credited to "Various Artists" (or to nobody linkable) would pull in a broad channel that is not the
 * record's artist, so they get no look-up; every other album looks up its first artist, as before.
 */
internal fun albumArtistToPreview(album: MusicAlbum): String? {
    val first = album.artists.firstOrNull() ?: return null
    val name = first.name.trim().lowercase()
    if (name == "various artists" || name == "various" || name == "va") return null
    return first.browseId
}
