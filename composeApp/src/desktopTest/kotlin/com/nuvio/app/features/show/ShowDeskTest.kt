// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import com.nuvio.app.features.tonight.TonightKey.Back
import com.nuvio.app.features.tonight.TonightKey.Down
import com.nuvio.app.features.tonight.TonightKey.Left
import com.nuvio.app.features.tonight.TonightKey.Ok
import com.nuvio.app.features.tonight.TonightKey.Right
import com.nuvio.app.features.tonight.TonightKey.Up
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShowDeskTest {
    @Test
    fun aProOnANewPcGetsNoSetup() {
        val s = ShowFixture(ShowFixture.PRO.copy(fresh = true))
        assertFalse(s.desk.news().setup)
        assertTrue(s.desk.skipSetupOfPro())
        assertEquals(1, s.setUps)
        assertFalse(s.desk.skipSetupOfPro(), "once")
        assertEquals(ShowItem.entries.size, s.desk.news().count)
        val new = ShowFixture(ShowFacts(fresh = true))
        assertTrue(new.desk.news().setup)
        assertFalse(new.desk.skipSetupOfPro())
    }

    @Test
    fun theNewFeatures() {
        val s = ShowFixture(ShowFixture.PRO)
        assertTrue(s.desk.announce(s.desk.news()))
        assertFalse(s.desk.announce(s.desk.news()), "the word is pointed at once")
        assertTrue(s.desk.openNews())
        assertEquals(1, s.trailers)
        s.pass(800)
        s.key(Ok)
        assertEquals(0, s.trailers, "its sound is over with it")
        assertEquals(ShowPage.Scene(ShowItem.Matchday), s.desk.page)
        assertEquals(listOf("Switch on", "Not now"), s.desk.words(s.desk.page))
        s.key(Ok)
        assertTrue(ShowItem.Matchday in s.switched)
        assertEquals(listOf("Next", "Its settings", "Switch off"), s.desk.words(s.desk.page))
        // It shows what it does, and goes on.
        s.pass(ShowDesk.SHOWN_MS + 2_600)
        assertEquals(ShowPage.Scene(ShowItem.Room), s.desk.page)
        s.does("Not now")
        assertFalse(ShowItem.Room in s.switched)
        assertEquals(ShowPage.Scene(ShowItem.Guide), s.desk.page)
        s.key(Back)
        assertEquals(ShowPage.Scene(ShowItem.Room), s.desk.page, "Back is one page up")
        s.key(Ok)
        s.key(Left)
        s.pass(20_000)
        assertEquals(ShowPage.Scene(ShowItem.Room), s.desk.page, "a key says: I am still here")
        s.does("Switch off")
        assertFalse(ShowItem.Room in s.switched)
        while (s.desk.page != ShowPage.Reveal) s.does(if ("Not now" in s.desk.words(s.desk.page)) "Not now" else "Next")
        s.key(Ok)
        assertFalse(s.desk.open)
        assertEquals(0, s.desk.news().count)
        assertFalse(s.desk.openNews(), "nothing left")
        assertTrue(s.desk.openNews(all = true), "from Settings all of it again")
    }

    @Test
    fun leavingKeepsTheRest() {
        val s = ShowFixture(ShowFixture.PRO)
        s.desk.openNews(); s.pass(800)
        s.key(Ok); s.does("Not now")
        s.key(Back); s.key(Back)
        assertFalse(s.desk.open)
        assertEquals(ShowItem.entries.size - 2, s.desk.news().count)
    }

    @Test
    fun okNeverDoesWhatWasNotThere() {
        val s = ShowFixture(ShowFixture.PRO)
        s.desk.openNews()
        s.desk.key(Ok)
        assertNull(s.desk.way)
        assertEquals(ShowPage.Trailer, s.desk.page, "the first OK only ends the way in")
        s.desk.key(Ok)
        s.desk.key(Ok)
        assertTrue(s.switched.isEmpty(), "on the way through the letters OK switches nothing")
        s.desk.key(Ok)
        assertEquals(setOf(ShowItem.Matchday), s.switched.toSet())
    }

    @Test
    fun interruptedTrailerClosesWithoutAnotherFrame() {
        val s = ShowFixture(ShowFixture.PRO)
        assertTrue(s.desk.openNews())
        assertEquals(1, s.trailers)
        s.desk.interruptTrailer()
        s.desk.interruptTrailer()
        assertFalse(s.desk.open)
        assertNull(s.desk.page)
        assertEquals(0, s.trailers)
        assertTrue(s.desk.openNews())
        assertEquals(1, s.trailers)
    }

    @Test
    fun repeatedExitDoesNotStopTrailerTwice() {
        val s = ShowFixture(ShowFixture.PRO)
        s.desk.openNews()
        s.desk.leave()
        s.desk.leave()
        assertEquals(0, s.trailers)
        s.desk.interruptTrailer()
        assertFalse(s.desk.open)
        assertEquals(0, s.trailers)
    }

    @Test
    fun replacingTrailerWithSetupStopsItsSound() {
        val s = ShowFixture(ShowFixture.PRO)
        s.desk.openNews()
        assertEquals(1, s.trailers)
        assertTrue(s.desk.openSetup(asked = true))
        assertEquals(0, s.trailers)
        assertTrue(s.desk.page is ShowPage.Setup)
    }

    @Test
    fun interruptedSetupRemainsOpen() {
        val s = ShowFixture(ShowFacts(fresh = true))
        s.desk.openSetup()
        val page = s.desk.page
        s.desk.interruptTrailer()
        assertTrue(s.desk.open)
        assertEquals(page, s.desk.page)
    }

    @Test
    fun theFirstSetup() {
        val s = ShowFixture(ShowFacts(fresh = true))
        assertTrue(s.desk.openSetup()); s.pass(800)
        assertEquals("Leave setup out", s.desk.words(s.desk.page)[1])
        s.key(Right)
        assertEquals(1, s.hands.view())
        s.key(Ok)
        s.key(Left)
        assertEquals(6, s.hands.accent())
        s.key(Ok)
        assertEquals(ShowPage.Setup(ShowStep.Places), s.desk.page)
        s.key(Right); s.key(Right); s.key(Right); s.key(Ok)
        assertTrue(s.hands.places()[3].on)
        s.key(Down); s.key(Ok)
        assertEquals(ShowPage.Setup(ShowStep.Links), s.desk.page)
        s.key(Ok)
        assertEquals(listOf<ShowGo>(ShowGo.Settings("Addons")), s.went)
        assertTrue(s.desk.open, "the setup waits over Home")
        // Closed in the middle, it goes on there.
        s.key(Up)
        repeat(8) { s.key(Down) }
        s.does("Finish later")
        assertFalse(s.desk.open)
        assertTrue(s.desk.news().setup)
        s.desk.openSetup(); s.pass(800)
        assertEquals(ShowPage.Setup(ShowStep.Links), s.desk.page)
        repeat(8) { s.key(Down) }
        s.key(Ok)
        assertEquals(ShowPage.Setup(ShowStep.Film), s.desk.page)
        s.key(Down); s.key(Down); s.key(Ok)
        assertTrue(s.hands.rows(ShowStep.Film)[2].good)
        while (s.desk.page is ShowPage.Setup) { while (s.desk.word < 0) s.key(Down); s.key(Ok) }
        while (s.desk.page != ShowPage.Reveal) s.does("Not now")
        s.key(Ok)
        assertEquals(1, s.setUps)
        assertFalse(s.desk.open)
        assertFalse(s.desk.news().any, "what the setup had is not new tomorrow")
    }

    @Test
    fun leftOutIsLeftOut() {
        val s = ShowFixture(ShowFacts(fresh = true))
        s.desk.openSetup(); s.pass(800)
        s.key(Down); s.key(Ok)
        assertEquals(1, s.setUps)
        assertFalse(s.desk.open)
        assertFalse(s.desk.news().any)
    }
    @Test
    fun changingColourPublishesAWakeEvenWhenThePageIsStill() {
        val fixture = ShowFixture(ShowFacts(fresh = true))
        fixture.desk.openSetup()
        fixture.pass(800)
        fixture.key(Ok)
        assertEquals(ShowPage.Setup(ShowStep.Colour), fixture.desk.page)
        val start = fixture.desk.colourRevision
        fixture.key(Right)
        assertEquals(start + 1, fixture.desk.colourRevision)
        fixture.key(Left)
        assertEquals(start + 2, fixture.desk.colourRevision)
        assertEquals(0, fixture.hands.accent())
    }
}
