package com.nuvio.app.features.music.library

import com.nuvio.app.features.music.MusicArtistSummary
import com.nuvio.app.features.music.MusicCatalog

/**
 * Ladder phase 6: playing and saving a rung.
 *
 * A rung is a MusicBrainz artist; playing needs a YouTube Music one. [rungArtist] finds it by exact name (a namesake
 * is never played), [playRung] picks the album to start with and hands it to the player, and saving goes through
 * [MusicLibraryRepository.addFoundVia] so the artist is stored with how it was found ([foundViaLabel]).
 *
 * Which album: the artist's top album when they are already in the Library with ranked albums (the existing top-album
 * path, [selectTopAlbums]); otherwise the first full album their YouTube Music page lists, else the first release of
 * any kind. A rung with nothing playable is reported, not skipped, so the screen can flag it.
 */

/** The search hit with exactly the rung's name (most specific first hit), or null. */
internal fun pickRungArtist(name: String, hits: List<MusicArtistSummary>): MusicArtistSummary? =
    hits.firstOrNull { sameArtistName(it.name, name) }

/** The YouTube Music artist behind a rung, or null when there is none by that name. */
internal suspend fun rungArtist(catalog: MusicCatalog, name: String): MusicArtistSummary? =
    pickRungArtist(name, runCatching { catalog.searchArtists(name) }.getOrDefault(emptyList()))
