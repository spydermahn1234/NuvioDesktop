package com.nuvio.app.features.details.fanart

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.tonight.ByteOption
import com.nuvio.app.features.tonight.BytePage
import com.nuvio.app.features.tonight.ByteSection
import com.nuvio.app.features.tonight.ByteView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FanartByteInsightsTest {
    private val identity = "paired-profile"
    private val movie = MetaDetails("tt0120382", "movie", "Same Title", imdbId = "tt0120382", tmdbId = 123)
    private fun page(section: ByteSection, ref: String = "tt0120382", kind: String = "movie", text: String = "A cached guide.",
                     curve: List<Int> = emptyList()) = BytePage(section, "Same Title", kind, ref, text, tension = curve)
    private val view = ByteView(
        profile = 2, options = setOf(ByteOption.enabled), identity = identity, target = "paired-target",
        pages = listOf(
            page(ByteSection.trivia), page(ByteSection.dna, curve = listOf(20, 50, 70)),
            page(ByteSection.characters, "tmdb:123"), page(ByteSection.discovery),
            page(ByteSection.credits), page(ByteSection.recap),
            page(ByteSection.dna, "tt9999999"), page(ByteSection.trivia, ""),
            page(ByteSection.characters, kind = "series"),
        ),
    )

    private fun read(value: ByteView = view, meta: MetaDetails = movie, profile: Int? = 2, active: Int = 2,
                     owner: String? = identity, series: Boolean = false) =
        FanartByteInsights.forMovie(value, profile, active, owner, meta, series)

    @Test fun exactTrustedMovieRefsMatchAndOnlySupportedSectionsAppear() {
        val pages = read()
        assertEquals(listOf(ByteSection.dna, ByteSection.discovery, ByteSection.trivia, ByteSection.characters), pages.map { it.section })
        assertEquals(listOf(20, 50, 70), pages.first().tension)
        assertFalse(pages[0].requiresReveal)
        assertFalse(pages[1].requiresReveal)
        assertTrue(pages[2].requiresReveal)
        assertTrue(pages[3].requiresReveal)
        assertEquals("paired-target", pages.first().pairing)
        assertEquals(DetailPlace.Insights, FanartDetailsRules.places(0,0,0,0,0,0,insights = pages.size).single())
        assertTrue(FanartDetailsRules.places(0,0,0,0,0,0).isEmpty())
    }

    @Test fun aDifferentProfileOrUnpairedViewNeverShowsGuides() {
        assertTrue(read(owner = "same-index-new-profile").isEmpty())
        assertTrue(read(active = 3).isEmpty())
        assertTrue(read(profile = 3, active = 3).isEmpty())
        assertTrue(read(profile = null).isEmpty())
        assertTrue(read(value = view.copy(identity = "")).isEmpty())
        assertTrue(read(value = view.copy(target = "")).isEmpty())
        assertTrue(read(value = view.copy(options = emptySet())).isEmpty())
    }

    @Test fun noTitleFallbackNoUntrustedAliasesAndNoSeriesOrEpisodeGuides() {
        assertTrue(read(meta = movie.copy(id = "tt9999998", imdbId = "tt9999998", tmdbId = 1234)).isEmpty())
        assertTrue(read(meta = movie.copy(id = "tmdb:333", imdbId = null, tmdbId = 333)).isEmpty())
        assertTrue(read(meta = movie.copy(imdbId = "tt9999999")).isEmpty())
        assertTrue(read(meta = movie.copy(imdbTmdbIdentityTrusted = false)).isEmpty())
        assertTrue(read(meta = movie.copy(type = "series")).isEmpty())
        assertTrue(read(series = true).isEmpty())
        assertTrue(read(value = view.copy(pages = listOf(page(ByteSection.trivia, "").copy(episode = "S1 E1")))).isEmpty())
    }

    @Test fun absentTextAndBadCurveAreNotFabricated() {
        assertTrue(read(value = view.copy(pages = listOf(page(ByteSection.trivia, text = "")))).isEmpty())
        val insight = read(value = view.copy(pages = listOf(page(ByteSection.dna, curve = listOf(-1, 999))))).single()
        assertTrue(insight.tension.isEmpty())
    }
}
