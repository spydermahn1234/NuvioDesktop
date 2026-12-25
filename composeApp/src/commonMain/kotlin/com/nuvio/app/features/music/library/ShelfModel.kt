package com.nuvio.app.features.music.library

/**
 * Phase 4b: the Library shelf, as pure data. A shelf is one artist; a tile is one folded release shown
 * as its cover. Only releases that can be played are tiles: the rest are what the Discover layer will
 * show later. The artist's top albums come first, then every other playable release oldest to newest.
 */

internal data class ShelfTile(
    val release: LibraryRelease,
    /** 1..5 for a ranked or starred top album, else null. */
    val rank: Int?,
    val featured: Boolean,
    /** The person starred this album, so it leads the top five. */
    val pinned: Boolean,
)

internal data class ShelfRow(
    val artist: LibraryArtist,
    /** The quick-play albums, first on the rail with a line after them. */
    val top: List<ShelfTile>,
    val rest: List<ShelfTile>,
    /** "Top 5", or "Latest 5" when nothing is ranked or starred. */
    val topLabel: String,
    /** Same count as the artist page: [countReleaseCards]. */
    val totalReleases: Int,
    /** Cards that can be played, demos included, as the room's "playable" figure counts them. */
    val playableReleases: Int,
) {
    val tiles: List<ShelfTile> get() = top + rest
}

private fun LibraryRelease.dateKey(): String = releaseDate ?: year ?: ""

internal fun buildShelfRow(artist: LibraryArtist): ShelfRow {
    val total = countReleaseCards(artist.releases)
    val playable = buildDiscography(artist.releases, playableOnly = true, filter = ReleaseFilter.All)
    val topAlbums = selectTopAlbums(artist)
    val topKeys = topAlbums.releases.map { it.key }.toSet()

    val top = topAlbums.releases.mapIndexed { index, release ->
        ShelfTile(
            release = release,
            rank = (index + 1).takeIf { index < topAlbums.rankedCount },
            featured = true,
            pinned = release.key in artist.pinnedTopKeys,
        )
    }
    val rest = playable.eras
        .flatMap { it.full + it.singles }
        .map { it.primary }
        .filter { it.key !in topKeys }
        .sortedBy { it.dateKey() }
        .map { ShelfTile(release = it, rank = null, featured = false, pinned = false) }

    val label = if (topAlbums.rankedCount > 0) "Top ${top.size}" else "Latest ${top.size}"
    return ShelfRow(artist, top, rest, label, totalReleases = total, playableReleases = playable.playableCount)
}

// region a year ago this week

// endregion

// region the shelf's card row (HTPC phase 4)

internal enum class ShelfCardKind { YearAgo, Starred, Added, Ladder }

/**
 * One card in the strip above the shelf. [release] gives the cover and, when it can be opened, a Play button;
 * [ladder] (for [ShelfCardKind.Ladder]) is what tapping reopens.
 */
internal data class ShelfCard(
    val kind: ShelfCardKind,
    val label: String,
    val title: String,
    val detail: String?,
    val artist: LibraryArtist? = null,
    val release: LibraryRelease? = null,
    val ladder: LadderRequest? = null,
    /** The artist whose picture stands in for a cover on a card with no release (the ladder's own artist). */
    val pictureOf: String? = null,
)

// endregion
