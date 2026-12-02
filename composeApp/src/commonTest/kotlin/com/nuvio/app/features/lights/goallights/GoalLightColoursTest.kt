package com.nuvio.app.features.lights.goallights
// FORK (Spyder): Nick's goal lights, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.home.shelves.ShelfBulbColour
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.decodeTeams
import com.nuvio.app.features.livescores.encodeTeams
import com.nuvio.app.features.livescores.parseEspnScoreboard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** fork:goal-lights - team colours from the feed, the badge, else white, and their storage. */
class GoalLightColoursTest {
    private val red = ShelfBulbColour(218, 41, 28)
    private val yellow = ShelfBulbColour(251, 225, 34)
    private val blue = ShelfBulbColour(0, 80, 200)

    @Test
    fun fromHexReadsEspnColours() {
        assertEquals(red, GoalLightColours.fromHex("da291c"))
        assertEquals(red, GoalLightColours.fromHex("#DA291C"))
        assertNull(GoalLightColours.fromHex("000000"))
        assertNull(GoalLightColours.fromHex("1a1a1a"))
        assertNull(GoalLightColours.fromHex("zz"))
        assertNull(GoalLightColours.fromHex(""))
        assertNull(GoalLightColours.fromHex(null))
    }

    @Test
    fun pairPrefersFeedThenBadgeThenWhite() {
        assertEquals(red to yellow, GoalLightColours.pair(red, yellow, blue))
        assertEquals(blue to GoalLightColours.WHITE, GoalLightColours.pair(null, null, blue))
        assertEquals(blue to yellow, GoalLightColours.pair(null, yellow, blue))
        assertEquals(GoalLightColours.WHITE to GoalLightColours.WARM_WHITE, GoalLightColours.pair(null, null, null))
        assertEquals(red to GoalLightColours.WHITE, GoalLightColours.pair(red, red, null))
        assertEquals(red to GoalLightColours.WHITE, GoalLightColours.pair(red, ShelfBulbColour(222, 45, 30), null))
    }

    @Test
    fun favouritesKeepTheirColours() {
        val teams = listOf(
            LiveTeam(LiveSport.Football, "360", "Manchester United", "Man United", color = "da291c", altColor = "fbe122"),
            LiveTeam(LiveSport.Rugby, "1|2", "Odd | Name", "Odd", color = "0050c8"),
            LiveTeam(LiveSport.Football, "364", "Liverpool", "Liverpool"),
        )
        assertEquals(teams, decodeTeams(encodeTeams(teams)))
        assertEquals("Football|364|Liverpool|Liverpool", encodeTeams(teams.drop(2)))
        val old = decodeTeams("Football|360|Manchester United|Man United")
        assertEquals(listOf(LiveTeam(LiveSport.Football, "360", "Manchester United", "Man United")), old)
        assertNull(old.single().color)
    }

    @Test
    fun scoreboardCarriesTeamColours() {
        val json = """
            {"events":[{"id":"700","date":"2026-12-02T20:00Z","competitions":[{"status":{"type":{"name":"STATUS_SCHEDULED","state":"pre"}},
              "competitors":[
                {"homeAway":"home","score":"0","team":{"id":"360","displayName":"Manchester United","shortDisplayName":"Man United","color":"da291c","alternateColor":"fbe122"}},
                {"homeAway":"away","score":"0","team":{"id":"364","displayName":"Liverpool","shortDisplayName":"Liverpool"}}
              ]}]}]}
        """.trimIndent()
        val match = parseEspnScoreboard(json, LiveSport.Football).single()
        assertEquals("da291c", match.home.color)
        assertEquals("fbe122", match.home.altColor)
        assertNull(match.away.color)
        assertNull(match.away.altColor)
    }
}
