// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import com.nuvio.app.features.iptv.smart.Evening.ahead
import com.nuvio.app.features.iptv.smart.Evening.ask
import com.nuvio.app.features.iptv.smart.Evening.at
import com.nuvio.app.features.iptv.smart.Evening.bass
import com.nuvio.app.features.iptv.smart.Evening.divers
import com.nuvio.app.features.iptv.smart.Evening.engine
import com.nuvio.app.features.iptv.smart.Evening.film
import com.nuvio.app.features.iptv.smart.Evening.film2
import com.nuvio.app.features.iptv.smart.Evening.mix
import com.nuvio.app.features.iptv.smart.Evening.mix2
import com.nuvio.app.features.iptv.smart.Evening.now
import com.nuvio.app.features.iptv.smart.Evening.orbit
import com.nuvio.app.features.iptv.smart.Evening.prefs
import com.nuvio.app.features.iptv.smart.Evening.united
import com.nuvio.app.features.iptv.smart.Evening.winter
import com.nuvio.app.features.iptv.smart.Evening.zone
import com.nuvio.app.features.library.LibraryItem
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:smart-guide - what is chosen and why (Checks.md of the brief). */
class EpgRulesTest {
    @Test
    fun `the three of the evening, in the order they are on, with their reasons`() {
        assertEquals(listOf(65, 45, 40), listOf(film, orbit, bass).map { EpgRules.score(it, ask()) })
        assertEquals(listOf(orbit, film, bass) to true, EpgRules.forYou(ahead, ask()))
        assertEquals("On your watchlist", EpgRules.reason(film, ask()))
        assertEquals("From your interest in space", EpgRules.reason(orbit, ask()))
        // Always the same, whatever order the guide is read in.
        assertEquals(EpgRules.forYou(ahead, ask()), EpgRules.forYou(ahead.reversed(), ask()))
    }

    @Test
    fun `with nothing known it is only what starts first, and says so`() {
        val plain = ahead.map { it.copy(favourite = false, followed = false) }
        val (three, known) = EpgRules.forYou(plain, ask(prefs = EpgPrefs(), list = emptySet()))
        assertFalse(known)
        assertEquals(listOf("The Last Orbit", "Inside the Engine", "Night Divers"), three.map { it.title })
        assertEquals(EpgPrefs(), EpgPrefs(interests = emptySet(), scope = EpgScope.First, hideScores = false, notes = false))
    }

    @Test
    fun `one that is on needs 25 minutes to go`() {
        assertTrue(orbit in EpgRules.forYou(ahead, ask(now = orbit.endMs - 25 * MIN)).first)
        assertFalse(orbit in EpgRules.forYou(ahead, ask(now = orbit.endMs - 25 * MIN + 1)).first)
    }

    @Test
    fun `on from its start up to its end`() {
        assertFalse(orbit.on(orbit.startMs - 1)); assertTrue(orbit.on(orbit.startMs)); assertTrue(orbit.on(orbit.endMs - 1)); assertFalse(orbit.on(orbit.endMs))
    }

    @Test
    fun `starting soon is the next hour by time`() {
        assertEquals(listOf(orbit, engine, divers), EpgRules.soon(ahead, ask()))
        // Begun just now it keeps its place, so that what has the keys does not jump away.
        assertEquals(orbit, EpgRules.soon(ahead, ask(now = orbit.startMs)).first())
    }

    @Test
    fun `beyond favourites an interest comes first, and a hidden channel is nowhere`() {
        val sea = ask(prefs = EpgPrefs(interests = setOf("sea")))
        assertEquals(25, EpgRules.score(divers, sea))
        assertEquals(listOf(divers), EpgRules.beyond(ahead, sea, { it.kind == EpgKind.Documentary }))
        assertEquals("From your interest in deep-sea exploration", EpgRules.reason(divers, sea))
        assertEquals(divers, EpgRules.beyond(ahead, sea, { true }).first())
    }

    @Test
    fun `the watchlist goes by the thing itself and never by its name`() {
        assertEquals(listOf(film, film2), EpgRules.watchlist(ahead, ask()))
        val other = ahead.map { if (it === film2) it.copy(contentId = "film-43") else it }
        assertEquals(listOf(film), EpgRules.watchlist(other, ask()))
        assertFalse(EpgRules.repeat(other.first { it.contentId == "film-43" }, other))
        assertTrue(EpgRules.repeat(film2, ahead))
        fun item(year: String?) = LibraryItem(id = "tt1", type = "movie", name = "Midnight Signal", releaseInfo = year, savedAtEpochMs = 0L)
        assertEquals(setOf(EpgRules.contentId("Midnight signal", true, 1979, null)), EpgSources.watchlist(listOf(item("1979"), item(null))))
        assertNull(EpgRules.contentId("Midnight Signal", true, null, null))
        assertNull(EpgRules.contentId("The Mixing Desk", false, null, "Episode 4"))
        assertEquals("episode|the mixing desk|S1E17", EpgRules.contentId("The Mixing Desk", false, null, "S1 E17"))
    }

