// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShowRulesTest {
    private val pro = ShowFixture.PRO
    private val off: (ShowItem) -> Boolean = { it.ready }

    @Test
    fun whoKnowsNuvio() {
        assertFalse(ShowRules.seasoned(ShowFacts(fresh = true)))
        assertFalse(ShowRules.seasoned(ShowFacts(fresh = true, addons = 1)), "one add-on is a beginning")
        assertTrue(ShowRules.seasoned(ShowFacts(fresh = true, addons = 1, tmdb = true)))
        assertTrue(ShowRules.seasoned(ShowFacts(fresh = true, watched = 40)), "a history that came with the account")
        assertTrue(ShowRules.seasoned(ShowFacts(fresh = false)), "an installation from before")
    }

    @Test
    fun onlyWhatWorksHereAndIsNotInUse() {
        assertEquals(ShowItem.entries, ShowRules.news(pro, emptySet(), off))
        val bare = ShowRules.news(ShowFacts(), emptySet(), off)
        assertTrue(bare.none { it.need != ShowNeed.Nothing })
        assertFalse(ShowItem.Matchday in ShowRules.news(pro, emptySet()) { it == ShowItem.Matchday })
        assertFalse(ShowItem.Curator in ShowRules.news(pro, setOf("Curator"), off))
        assertTrue(ShowRules.newsPages(emptyList()).isEmpty())
    }

    @Test
    fun theSetupLeavesOutWhatIsDone() {
        val all = ShowRules.setupPages(ShowFacts(fresh = true), off, asked = false)
        assertEquals(ShowStep.entries.map(ShowPage::Setup), all.take(6))
        assertFalse(ShowPage.Setup(ShowStep.Links) in ShowRules.setupPages(pro, off, asked = false))
        assertTrue(ShowPage.Setup(ShowStep.Links) in ShowRules.setupPages(pro, off, asked = true))
        assertEquals(ShowPage.Reveal, all.last())
    }

    @Test
    fun theTrailerNeverFlashesFast() {
        for (n in 1..12) {
            val c = ShowCuts(n)
            // Half a second for each beat: pictures change every 0.4 s at the quickest.
            val changes = (0 until 400).map { c.quick(c.build + it / 100f) }.zipWithNext().count { it.first != it.second }
            assertEquals(4, changes)
            assertEquals(n - 1, c.feature(c.build - 0.1f))
            assertNull(c.feature(c.build.toFloat()))
        }
    }

    @Test
    fun theDropOfASong() {
        val cuts = ShowCuts(6)
        // 120 a minute, quiet for 40 beats, then loud.
        val beats = DoubleArray(200) { 300.0 + it * 500 }
        val song = assertNotNull(ShowSong.of(beats, { it % 4 == 0 }, { from, _ -> if (from >= 300 + 40 * 500) 0.9f else 0.3f }, cuts))
        assertEquals((300 + (40 - cuts.drop) * 500).toLong(), song.startMs)
        assertTrue(abs(song.beat(300.0 + 40 * 500) - cuts.drop) < 0.001f)
        assertTrue(abs(song.beat(300.0 + 40 * 500 + 250) - cuts.drop - 0.5f) < 0.001f)
        assertNull(ShowSong.of(beats, { it % 4 == 0 }, { _, _ -> 0.5f }, cuts), "a song that never gets loud")
        assertNull(ShowSong.of(DoubleArray(200) { it * 1_000.0 }, { true }, { f, _ -> f.toFloat() }, cuts), "too slow to cut to")
    }

    @Test
    fun theClockOfASongNeverRunsBack() {
        val c = ShowClock()
        assertEquals(1_000.0, c.now(1_000, true, 0))
        assertEquals(1_300.0, c.now(1_000, true, 300))
        assertEquals(1_300.0, c.now(1_250, true, 310))
        assertEquals(5_000.0, c.now(5_000, true, 320))
        assertEquals(5_000.0, c.now(5_000, false, 900))
    }

    @Test
    fun theSoundsAreThere() {
        val cuts = ShowCuts(9)
        val score = ShowTune.score(cuts)
        assertEquals((cuts.end + 3) * 0.5, score.size / ShowTune.RATE.toDouble(), 0.01)
        fun loud(beat: Double) = (0 until 2_000).maxOf { abs(score[(beat * 0.5 * ShowTune.RATE).toInt() + it].toInt()) }
        assertTrue(loud(cuts.drop.toDouble()) > 2 * loud(cuts.drop - 0.4), "the drop comes out of a stop")
        for (s in listOf(ShowTune.tick(), ShowTune.pass(), ShowTune.thud(true), ShowTune.thud(false), ShowTune.through())) assertTrue(s.maxOf { abs(it.toInt()) } > 2_000)
    }
}
