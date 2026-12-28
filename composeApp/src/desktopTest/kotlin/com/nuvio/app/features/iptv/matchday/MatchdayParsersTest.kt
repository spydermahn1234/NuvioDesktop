// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.MatchPhase
import com.nuvio.app.features.livescores.parseEspnSummary
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** fork:matchday - ESPN's own answers (cut down, saved on Dec 28 2026), and how often anybody is asked. */
class MatchdayParsersTest {
    @Test
    fun `a finished match`() {
        val r = assertNotNull(MatchdayParsers.report(Demo.saved("espn_finished"), "401878773", 1L))
        assertEquals("Old Trafford", r.venue)
        assertEquals(MatchPhase.Finished, r.phase)
        assertEquals(listOf("Possession %", "Shots", "On target", "Corners"), r.stats.map { it.label })
        assertEquals(49.6, r.stats.first().home)
        r.lineups.forEach { l -> assertEquals(5, assertNotNull(MatchdayRules.lines(l)).size); assertTrue(!l.confirmed) }
        assertEquals(20, r.table.size)
        val m = parseEspnSummary(Demo.saved("espn_finished"), LiveSport.Football, "401878773")!!
        assertTrue(MatchdayRules.fits(r, m) && MatchdayRules.eligible(m))
        assertEquals(listOf("73'" to "1–0, Mbeumo", "90'+2'" to "1–1, Solanke"), MatchdayRules.goalLines(m))
        assertEquals("Diallo" to "Udogie", MatchdayRules.duel(r, m)!!.let { MatchdayRules.surname(it.ours.name) to MatchdayRules.surname(it.theirs.name) })
        assertNull(MatchdayParsers.report(Demo.saved("espn_finished"), "1", 1L))
        assertNull(MatchdayParsers.report("<html>", "401878773", 1L))
    }

    @Test
    fun `before a match the season's totals are not its statistics, and no eleven is made up`() {
        val r = assertNotNull(MatchdayParsers.report(Demo.saved("espn_before"), "401879188", 1L))
        assertEquals(MatchPhase.Before, r.phase)
        assertTrue(r.stats.isEmpty() && r.lineups.isEmpty() && r.table.size == 20)
    }

    @Test
    fun `the games before`() {
        val g = MatchdayParsers.games(Demo.saved("espn_past"), "360")
        assertTrue(g.isNotEmpty() && g.all { it.finished && it.us != null })
        assertTrue(g.any { it.competition == "eng.1" } && g.any { it.competition == "uefa.champions" })
        assertEquals(Triple(2, 0, true), g.first().let { Triple(it.us, it.them, it.home) })
    }

    private class Fake(val answer: suspend (LiveMatch) -> MatchdayReport?) : MatchdaySource {
        val asked = AtomicInteger()
        override fun knows(match: LiveMatch) = true
        override suspend fun report(match: LiveMatch): MatchdayReport? { asked.incrementAndGet(); return answer(match) }
        override suspend fun calendar(match: LiveMatch, teamId: String) = Demo.calendar
    }

    /** Time that is set by hand: a wait is over when [to] has passed it. */
    private class Clock {
        var now = 1L
        private val waits = ArrayList<Pair<Long, CompletableDeferred<Unit>>>()
        suspend fun pause(ms: Long) { CompletableDeferred<Unit>().also { waits += (now + ms) to it }.await() }
        fun pass(ms: Long) { now += ms; waits.filter { it.first <= now }.also { waits.removeAll(it.toSet()) }.forEach { it.second.complete(Unit) } }
    }

    private fun loader(source: MatchdaySource, clock: Clock) = MatchdayLoader(CoroutineScope(Dispatchers.Unconfined), source, { clock.now }, clock::pause)

    @Test
    fun `it is asked once for each phase, and again for another result`() {
        val clock = Clock()
        val source = Fake { Demo.report(it, clock.now) }
        val l = loader(source, clock)
        repeat(5) { l.want(Demo.match(0)) }
        assertEquals(1, source.asked.get())
        assertEquals(Demo.tableBefore, l.before.value[Demo.match(0).id])
        clock.pass(60_000)
        // A goal is the feed's own business.
        l.want(Demo.match(1)); l.want(Demo.match(1).copy(homeScore = 2))
        assertEquals(2, source.asked.get())
        clock.pass(60_000)
        l.want(Demo.match(4))
        // Right after an answer it waits a little.
        l.want(Demo.match(4).copy(homeScore = 1))
        assertEquals(3, source.asked.get())
        clock.pass(30_000)
        assertEquals(4, source.asked.get())
        // The table before stays the one before.
        assertEquals(Demo.tableBefore, l.before.value[Demo.match(0).id])
        l.clear()
        assertTrue(l.reports.value.isEmpty() && l.before.value.isEmpty())
    }

    @Test
    fun `no answer means a longer wait each time, and nothing is asked by itself`() {
        val clock = Clock()
        val source = Fake { null }
        val l = loader(source, clock)
        l.want(Demo.match(0))
        clock.pass(3_600_000)
        assertEquals(1, source.asked.get())
        l.want(Demo.match(0))
        assertEquals(2, source.asked.get())
        l.want(Demo.match(0))
        clock.pass(59_000)
        assertEquals(2, source.asked.get())
        clock.pass(1_000)
        assertEquals(3, source.asked.get())
    }

    @Test
    fun `an answer for pages that were left is thrown away`() {
        val gate = CompletableDeferred<Unit>()
        val l = loader(Fake { gate.await(); Demo.report(it, 0L) }, Clock())
        l.want(Demo.match(0))
        l.drop()
        gate.complete(Unit)
        assertTrue(l.reports.value.isEmpty())
    }
}
