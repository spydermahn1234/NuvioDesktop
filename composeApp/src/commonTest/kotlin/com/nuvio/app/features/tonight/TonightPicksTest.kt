package com.nuvio.app.features.tonight

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TonightPicksTest {
    private val hour = 3_600_000L
    private val start = 1_000 * 24 * hour
    private val pool = (1..10).map { film("f$it") } + (1..10).map { show("s$it") }

    private fun picks(
        from: List<TonightTitle> = pool,
        ledger: Map<String, TonightSeen> = emptyMap(),
        now: Long = start,
        seed: Long = 1L,
        seen: Set<String> = emptySet(),
        untilBed: Int = 180,
    ) = tonightPicks(from, seen, TonightTaste.Empty, 0f, ledger, untilBed, seed, 5, now).map { it.title }

    private fun offered(titles: List<TonightTitle>) = tonightShown(emptyMap(), titles.map { it.key }, start)

    @Test
    fun watchedStartedAndSeenTitlesAreLeftOut() {
        val from = listOf(
            film("watched", watched = true),
            film("started", started = true),
            show("partSeen"),
            film("otherId").copy(tmdbId = 7),
            film("ok"),
            show("okShow"),
        )
        val ids = picks(from, seen = setOf("partSeen", "tmdb:7")).map { it.id }
        assertEquals(setOf("ok", "okShow"), ids.toSet())
    }

    @Test
    fun tooLongForBedOrOfUnknownLengthIsLeftOut() {
        val from = listOf(film("long", minutes = 200), film("unknown", minutes = null), film("ok"), show("okShow"))
        assertEquals(setOf("ok", "okShow"), picks(from, untilBed = 120).map { it.id }.toSet())
    }

    @Test
    fun filmsAndSeriesAreMixed() {
        val films = (1..8).map { film("f$it", rating = 9.0) }
        val from = films + show("s")
        assertTrue(picks(from).any { it.kind == TonightKind.Show })
        // Three films already offered tonight still make room for the series.
        val again = picks(from, offered(films.take(3)), start + hour)
        assertEquals(2, again.count { it.kind == TonightKind.Film })
        assertEquals(1, again.count { it.kind == TonightKind.Show })
    }

    @Test
    fun aSkippedTitleIsReplaced() {
        val first = picks()
        val gone = first.first()
        val next = picks(ledger = tonightSkipped(offered(first), gone.key, start), now = start + hour)
        assertEquals(3, next.size)
        assertTrue(gone !in next)
        assertTrue(next.containsAll(first.drop(1)))
    }

    @Test
    fun theThreeHoldStillThroughAnEvening() {
        val first = picks()
        assertEquals(3, first.size)
        assertEquals(first, picks(pool.reversed(), offered(first), start + 2 * hour, seed = 2L))
    }

    @Test
    fun aLaterNightBringsThreeOthers() {
        val first = picks()
        val later = picks(ledger = offered(first), now = start + 24 * hour, seed = 2L)
        assertEquals(3, later.size)
        assertTrue(later.none { it in first })
    }
}
