package com.nuvio.app.features.tonight

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TonightFreshnessTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val start = 1_000 * day
    private val pool = (1..20).map { film("f$it") }
    private val key = pool.first().key

    private fun fresh(ledger: Map<String, TonightSeen>, now: Long, from: List<TonightTitle> = pool) =
        tonightFresh(from, ledger, now).map { it.key }

    @Test
    fun tonightsDealStaysPut() {
        val first = tonightShown(emptyMap(), listOf(key), start)
        val again = tonightShown(first, listOf(key), start + 11 * hour)
        assertEquals(start, again.getValue(key).firstShownEpochMs)
        assertEquals(pool.map { it.key }, fresh(again, start + 11 * hour))
    }

    @Test
    fun aShownTitleRestsAfterTwelveHoursAndReturnsAfterThreeWeeks() {
        val ledger = tonightShown(emptyMap(), listOf(key), start)
        assertTrue(key !in fresh(ledger, start + 12 * hour))
        assertTrue(key !in fresh(ledger, start + 21 * day - 1))
        assertTrue(key in fresh(ledger, start + 21 * day))
        assertTrue(tonightShown(ledger, emptyList(), start + 21 * day).isEmpty())
    }

    @Test
    fun aStartedTitleReturnsAfterThreeDays() {
        val started = listOf(film("s", started = true)) + pool
        val ledger = tonightShown(emptyMap(), listOf(started.first().key), start)
        assertTrue(started.first().key !in fresh(ledger, start + 2 * day, started))
        assertTrue(started.first().key in fresh(ledger, start + 3 * day, started))
    }

    @Test
    fun aSkippedTitleRestsAtOnceAndShowingItDoesNotUndoThat() {
        val ledger = tonightShown(tonightSkipped(emptyMap(), key, start), listOf(key), start + 13 * hour)
        assertTrue(key !in fresh(ledger, start))
        assertTrue(key !in fresh(ledger, start + 14 * hour))
        assertTrue(key in fresh(ledger, start + 21 * day))
    }

    @Test
    fun aStarvedPoolRefillsLongestRestedFirstAndShowingOneKeepsTheSet() {
        // f1 was shown first, f2 an hour later, and so on: 15 rest, 5 are fresh, so the 7 oldest come back.
        var ledger = emptyMap<String, TonightSeen>()
        for (i in 0 until 15) ledger = tonightShown(ledger, listOf(pool[i].key), start + i * hour)
        val now = start + 2 * day
        val expected = (pool.take(7) + pool.drop(15)).map { it.key }
        assertEquals(expected, fresh(ledger, now))
        assertEquals(expected, fresh(tonightShown(ledger, listOf(pool[3].key), now), now))
    }

    @Test
    fun theLedgerSurvivesEncoding() {
        val ledger = mapOf("movie:tt1" to TonightSeen(start), "series:kitsu:7|x" to TonightSeen(start + 1, skipped = true))
        assertEquals(ledger, decodeTonightLedger(encodeTonightLedger(ledger)))
        assertTrue(decodeTonightLedger(null).isEmpty())
        assertTrue(decodeTonightLedger("").isEmpty())
        assertTrue(decodeTonightLedger("nonsense\n12\t0").isEmpty())
    }
}
