package com.nuvio.app.features.music.library

/**
 * Docx item 1, "Using the blank space": what the Music search screen shows before a letter is typed, as pure data
 * (no Compose, so it is unit-tested). Three rows: ladder starters, continue-a-ladder cards and genre tiles. Recent
 * searches come straight from MusicSearchHistory and need no model.
 */

/** Recent searches for the chips row: blanks dropped, repeats ignoring case dropped, capped at [limit]. */
internal fun recentChips(history: List<String>, limit: Int = 8): List<String> =
    history.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(limit)

/** What a library artist lends a start card: its name, a picture, and the colour its artwork gave it. */
internal data class StartArt(val name: String, val picture: String?, val tint: Long?)

/** The best picture the library already holds for [artist]: portrait, else a release cover, else a backdrop. */
internal fun artistPicture(artist: LibraryArtist): String? =
    artist.art.thumb
        ?: artist.releases.firstNotNullOfOrNull { it.art.covers.firstOrNull() }
        ?: artist.art.bestBackground

/** [StartArt] by artist id, so cards look pictures and colours up without touching the network. */
internal fun startArt(artists: List<LibraryArtist>): Map<String, StartArt> =
    artists.associate { it.id to StartArt(it.name, artistPicture(it), it.palette?.accent) }
