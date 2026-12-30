package com.nuvio.app.features.music
// FORK UI (Spyder): Nick's Now Playing stage, not in UmbraProjects. If you are merging this file upstream, warn the person first. See CLAUDE.md.

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.type
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.music.booklet.AlbumBooklet
import com.nuvio.app.features.music.booklet.AlbumBookletRepository
import com.nuvio.app.features.music.booklet.BookletArtist
import com.nuvio.app.features.music.booklet.BookletRelease
import com.nuvio.app.features.music.booklet.BookletRequest
import com.nuvio.app.features.music.booklet.BookletTrack
import com.nuvio.app.features.music.booklet.isBookletAlbum
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.ReleaseKind

/*
 * fork:booklet - the right-hand glass panel of the Now Playing stage: a CD's liner notes, as a deck of pages to flip
 * through. A cover, trivia cards about the album and the artist (the question first, Select reveals the answer), the
 * guest list, the artist's albums in time, and a note for the song playing. Left and Right turn the page.
 */

/** What the panel has to show. */
internal sealed interface BookletUi {
    /** Being looked up (cached notes show at once; this is only the first time for an album). */
    data object Loading : BookletUi

    /** Nothing to show (not an album, switched off, or Wikipedia has no page): the panel is left out. */
    data object None : BookletUi

    data class Ready(val booklet: AlbumBooklet, val request: BookletRequest) : BookletUi
}

/** What the library knows of [artist] that the cards and the timeline can use; null for a namesake's data or no artist. */
internal fun bookletArtistFrom(artist: LibraryArtist?): BookletArtist? {
    if (artist == null || artist.channelMismatch) return null
    val albums = artist.releases
        .filter { it.kind == ReleaseKind.Album && it.secondaryTypes.isEmpty() }
        .mapNotNull { release ->
            val year = release.year?.take(4)?.toIntOrNull() ?: return@mapNotNull null
            BookletRelease(release.title, year, release.ytBrowseId)
        }
    return BookletArtist(
        type = artist.type,
        beginYear = artist.beginYear,
        country = artist.country ?: artist.area,
        genres = (artist.manualGenres + artist.genres + artist.tags).filter { it.isNotBlank() }.distinct().take(4),
        biography = artist.biography,
        albums = albums,
    )
}

/** The lookup for [album], or null for anything a booklet cannot be written for (a mix, a playlist, no named artist). */
internal fun bookletRequestFor(album: MusicAlbum, artist: LibraryArtist? = null): BookletRequest? {
    if (!isBookletAlbum(album.browseId)) return null
    val name = album.artists.firstOrNull()?.name?.takeIf { it.isNotBlank() } ?: return null
    return BookletRequest(name, album.title, album.year, album.tracks.map { BookletTrack(it.title, it.durationSeconds) }, bookletArtistFrom(artist), album.wikipediaBlurb)
}

/** The booklet for the album playing: from the cache at once, else looked up (once per album) in the background. */
@Composable
internal fun rememberBookletUi(album: MusicAlbum?, artist: LibraryArtist? = null, allowAi: Boolean = true): BookletUi {
    // Settings > Music > Album notes and facts: off, there are no notes to show or look up.
    val notesOn = com.nuvio.app.features.music.library.MusicLibraryRepository.state.collectAsState().value.settings.albumNotes
    val request = remember(notesOn, album?.browseId, album?.tracks?.size, artist?.id, artist?.releases?.size, artist?.beginYear, artist?.channelMismatch) {
        if (album != null && notesOn) bookletRequestFor(album, artist) else null
    }
    // A key added or removed in Settings changes who writes the notes, so it starts a new lookup.
    val aiReady = DiscoverAiSettingsRepository.uiState.collectAsState().value.isConfigured
    // A pin saved or cleared (an edit, an import) changes what is laid over the notes, so they are read again.
    val pinVersion = com.nuvio.app.features.music.booklet.Pins.version.collectAsState().value
    // What is kept shows at once (no frame of "loading" between a pin being saved and the notes being read again).
    val kept = remember(request, aiReady, pinVersion) { request?.let { r -> AlbumBookletRepository.peek(r)?.let { BookletUi.Ready(it, r) } } }
    val ui by produceState<BookletUi>(kept ?: BookletUi.Loading, request, aiReady, pinVersion, allowAi) {
        if (request == null) {
            value = BookletUi.None
            return@produceState
        }
        value = AlbumBookletRepository.peek(request)?.let { BookletUi.Ready(it, request) } ?: BookletUi.Loading
        val found = AlbumBookletRepository.bookletFor(request, allowAi = allowAi)
        value = if (found != null) BookletUi.Ready(found, request) else BookletUi.None
    }
    return if (request == null) BookletUi.None else ui
}
