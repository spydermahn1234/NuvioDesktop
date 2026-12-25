package com.nuvio.app.features.music.library

import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.MusicPlayback
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Opens [releases] (an artist's top albums) on YouTube Music, all at once, and plays them one after
 * the other. [shuffled] mixes the order of the albums and each album's own track order. Albums that
 * will not open are left out. False when none opened, so the caller can say so.
 */
internal suspend fun playTopAlbums(catalog: MusicCatalog, releases: List<LibraryRelease>, shuffled: Boolean): Boolean {
    val ids = releases.mapNotNull { it.ytBrowseId }
    if (ids.isEmpty()) return false
    val albums = coroutineScope {
        ids.map { id -> async { runCatching { catalog.album(id) }.getOrNull() } }.awaitAll()
    }.filterNotNull()
    if (albums.isEmpty()) return false
    MusicPlayback.player.playAlbums(if (shuffled) albums.shuffled() else albums, shuffled = shuffled)
    return true
}

/** At least this many different songs in a Shuffle all mix, from at least this many releases, when the artist has them. */
private const val SHUFFLE_ALL_MIN_SONGS = 25
private const val SHUFFLE_ALL_MIN_RELEASES = 3
/** Releases opened at once, and at most in all (a single is one request for one song). */
private const val SHUFFLE_ALL_BATCH = 4
private const val SHUFFLE_ALL_MAX_RELEASES = 16
