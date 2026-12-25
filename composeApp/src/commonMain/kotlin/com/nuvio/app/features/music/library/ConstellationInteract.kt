package com.nuvio.app.features.music.library

import kotlin.math.min

/**
 * Library views, phase C4 (pure part): everything the Constellation's interaction decides that is not Compose, so
 * it is unit-tested. [ConstellationView] only feeds it pointer and key events and draws the answer.
 *
 *  - [Camera]: zoom and pan on top of the fitted map ([MapFrame]). A screen position is `base * zoom + pan`, so the
 *    point under the cursor stays put while zooming ([Camera.zoomedAt]) and the map can never be dragged off the canvas
 *    ([Camera.clamped]). Positions scale with the zoom; star radii only with its square root, so zooming in also pulls
 *    crowded stars apart.
 *  - [ScreenMap]: frame plus camera, the one place that turns unit-box coordinates into pixels, for drawing and hit tests alike.
 *  - [hitStar]: which star is under a pixel.
 *  - [stepStar], [cycleStar]: keyboard selection. Arrow keys move to the nearest star in that direction; Tab walks
 *    every star in reading order, so every star can be reached by keyboard.
 *  - [focusIds], [matchesQuery]: the search box and genre chips. A star outside the focus set is dimmed, never hidden.
 *  - [topGenres]: the genres named on hover and in the side panel.
 */

/** Does [artist] match what was typed: part of the name, genres, tags, style or mood, ignoring case. A blank query matches all. */
internal fun matchesQuery(artist: LibraryArtist, query: String): Boolean {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return true
    if (artist.name.lowercase().contains(q)) return true
    return (artist.genres + artist.tags + listOfNotNull(artist.style, artist.mood)).any { it.lowercase().contains(q) }
}

/** Up to [count] distinct genres for display, from the artist's genres then tags, as the artist spells them. */
internal fun topGenres(artist: LibraryArtist, count: Int = 3): List<String> {
    val seen = HashSet<String>()
    val out = ArrayList<String>()
    for (g in normalizeGenres(artist.genres) + normalizeGenres(artist.tags)) {
        if (out.size >= count) break
        if (seen.add(genreKey(g))) out += g
    }
    return out
}
