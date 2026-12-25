// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.search.fanart

import com.nuvio.app.features.discover.TmdbBrowseAnime
import com.nuvio.app.features.discover.TmdbBrowseGenre
import com.nuvio.app.features.discover.TmdbBrowseMedia
import com.nuvio.app.features.discover.TmdbBrowseOptions
import com.nuvio.app.features.discover.TmdbBrowseQuery
import com.nuvio.app.features.discover.TmdbBrowseSort
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.search.DiscoverCatalogOption
import com.nuvio.app.features.search.DiscoverUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FanartSeekRulesTest {
    private fun film(name: String, year: String? = null, id: String = name, type: String = "movie") = MetaPreview(id = id, type = type, name = name, releaseInfo = year)
    private fun row(key: String, vararg items: MetaPreview) = HomeCatalogSection(key = key, title = key, subtitle = "", addonName = "", items = items.toList())

    @Test
    fun whatOnlySharesAWordIsLeftOut() {
        val loose = (1..30).map { film("Living Room $it") }
        val hits = FanartSeekRules.hits(listOf(row("a", *(loose + film("A Room for Romeo Brass")).toTypedArray())), "room for romeo")
        assertEquals("A Room for Romeo Brass", hits.first().item.name)
        assertEquals(1 + FanartSeekRules.LOOSE_KEPT, hits.size)
        // Nothing fits, as with an actor's name: then everything stays.
        assertEquals(30, FanartSeekRules.hits(listOf(row("a", *loose.toTypedArray())), "tom hanks").size)
        assertEquals(3, FanartSeekRules.fit("Romeo + Juliet", "romeo and juliet"))
    }

    @Test
    fun theNameThatWasTypedComesFirst() {
        val hits = FanartSeekRules.hits(listOf(row("a", film("A Bridge Too Far"), film("Heat Wave"), film("Dead Heat"), film("The Heat"), film("Heat", "1995"))), "heat")
        assertEquals(listOf("The Heat", "Heat", "Heat Wave", "Dead Heat", "A Bridge Too Far"), hits.map { it.item.name })
        assertEquals(0, FanartSeekRules.fit("Schindler’s List", "schindlers list"))
    }

    @Test
    fun aTitleFromTwoAddonsIsThereOnce() {
        val rows = listOf(
            row("a", film("Heat", "1995", "tt1")),
            row("b", film("Heat", "1995", "tmdb:949"), film("Heat", "1986", "tt2")),
            row("c", film("Heat", "1995", "tt1"), film("Heat", "1995", "tt9", "series")),
        )
        assertEquals(listOf("tt1", "tt9", "tt2").toSet(), FanartSeekRules.hits(rows, "heat").map { it.item.id }.toSet())
    }

    @Test
    fun theWordsUnderTheResultsNeedBothKinds() {
        val both = FanartSeekRules.once(listOf(film("One"), film("Two"), film("Three", type = "series")))
        assertEquals(listOf(3, 2, 1), FanartSeekRules.kinds(both).map { it.second })
        assertTrue(FanartSeekRules.kinds(both.take(2)).isEmpty())
    }

    @Test
    fun theSlicesStandSideBySide() {
        for (from in listOf(-1f, -0.4f, 0f, 0.5f, 2f)) {
            val a = FanartSeekRules.slice(from)
            val b = FanartSeekRules.slice(from + 1f)
            assertTrue(b.x - (a.x + a.w) in 10f..24f, "a gap of ${b.x - a.x - a.w} at $from")
        }
        assertEquals(FanartSeekRules.FIRST, FanartSeekRules.slice(0f).x)
    }

    private val tmdb = DiscoverUiState(
        tmdbSelected = true, tmdbAvailable = true,
        tmdbOptions = TmdbBrowseOptions(genres = listOf(TmdbBrowseGenre(80, "Crime"), TmdbBrowseGenre(28, "Action"), TmdbBrowseGenre(10770, "TV Movie"))),
    )

    @Test
    fun theSentenceSaysWhatTheBrowserIsSetTo() {
        val query = TmdbBrowseQuery(sort = TmdbBrowseSort.TopRated, genres = listOf(80), yearFrom = 1990, yearTo = 1999, language = "ko", runtimeMax = 120)
        val parts = FanartSeekRules.sentence(tmdb.copy(tmdbQuery = query), 2026)
        assertEquals(listOf("Best rated", "crime", "films", "from the 1990s", "in Korean", "under two hours"), parts.map { it.label })
        assertEquals("Best rated crime films from the 1990s in Korean under two hours", FanartSeekRules.short(parts))
        val open = FanartSeekRules.sentence(tmdb, 2026)
        assertEquals("Popular films", FanartSeekRules.short(open))
        assertTrue(open.none { part -> part.options.map { it.key }.let { it.size != it.toSet().size } || part.options.any { "tv movie" in it.label } })
    }

    @Test
    fun everyWordCanBeTurnedToEveryOptionAndIsThenThatOption() {
        for (media in TmdbBrowseMedia.entries) {
            val start = TmdbBrowseQuery(media = media)
            for (part in FanartSeekRules.sentence(tmdb.copy(tmdbQuery = start), 2026)) for (option in part.options) {
                val next = FanartSeekRules.chosen(start, part.id, option.key)
                assertEquals(option.key, FanartSeekRules.sentence(tmdb.copy(tmdbQuery = next), 2026).first { it.id == part.id }.at, "${part.id} ${option.label}")
                assertEquals(next, FanartSeekRules.sayable(next, 2026), "${part.id} ${option.label} is lost")
            }
        }
    }

    @Test
    fun fromFilmsToSeriesTheKindGoesAlong() {
        fun genres(vararg ids: Int, media: TmdbBrowseMedia, to: TmdbBrowseMedia) =
            FanartSeekRules.chosen(TmdbBrowseQuery(media = media, genres = ids.toList(), runtimeMax = 90), "media", to.name)
        assertEquals(listOf(80), genres(80, media = TmdbBrowseMedia.Movie, to = TmdbBrowseMedia.Tv).genres)
        assertEquals(listOf(10759), genres(28, media = TmdbBrowseMedia.Movie, to = TmdbBrowseMedia.Tv).genres)
        assertEquals(listOf(878), genres(10765, media = TmdbBrowseMedia.Tv, to = TmdbBrowseMedia.Movie).genres)
        // Horror has no series genre.
        assertEquals(emptyList(), genres(27, media = TmdbBrowseMedia.Movie, to = TmdbBrowseMedia.Tv).genres)
        assertEquals(null, genres(80, media = TmdbBrowseMedia.Movie, to = TmdbBrowseMedia.Tv).runtimeMax)
    }

    @Test
    fun whatTheSentenceCannotSayDoesNotNarrowTheResults() {
        val old = TmdbBrowseQuery(sort = TmdbBrowseSort.Oldest, genres = listOf(80, 18), yearFrom = 1993, minRating = 7.0, certification = "R", networks = listOf(213), anime = TmdbBrowseAnime.Exclude)
        assertEquals(TmdbBrowseQuery(genres = listOf(80), anime = TmdbBrowseAnime.Exclude), FanartSeekRules.sayable(old, 2026))
    }

    @Test
    fun withoutTmdbTheSentenceIsAnAddonsCatalog() {
        val catalogs = listOf(
            DiscoverCatalogOption("1", "One", "", "movie", "top", "Popular", listOf("Crime")),
            DiscoverCatalogOption("2", "Two", "", "movie", "top", "Popular"),
        )
        val state = DiscoverUiState(typeOptions = listOf("movie", "series"), selectedType = "movie", catalogOptions = catalogs, selectedCatalogKey = "1")
        val parts = FanartSeekRules.sentence(state, 2026)
        assertEquals(listOf("films", "Popular, One", "any kind"), parts.map { it.label })
        assertEquals(2, FanartSeekRules.sentence(state.copy(selectedCatalogKey = "2"), 2026).size)
    }

    @Test
    fun twoEntriesWithTheVerySamePictureAreOne() {
        fun film(id: String, name: String, banner: String?) = com.nuvio.app.features.home.MetaPreview(id = id, type = "movie", name = name, banner = banner)
        val cards = FanartSeekRules.once(listOf(film("a", "Romeo", "p1"), film("b", "Romeo no Aoi Sora", "p1"), film("c", "Other", "p2"), film("d", "None", null), film("e", "Nor here", null)))
        assertEquals(listOf("a", "c", "d", "e"), cards.map { it.item.id })
    }

    @Test
    fun aSearchThatWasOnlyTheStartOfAnotherIsLeftOut() {
        assertEquals(listOf("holdovers", "room for romeo"), FanartSeekRules.past(listOf("holdovers", "room for romeo", "Room for rome")))
    }
}
