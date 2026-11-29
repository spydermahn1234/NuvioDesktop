package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AuditoriumSettingsTest {
    // The repository is a global object: every test starts from the defaults and leaves nothing behind.
    @BeforeTest
    fun reset() {
        AuditoriumSettingsRepository.persist = null
        AuditoriumSettingsRepository.load("{}")
    }

    @AfterTest
    fun tidy() {
        AuditoriumSettingsRepository.persist = null
        AuditoriumSettingsRepository.load("{}")
    }

    @Test
    fun defaults() {
        val d = AuditoriumSettings()
        assertFalse(d.enabled)
        assertEquals(AuditoriumThemeChoice.Random, d.theme)
        assertTrue(d.preshowInHall)
        assertTrue(d.closing)
        assertFalse(d.includeSeries)
        assertEquals(AuditoriumLength.Normal, d.length)
        assertTrue(d.crowd)
        assertTrue(d.crowdSound)
        assertTrue(d.obstruct)
        assertTrue(d.stubs) // fork:auditorium stubs
        assertTrue(d.pickSeat) // fork:auditorium seat
        assertEquals(null, d.usualSeat())
        assertEquals(d, AuditoriumSettingsRepository.state.value)
    }

    @Test
    fun everyChangeIsPersistedAndLoadsBack() {
        var saved: String? = null
        var saves = 0
        AuditoriumSettingsRepository.persist = { saved = it; saves++ }

        AuditoriumSettingsRepository.setEnabled(true)
        AuditoriumSettingsRepository.setTheme(AuditoriumThemeChoice.DriveIn)
        AuditoriumSettingsRepository.setPreshowInHall(false)
        AuditoriumSettingsRepository.setClosing(false)
        AuditoriumSettingsRepository.setIncludeSeries(true)
        AuditoriumSettingsRepository.setLength(AuditoriumLength.Short)
        AuditoriumSettingsRepository.setCrowd(false)
        AuditoriumSettingsRepository.setCrowdSound(false)
        AuditoriumSettingsRepository.setObstruct(false)
        AuditoriumSettingsRepository.setStubs(false) // fork:auditorium stubs
        assertEquals(10, saves)

        val expected = AuditoriumSettings(
            enabled = true,
            theme = AuditoriumThemeChoice.DriveIn,
            preshowInHall = false,
            closing = false,
            includeSeries = true,
            length = AuditoriumLength.Short,
            crowd = false,
            crowdSound = false,
            obstruct = false,
            stubs = false,
        )
        assertEquals(expected, AuditoriumSettingsRepository.state.value)
        val payload = assertNotNull(saved)
        assertTrue(payload.contains("\"enabled\":true"), payload)
        assertTrue(payload.contains("\"DriveIn\""), payload)

        // Back to the defaults, then load what was saved.
        AuditoriumSettingsRepository.persist = null
        AuditoriumSettingsRepository.load("{}")
        assertEquals(AuditoriumSettings(), AuditoriumSettingsRepository.state.value)
        AuditoriumSettingsRepository.load(payload)
        assertEquals(expected, AuditoriumSettingsRepository.state.value)
    }

    @Test
    fun defaultsAreWrittenOutToo() {
        var saved: String? = null
        AuditoriumSettingsRepository.persist = { saved = it }
        AuditoriumSettingsRepository.setEnabled(false)
        val payload = assertNotNull(saved)
        for (key in listOf("enabled", "theme", "preshowInHall", "closing", "includeSeries", "length", "crowd", "crowdSound", "obstruct", "pickSeat")) {
            assertTrue(payload.contains("\"$key\""), "$key missing from $payload")
        }
    }

    @Test
    fun unknownKeysAreIgnored() {
        AuditoriumSettingsRepository.load("""{"enabled":true,"someFutureSwitch":5,"length":"Short"}""")
        assertEquals(
            AuditoriumSettings(enabled = true, length = AuditoriumLength.Short),
            AuditoriumSettingsRepository.state.value,
        )
    }

    @Test
    fun blankOrBrokenPayloadKeepsWhatIsThere() {
        AuditoriumSettingsRepository.load(null)
        AuditoriumSettingsRepository.load("")
        AuditoriumSettingsRepository.load("   ")
        assertEquals(AuditoriumSettings(), AuditoriumSettingsRepository.state.value)

        AuditoriumSettingsRepository.load("""{"enabled":true}""")
        AuditoriumSettingsRepository.load("")
        AuditoriumSettingsRepository.load("not json")
        assertEquals(AuditoriumSettings(enabled = true), AuditoriumSettingsRepository.state.value)
    }

    @Test
    fun aStoreFromBeforeTheCrowdLoadsWithTheCrowdOn() {
        // fork:auditorium crowd - what a store saved before the crowd settings existed looks like.
        AuditoriumSettingsRepository.load(
            """{"enabled":true,"theme":"Palace","preshowInHall":true,"closing":false,"includeSeries":false,"length":"Normal"}""",
        )
        val s = AuditoriumSettingsRepository.state.value
        assertEquals(AuditoriumSettings(enabled = true, theme = AuditoriumThemeChoice.Palace, closing = false), s)
        assertTrue(s.crowd)
        assertTrue(s.crowdSound)
        assertTrue(s.obstruct)
    }

    @Test
    fun crowdSwitchesRoundTripOnTheirOwn() {
        var saved: String? = null
        AuditoriumSettingsRepository.persist = { saved = it }
        AuditoriumSettingsRepository.setCrowdSound(false)
        val payload = assertNotNull(saved)
        assertTrue(payload.contains("\"crowdSound\":false"), payload)
        AuditoriumSettingsRepository.persist = null
        AuditoriumSettingsRepository.load("{}")
        AuditoriumSettingsRepository.load(payload)
        assertEquals(AuditoriumSettings(crowdSound = false), AuditoriumSettingsRepository.state.value)
    }

    // fork:auditorium screen-light
    @Test
    fun screenLightSwitchesDefaultOnAndRoundTrip() {
        val d = AuditoriumSettings()
        assertTrue(d.screenLight)
        assertTrue(d.roomFollowsScreen)
        // A store from before the screen light loads with both on.
        AuditoriumSettingsRepository.load("""{"enabled":true,"crowd":false}""")
        assertTrue(AuditoriumSettingsRepository.state.value.screenLight)
        assertTrue(AuditoriumSettingsRepository.state.value.roomFollowsScreen)

        var saved: String? = null
        var saves = 0
        AuditoriumSettingsRepository.persist = { saved = it; saves++ }
        AuditoriumSettingsRepository.setScreenLight(false)
        AuditoriumSettingsRepository.setRoomFollowsScreen(false)
        assertEquals(2, saves)
        val payload = assertNotNull(saved)
        assertTrue(payload.contains("\"screenLight\":false"), payload)
        assertTrue(payload.contains("\"roomFollowsScreen\":false"), payload)
        AuditoriumSettingsRepository.persist = null
        AuditoriumSettingsRepository.load("{}")
        AuditoriumSettingsRepository.load(payload)
        assertEquals(
            AuditoriumSettings(enabled = true, crowd = false, screenLight = false, roomFollowsScreen = false),
            AuditoriumSettingsRepository.state.value,
        )
    }

    @Test
    fun reactionsAreOnByDefaultAndRoundTrip() {
        // fork:auditorium reactions - on by default, on for a store saved before it existed, and saved when changed.
        assertTrue(AuditoriumSettings().reactions)
        AuditoriumSettingsRepository.load("""{"enabled":true,"crowd":true}""")
        assertTrue(AuditoriumSettingsRepository.state.value.reactions)
        var saved: String? = null
        AuditoriumSettingsRepository.persist = { saved = it }
        AuditoriumSettingsRepository.setReactions(false)
        val payload = assertNotNull(saved)
        assertTrue(payload.contains("\"reactions\":false"), payload)
        AuditoriumSettingsRepository.persist = null
        AuditoriumSettingsRepository.load("{}")
        AuditoriumSettingsRepository.load(payload)
        assertEquals(AuditoriumSettings(enabled = true, reactions = false), AuditoriumSettingsRepository.state.value)
    }

    @Test
    fun loadingDoesNotPersist() {
        var saves = 0
        AuditoriumSettingsRepository.persist = { saves++ }
        AuditoriumSettingsRepository.load("""{"enabled":true}""")
        assertEquals(0, saves)
    }

    // fork:auditorium seat
    @Test
    fun theUsualSeatRoundTripsAndChoosingCanBeTurnedOff() {
        var saved: String? = null
        AuditoriumSettingsRepository.persist = { saved = it }
        AuditoriumSettingsRepository.setUsualSeat(SeatChoice(2, -3f))
        val payload = assertNotNull(saved)
        AuditoriumSettingsRepository.persist = null
        AuditoriumSettingsRepository.load("{}")
        AuditoriumSettingsRepository.load(payload)
        assertEquals(SeatChoice(2, -3f), AuditoriumSettingsRepository.state.value.usualSeat())
        AuditoriumSettingsRepository.setPickSeat(false)
        assertFalse(AuditoriumSettingsRepository.state.value.pickSeat)
        assertEquals(null, AuditoriumSettingsRepository.state.value.usualSeat())
        AuditoriumSettingsRepository.setPickSeat(true)
        AuditoriumSettingsRepository.setUsualSeat(null)
        assertEquals(null, AuditoriumSettingsRepository.state.value.usualSeat())
    }

    @Test
    fun aStoreFromBeforeSeatsLoadsWithChoosingOnAndNoSeat() {
        AuditoriumSettingsRepository.load("""{"enabled":true,"crowd":true}""")
        val s = AuditoriumSettingsRepository.state.value
        assertTrue(s.pickSeat)
        assertEquals(null, s.usualSeatRow)
        assertEquals(null, s.usualSeatCol)
    }
}