    @Test
    fun `the week by days of the calendar, over the new year`() {
        val week = EpgRules.week(ahead, ask(), zone)
        assertEquals((28..31).map { LocalDate.of(2026, 12, it) } + LocalDate.of(2027, 1, 1), week.map { it.date })
        assertEquals(listOf(film, united, mix2, film2, winter), week.map { it.best })
        assertEquals("A team you follow", EpgRules.reason(united, ask()))
        // A day without a guide is there, and empty; a guide without programmes has no week.
        assertNull(EpgRules.week(ahead - mix2, ask(), zone).first { it.date.dayOfMonth == 30 }.best)
        assertTrue(EpgRules.week(emptyList(), ask(), zone).isEmpty())
    }

    @Test
    fun `days are calendar days when the clocks change`() {
        val late = at("2027-03-27T22:00:00Z")
        val sunday = Evening.airing("A", "Horizon", at("2027-03-28T22:30:00Z"), at("2027-03-28T23:30:00Z"))
        // 22:30 UTC is 23:30 in summer time: still Sunday, though it is less than two days of 24 hours on.
        assertEquals(LocalDate.of(2027, 3, 28), EpgRules.week(listOf(sunday), EpgAsk(late, late, prefs), zone).last().date)
    }

    @Test
    fun `the same thing on two channels is one line, on the viewer's own`() {
        val twin = orbit.copy(channelKey = "another", channel = "Another", favourite = false)
        assertEquals(listOf(orbit), EpgRules.once(listOf(twin, orbit)))
    }

    @Test
    fun `what was missed has a recording or is certainly on again`() {
        val past = listOf(mix)
        assertEquals(listOf(mix), EpgRules.missed(past, ahead, ask()))
        assertEquals(mix2, EpgRules.again(mix, ahead, now))
        // No recording: Wednesday, for as long as that is to come.
        assertEquals(listOf("The Mixing Desk"), EpgRules.missed(listOf(mix.copy(replay = false)), ahead, ask()).map { it.title })
        assertTrue(EpgRules.missed(listOf(mix.copy(replay = false)), ahead, ask(now = mix2.startMs)).isEmpty())
        assertTrue(EpgRules.missed(listOf(mix.copy(replay = false, contentId = null)), ahead, ask()).isEmpty())
    }

    @Test
    fun `scores are hidden for sport only`() {
        val match = united.copy(title = "United 3-1 City: highlights", desc = "United won 3-1.")
        assertEquals("United v City: highlights", EpgRules.title(match, true))
        assertEquals("", EpgRules.desc(match, true))
        assertEquals(match.title, EpgRules.title(match, false))
        assertEquals("9-1-1", EpgRules.title(orbit.copy(title = "9-1-1", kind = null), true))
    }

    @Test
    fun `another side of the club is another team`() {
        for (t in listOf("Man Utd Women v City", "Manchester United U21 v Leeds", "United Legends v Ajax", "United Under-18s v Hull")) assertTrue(EpgRules.otherTeam(t, "Manchester United v Leeds United"), t)
        assertFalse(EpgRules.otherTeam("Live: Man Utd v Leeds", "Manchester United v Leeds United"))
    }

    @Test
    fun `an interest is a word of the guide and not a part of one`() {
        assertTrue(EpgTopic.Space.isAbout("A telescope and its astronauts"))
        assertFalse(EpgTopic.Art.isAbout("The party starts"))
        assertEquals(setOf("music", "history"), EpgTopic.of("The history of jazz"))
    }

    @Test
    fun `a line that has gone gives the keys to its neighbour`() {
        assertEquals(1, EpgShellRules.row(listOf("a", "b", "c"), EpgFocus("b", 1)))
        assertEquals(1, EpgShellRules.row(listOf("a", "c"), EpgFocus("b", 1)))
        assertEquals(1, EpgShellRules.row(listOf("a", "c"), EpgFocus("d", 5)))
        assertEquals(0, EpgShellRules.row(emptyList(), EpgFocus("d", 5)))
    }
}
