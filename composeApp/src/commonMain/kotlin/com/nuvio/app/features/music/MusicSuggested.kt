package com.nuvio.app.features.music

import com.nuvio.app.features.music.library.sameArtistName

/*
 * fork:music-suggested - while YouTube refuses every search ("Sorry...", Dec 26 2026) it goes on answering what music.youtube.com asks
 * under the letters being typed: the completions, and with them the best match and its best known songs, each with the ids of its
 * artist and album. So an artist is looked up there first, and Find falls back on it. parseSearchEverything reads the rows as they are.
 */

/**
 * Who goes by [name] in what YouTube Music suggests for it, most likely first. The page can have another name than the songs:
 * Missy Elliott's is called "Missy "Misdemeanor" Elliott", and only her songs say who she is.
 */
internal fun MusicSearchEverything.artistsCalled(name: String): List<MusicArtistSummary> {
    val rows = artists.filter { sameArtistName(it.name, name) }
    val credited = (songs + videos).flatMap { it.artists }
        .filter { it.browseId?.startsWith("UC") == true && sameArtistName(it.name, name) }
        .groupingBy { it.browseId!! }.eachCount().entries.sortedByDescending { it.value }
        .map { (id, _) -> MusicArtistSummary(id, name, artists.firstOrNull { it.browseId == id }?.thumbnailUrl) }
    return (rows + credited).distinctBy { it.browseId }
}

/** The suggested rows as an answer to a search: the artist, when there is one, is the best match, and the albums are those its songs are on. */
internal fun MusicSearchEverything.asSearch(): MusicSearchEverything {
    val theirs = songs.mapNotNull { song ->
        val id = song.albumBrowseId ?: return@mapNotNull null
        val title = song.albumTitle?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        MusicAlbumSummary(id, title, song.artists, year = null, kind = null, thumbnailUrl = song.coverUrl)
    }
    val best = artists.firstOrNull()?.let { MusicTopResult(it.name, "Artist", listOf(MusicArtistRef(it.name, it.browseId)), albumBrowseId = null, thumbnailUrl = it.thumbnailUrl) }
    return copy(top = top ?: best, albums = (albums + theirs).distinctBy { it.browseId })
}
