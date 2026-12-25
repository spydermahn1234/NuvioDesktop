package com.nuvio.app.features.music.library
// FORK UI (Spyder): Nick's Shelf redesign, not in UmbraProjects. If you are merging this file upstream, warn the person first. See CLAUDE.md.

/*
 * fork:shelf - the redesigned Shelf (ShelfBrowser.kt) as pure data, so it is unit-tested. The Shelf browses the collection in
 * three panels that fit one screen: the artists (or how to sort and narrow the album wall) on the left, a fixed page of
 * covers in the middle, and the album in focus on the right. Pages turn rather than scroll, so nothing moves or resizes.
 */

/** Browse by artist (the artist's albums in the middle) or every album as one wall. */
internal enum class ShelfMode { ByArtist, AllAlbums }

/** Covers on one page of an artist's albums (four by two) and of the album wall (five by three). */
internal const val SHELF_ARTIST_COLUMNS = 4
internal const val SHELF_ARTIST_PAGE = 8
/** One album on the Shelf: a playable release, its artist, and its place in the artist's top five (1..5) when it has one. */
internal data class ShelfAlbum(
    val artist: LibraryArtist,
    val release: LibraryRelease,
    val rank: Int?,
    val pinned: Boolean,
    /** One of the artist's top albums (ranked, starred, or their latest five when nothing is ranked). */
    val top: Boolean = false,
) {
    val key: String get() = "${artist.id}|${release.key}"
}

/** The key an artist is sorted and lettered by: the sort name if MusicBrainz gave one, else the name without a leading "The". */
internal fun LibraryArtist.shelfSortKey(): String {
    val base = sortName?.takeIf { it.isNotBlank() } ?: name.removePrefixIgnoringCase("the ")
    return base.trim().lowercase()
}

private fun String.removePrefixIgnoringCase(prefix: String): String =
    if (length > prefix.length && startsWith(prefix, ignoreCase = true)) substring(prefix.length) else this

/** [artist]'s playable albums as the Shelf shows them: the top five first, then the rest oldest to newest. */
internal fun shelfAlbumsOf(artist: LibraryArtist): List<ShelfAlbum> =
    buildShelfRow(artist).tiles.map { ShelfAlbum(artist, it.release, it.rank, it.pinned, top = it.featured) }

// region smart shelves

// endregion
