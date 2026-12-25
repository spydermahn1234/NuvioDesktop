// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import com.nuvio.app.features.details.PersonDetail
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibrarySection
import com.nuvio.app.features.library.LibrarySourceMode
import com.nuvio.app.features.tmdb.TmdbEntityMediaType
import com.nuvio.app.features.tmdb.TmdbEntityRail
import com.nuvio.app.features.tmdb.TmdbEntityRailType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FanartRowsPageTest {
    private fun film(id: String, date: String?, known: Double = 1.0, type: String = "movie") =
        MetaPreview(id = id, type = type, name = id, rawReleaseDate = date, popularity = known)

    private fun person(films: List<MetaPreview>, series: List<MetaPreview>) = PersonDetail(
        tmdbId = 1, name = "Ada Marsh", biography = " Born by the sea. ", birthday = "1964-09-02", deathday = null,
        placeOfBirth = "Cromer, England", profilePhoto = "p", knownFor = "Acting", movieCredits = films, tvCredits = series,
    )

    @Test
    fun aPersonsRows() {
        val rows = FanartPageRules.person(
            person(listOf(film("old", "2001-01-01", 2.0), film("next", "2027-05-01", 9.0)), listOf(film("show", "2020-01-01", 5.0, "series"))),
            "2026-12-23",
        )
        assertEquals(listOf("Best known", "Films", "Series", "Newest", "Not out yet"), rows.map { it.title })
        assertEquals(listOf("next", "show", "old"), rows.first().items.map { it.id })
        assertEquals(listOf("show", "old"), rows[3].items.map { it.id })
        assertEquals(listOf("next"), rows[4].items.map { it.id })
        assertTrue(FanartPageRules.person(person(emptyList(), emptyList()), "2026-12-23").isEmpty())
    }

    @Test
    fun whoAPersonIs() {
        val about = FanartPageRules.about(person(emptyList(), emptyList()))
        assertEquals(listOf("Acting", "1964", "Cromer, England"), about.facts)
        assertEquals("Born by the sea.", about.story)
    }

    @Test
    fun aStudiosRowsPageOnOnlyWhileThereIsMore() {
        val rail = TmdbEntityRail(TmdbEntityMediaType.MOVIE, TmdbEntityRailType.POPULAR, listOf(film("a", null)), currentPage = 2, hasMore = true)
        val rows = FanartPageRules.rails(listOf(rail, rail.copy(mediaType = TmdbEntityMediaType.TV, hasMore = false), rail.copy(railType = TmdbEntityRailType.RECENT, items = emptyList())))
        assertEquals(listOf("Popular films", "Popular series"), rows.map { it.title })
        assertEquals(listOf(3, null), rows.map { it.nextSkip })
    }

    private fun saved(name: String, at: Long, genres: List<String> = emptyList()) =
        LibraryItem(id = name, type = "movie", name = name, genres = genres, savedAtEpochMs = at)

    @Test
    fun theLibrarysRows() {
        val items = listOf(saved("The Bay", 1, listOf("Drama")), saved("Arc", 4, listOf("drama")), saved("Cove", 3, listOf("Drama")), saved("Dune", 2, listOf("Drama", "Sci-Fi")))
        val rows = FanartPageRules.library(items, listOf(LibrarySection("movie", "Movies", items)), LibrarySourceMode.LOCAL) { it.name == "Arc" }
        assertEquals(listOf("Added last", "Not watched", "A to Z", "Drama"), rows.map { it.title })
        assertEquals(listOf("Arc", "Cove", "Dune", "The Bay"), rows[0].items.map { it.name })
        assertEquals(listOf("Arc", "The Bay", "Cove", "Dune"), rows[2].items.map { it.name })
        val trakt = FanartPageRules.library(items, listOf(LibrarySection("watchlist", "Watchlist", items)), LibrarySourceMode.TRAKT) { false }
        // Nothing watched: "Not watched" would be the same list again.
        assertEquals(listOf("Added last", "Watchlist", "A to Z", "Drama"), trakt.map { it.title })
        assertTrue(FanartPageRules.library(emptyList(), emptyList(), LibrarySourceMode.LOCAL) { false }.isEmpty())
    }

    @Test
    fun twoSourcesOfOneNameSayWhichTheyAre() {
        val a = FanartPageRules.row("k", "Popular", listOf(film("a", null))).copy(subtitle = "Films")
        val rows = FanartPageRules.folder(listOf(a, a.copy(subtitle = "Series"), a.copy(key = "n", title = "New")))
        assertEquals(listOf("Popular, films", "Popular, series", "New"), rows.map { it.title })
        assertEquals(3, rows.map { it.key }.toSet().size)
    }

    /** The Library also has the playlists, what was watched and the media servers; an empty one of these is no row. */
    @Test
    fun theLibrarysOtherRowsStandAfterTheNewest() {
        fun of(key: String, type: String = "movie", count: Int = 1) =
            FanartPageRules.row(key, key, List(count) { com.nuvio.app.features.home.MetaPreview(id = "$key$it", type = type, name = key) })
        val rows = FanartPageRules.libraryWith(
            own = listOf(of("library:latest"), of("library:unseen"), of("library:az")),
            more = listOf(of("playlists", "nuvio_playlist"), of("history", count = 0), of("server")),
        )
        assertEquals(listOf("library:latest", "library:unseen", "playlists", "server", "library:az"), rows.map { it.key })
        // Nothing saved yet: they still are there.
        assertEquals(listOf("server"), FanartPageRules.libraryWith(emptyList(), listOf(of("server"))).map { it.key })
        val playlist = com.nuvio.app.features.home.shelves.ShelfCard.Meta(rows[2].items.single())
        assertTrue(FanartRules.isPlaylist(playlist))
        for (kind in FanartKind.entries) assertEquals(listOf(playlist), FanartRules.cardsOf(kind, listOf(playlist)))
    }
}
