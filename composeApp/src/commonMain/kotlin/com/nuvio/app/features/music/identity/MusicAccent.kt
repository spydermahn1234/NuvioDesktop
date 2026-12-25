package com.nuvio.app.features.music.identity

import androidx.compose.runtime.getValue
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.MusicLibraryState

/** The artist (saved, else previewed) of the track or album now playing, matched by channel id and then by name. */
internal fun playingArtist(track: MusicTrack?, album: MusicAlbum?, library: MusicLibraryState): LibraryArtist? {
    val refs = track?.artists.orEmpty() + album?.artists.orEmpty()
    refs.forEach { ref ->
        ref.browseId?.let(library::artistOrPreview)?.let { return it }
    }
    refs.forEach { ref ->
        (library.artists + library.preview.values).firstOrNull { it.name.equals(ref.name, ignoreCase = true) }?.let { return it }
    }
    return null
}
