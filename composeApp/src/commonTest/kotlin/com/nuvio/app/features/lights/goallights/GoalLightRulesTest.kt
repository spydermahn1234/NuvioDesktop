package com.nuvio.app.features.lights.goallights
// FORK (Spyder): Nick's goal lights, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.home.shelves.ShelfArtBulbKind
import com.nuvio.app.features.home.shelves.ShelfBulbColour
import com.nuvio.app.features.lights.GoveeDevice
import com.nuvio.app.features.lights.LightsSettings
import com.nuvio.app.features.livescores.IncidentKind
import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.MatchIncident
import com.nuvio.app.features.livescores.MatchPhase
import com.nuvio.app.features.livescores.ScoreEvent
import com.nuvio.app.features.livescores.ScoreEventKind
import com.nuvio.app.features.livescores.detectScoreEvents
import com.nuvio.app.features.livescores.incidentKey
import com.nuvio.app.features.music.beatlights.BeatLightsSettings
import com.nuvio.app.features.music.beatlights.GoveeLanLight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:goal-lights - which scores light the room, the pattern, the gates and the settings. */
class GoalLightRulesTest {
    private val united = LiveTeam(LiveSport.Football, "360", "Manchester United", "Man United")
    private val liverpool = LiveTeam(LiveSport.Football, "364", "Liverpool", "Liverpool")
    private val arsenal = LiveTeam(LiveSport.Football, "359", "Arsenal", "Arsenal")

    private fun football(
        home: Int?,
        away: Int?,
        phase: MatchPhase = MatchPhase.Live,
        incidents: List<MatchIncident> = emptyList(),
    ) = LiveMatch(LiveFeed.Espn, "m1", LiveSport.Football, "eng.1", "Premier League", united, liverpool, home, away, phase, "STATUS_SECOND_HALF", "67'", 0L, incidents)

    private fun row(kind: IncidentKind, clock: String, teamId: String, player: String) =
        MatchIncident(incidentKey(kind, clock, teamId, player), kind, teamId, clock, player, null)

    /** The events between two looks, the way LiveScoreEngine sees them. */
    private fun events(before: LiveMatch, after: LiveMatch): List<ScoreEvent> {
        val seen = detectScoreEvents(null, before, favourite = true, seen = emptySet()).seen
        return detectScoreEvents(before, after, true, seen).events
    }

    private fun single(before: LiveMatch, after: LiveMatch): ScoreEvent = events(before, after).single()

    @Test
    fun aFavouriteGoalFlashesAnOpponentGoalDims() {
        val home = single(football(0, 0), football(1, 0, incidents = listOf(row(IncidentKind.Goal, "12'", "360", "Bruno Fernandes"))))
        assertEquals(GoalLightCue(GoalLightAction.Flash, united, home.match, home.key), GoalLightRules.cueFor(home, listOf(united)))
        val away = single(football(0, 0), football(0, 1, incidents = listOf(row(IncidentKind.Goal, "30'", "364", "Mohamed Salah"))))
        assertEquals(GoalLightCue(GoalLightAction.Dim, united, away.match, away.key), GoalLightRules.cueFor(away, listOf(united)))
        // Both sides favourites: the scorer flashes. Neither: nothing.
        assertEquals(GoalLightCue(GoalLightAction.Flash, liverpool, away.match, away.key), GoalLightRules.cueFor(away, listOf(united, liverpool)))
        assertNull(GoalLightRules.cueFor(away, listOf(arsenal)))
        assertNull(GoalLightRules.cueFor(away, emptyList()))
    }

    @Test
    fun anOwnGoalCreditedToTheFavouriteFlashes() {
        // Filed under Liverpool's id by the feed, but United's score rose.
        val event = single(football(0, 0), football(1, 0, incidents = listOf(row(IncidentKind.OwnGoal, "40'", "364", "Virgil van Dijk"))))
        assertEquals(ScoreEventKind.Goal, event.kind)
        assertEquals(GoalLightCue(GoalLightAction.Flash, united, event.match, event.key), GoalLightRules.cueFor(event, listOf(united)))
    }

    @Test
    fun cardsVarAndFullTimeLightNothing() {
        val red = single(football(1, 0), football(1, 0, incidents = listOf(row(IncidentKind.RedCard, "55'", "364", "Ibrahima Konate"))))
        assertEquals(ScoreEventKind.RedCard, red.kind)
        assertNull(GoalLightRules.cueFor(red, listOf(united, liverpool)))

        val ruledOut = single(football(2, 0), football(1, 0))
        assertEquals(ScoreEventKind.Var, ruledOut.kind)
        assertNull(GoalLightRules.cueFor(ruledOut, listOf(united, liverpool)))

        val fullTime = single(football(1, 0), football(1, 0, phase = MatchPhase.Finished))
        assertEquals(ScoreEventKind.FullTime, fullTime.kind)
        assertNull(GoalLightRules.cueFor(fullTime, listOf(united, liverpool)))
    }

