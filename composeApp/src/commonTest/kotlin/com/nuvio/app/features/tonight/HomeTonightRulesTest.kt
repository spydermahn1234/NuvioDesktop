package com.nuvio.app.features.tonight

import kotlin.test.Test
import kotlin.test.assertEquals

// fork:home-style tonight - the words and tab order of the home-style What to watch screen.
class HomeTonightRulesTest {
    private val clock: (Int) -> String = { m ->
        val d = ((m % 1440) + 1440) % 1440
        "${(d / 60).toString().padStart(2, '0')}:${(d % 60).toString().padStart(2, '0')}"
    }

    @Test
    fun threeCardsIsTheFirstTab() {
        val order = HomeTonightRules.tabOrder(
            listOf(TonightMode.ThreeQuestions, TonightMode.ThreeCards, TonightMode.Knockout),
        )
        assertEquals(listOf(TonightMode.ThreeCards, TonightMode.ThreeQuestions, TonightMode.Knockout), order)
    }

    @Test
    fun filmFacts() {
        val film = TonightTitle(type = "movie", id = "tt1", name = "Paddington 2", kind = TonightKind.Film, runtimeMinutes = 104)
        // 19:46, bed at 23:00: 194 minutes until bed.
        assertEquals(
            "SAFE · 1H 44M · ENDS 21:30 · 90 MIN TO SPARE",
            HomeTonightRules.facts("SAFE", film, 19 * 60 + 46, 194, clock),
        )
        assertEquals(
            "SAFE · 1H 44M · ENDS 21:30 · 4 MIN PAST BED",
            HomeTonightRules.facts("SAFE", film, 19 * 60 + 46, 100, clock),
        )
    }

    @Test
    fun resumedFilmShowsTimeLeft() {
        val film = TonightTitle(
            type = "movie", id = "tt2", name = "Moon", kind = TonightKind.Film, runtimeMinutes = 97, resumeMinutesLeft = 30,
        )
        assertEquals("NEW TO YOU · 30M LEFT · ENDS 20:16 · 164 MIN TO SPARE", HomeTonightRules.facts("NEW TO YOU", film, 19 * 60 + 46, 194, clock))
    }

    @Test
    fun showFacts() {
        val show = TonightTitle(
            type = "series", id = "tt3", name = "The Wire", kind = TonightKind.Show, runtimeMinutes = 58, nextEpisodeLabel = "S2 E3",
        )
        assertEquals("WILDCARD · NEXT S2 E3 · 58 MIN EPS · 3 BEFORE BED", HomeTonightRules.facts("WILDCARD", show, 19 * 60 + 46, 194, clock))
    }

    @Test
    fun subline() {
        assertEquals("BED AT 23:00 · FROM EVERYTHING THAT FITS", HomeTonightRules.subline("23:00", true, emptyList()))
        assertEquals("BED AT 23:00 · NOT FILTERING · LIGHT · NEW", HomeTonightRules.subline("23:00", false, listOf("Light", "Either", "New")))
    }
}