    @Test
    fun aRugbyTryFlashes() {
        val bath = LiveTeam(LiveSport.Rugby, "25898", "Bath Rugby", "Bath")
        val sale = LiveTeam(LiveSport.Rugby, "25907", "Sale Sharks", "Sale")
        fun rugby(home: Int, away: Int, incidents: List<MatchIncident> = emptyList()) =
            LiveMatch(LiveFeed.Espn, "r1", LiveSport.Rugby, "rugby.267979", "Premiership Rugby", bath, sale, home, away, MatchPhase.Live, "STATUS_FIRST_HALF", "20'", 0L, incidents)
        val event = single(rugby(0, 0), rugby(5, 0, listOf(row(IncidentKind.Try, "12'", "25898", "Finn Russell"))))
        assertEquals(ScoreEventKind.Try, event.kind)
        assertEquals(GoalLightCue(GoalLightAction.Flash, bath, event.match, event.key), GoalLightRules.cueFor(event, listOf(bath)))
    }

    @Test
    fun theFlashAlternatesForFourSecondsAndTheDimIsShort() {
        val red = ShelfBulbColour(218, 41, 28)
        val white = ShelfBulbColour(255, 255, 255)
        val flash = GoalLightRules.steps(GoalLightAction.Flash, red, white)
        assertEquals(8, flash.size)
        assertEquals(4_000L, flash.sumOf { it.holdMs })
        flash.forEachIndexed { i, step ->
            assertEquals(if (i % 2 == 0) red else white, step.colour)
            assertEquals(GoalLightRules.FLASH_PERCENT, step.percent)
        }
        val dim = GoalLightRules.steps(GoalLightAction.Dim, red, white).single()
        assertNull(dim.colour)
        assertEquals(GoalLightRules.DIM_PERCENT, dim.percent)
        assertEquals(GoalLightRules.DIM_MS, dim.holdMs)
    }

    @Test
    fun theGateAndTheFilmGate() {
        val gate = GoalLightGate()
        assertTrue(gate.take(100_000L))
        assertFalse(gate.take(105_000L)) // 5 s later: refused
        assertTrue(gate.take(121_000L)) // 21 s after the first: through
        assertTrue(GoalLightRules.runs(GoalScreen.Idle, duringFilms = false) && GoalLightRules.runs(GoalScreen.LiveTv, duringFilms = false))
        assertFalse(GoalLightRules.runs(GoalScreen.Film, duringFilms = false))
        assertTrue(GoalLightRules.runs(GoalScreen.Film, duringFilms = true))
    }

    @Test
    fun lanBulbsOnlyAndDreamViewAndBeatLightsKeepTheirs() {
        val beat = BeatLightsSettings(wizAddress = "192.168.1.40", goveeFound = listOf(GoveeLanLight("g1", "192.168.1.41", "H6199")))
        val lights = LightsSettings(goveeApiKey = "key", goveeDevices = listOf(GoveeDevice("H6008", "dev1", "Lamp")))
        val (wiz, govee) = GoalLightRules.bulbs(beat, lights).also { bulbs ->
            assertEquals(listOf(ShelfArtBulbKind.Wiz, ShelfArtBulbKind.GoveeLan), bulbs.map { it.kind })
        }
        assertFalse(GoalLightRules.usable(govee, GoalScreen.Film, beatHolds = false))
        assertTrue(GoalLightRules.usable(govee, GoalScreen.LiveTv, beatHolds = false))
        assertTrue(GoalLightRules.usable(wiz, GoalScreen.Film, beatHolds = false))
        assertFalse(GoalLightRules.usable(wiz, GoalScreen.Idle, beatHolds = true))
    }

    @Test
    fun settingsAreOffByDefaultAndRoundTrip() {
        assertEquals(GoalLightSettings(enabled = false, duringFilms = false, bulbs = emptyList()), GoalLightSettings())
        var saved: String? = null
        GoalLightSettingsRepository.persist = { saved = it }
        try {
            GoalLightSettingsRepository.setEnabled(true)
            GoalLightSettingsRepository.setDuringFilms(true)
            listOf("wiz:192.168.1.40", "goveelan:g1", "goveelan:g1").forEach(GoalLightSettingsRepository::toggleBulb)
            val expected = GoalLightSettings(enabled = true, duringFilms = true, bulbs = listOf("wiz:192.168.1.40"))
            assertEquals(expected, GoalLightSettingsRepository.state.value)
            GoalLightSettingsRepository.load("{}")
            assertEquals(GoalLightSettings(), GoalLightSettingsRepository.state.value)
            GoalLightSettingsRepository.load(assertNotNull(saved))
            assertEquals(expected, GoalLightSettingsRepository.state.value)
        } finally {
            GoalLightSettingsRepository.persist = null
            GoalLightSettingsRepository.load("{}")
        }
    }
}
