package com.nuvio.app.features.remote

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:phone-remote pad. Brain's PadLineTest reads these same lines: change both together. */
class PhoneRemotePadTest {
    private val a = Any()
    private val b = Any()

    @AfterTest
    fun clear() {
        RemotePad.clear(a)
        RemotePad.clear(b)
        RemotePad.take()
    }

    @Test
    fun whatIsInFocusTravelsAsOneLine() {
        val screen = RemotePadScreen(
            place = "films", heading = "Films", row = "New films", title = "Harbour Lights", facts = "2026 / 2 h 11 mins",
            up = "The Long Tide", down = "Night Ferry", left = "Continue watching", right = null, art = "https://a.b/c.jpg", index = 3, count = 40, key = "Play",
        )
        assertEquals(
            "PAD 1 continue,films,series,livetv films Films New%20films Harbour%20Lights 2026%20%2F%202%20h%2011%20mins The%20Long%20Tide Night%20Ferry " +
                "Continue%20watching - https%3A%2F%2Fa.b%2Fc.jpg 3 40 Play",
            PhoneRemoteLibraryLines.padLine(screen, listOf(RemotePlace.Continue, RemotePlace.Films, RemotePlace.Series, RemotePlace.LiveTv)),
        )
        assertEquals("PAD 0 continue,films,series", PhoneRemoteLibraryLines.padLine(null, listOf(RemotePlace.Continue, RemotePlace.Films, RemotePlace.Series)))
    }

    @Test
    fun theLongestLineIsShortEnoughToSend() {
        val long = "\u00e9".repeat(2_000)
        val screen = RemotePadScreen("films", long, long, long, long, long, long, long, long, "https://a.b/" + "c".repeat(5_000))
        assertTrue(PhoneRemoteLibraryLines.padLine(screen, RemotePlace.entries).split(' ').size == 16)
    }

    @Test
    fun theSwipesAndPlacesAreRead() {
        assertEquals(RemoteMessage.PadDo(RemotePadDo.Down), PhoneRemoteProtocol.parse("PAD_DO down"))
        assertEquals(RemoteMessage.PadDo(RemotePadDo.Go), PhoneRemoteProtocol.parse("PAD_DO go"))
        assertEquals(RemoteMessage.Go(RemotePlace.LiveTv), PhoneRemoteProtocol.parse("GO livetv"))
        assertNull(PhoneRemoteProtocol.parse("PAD_DO jump"))
        assertNull(PhoneRemoteProtocol.parse("GO"))
    }

    @Test
    fun thePageOnTopTakesTheSwipes() {
        val done = mutableListOf<String>()
        assertFalse(RemotePad.act(RemotePadDo.Ok))
        RemotePad.publish(a, RemotePadScreen("films", "Films")) { done += "home $it" }
        RemotePad.publish(b, RemotePadScreen("title", "A film")) { done += "title $it" }
        // Home goes on publishing under a title's page: it does not come back on top.
        RemotePad.publish(a, RemotePadScreen("films", "Films", title = "Other")) { done += "home $it" }
        assertEquals("title", RemotePad.current.value?.place)
        assertTrue(RemotePad.act(RemotePadDo.Down))
        RemotePad.clear(b)
        assertEquals("Other", RemotePad.current.value?.title)
        RemotePad.act(RemotePadDo.Up)
        assertEquals(listOf("title Down", "home Up"), done)
        RemotePad.clear(a)
        assertNull(RemotePad.current.value)
    }

    @Test
    fun onlyAPlaceOnHomeWaitsForHome() {
        RemotePad.ask(RemotePlace.Films)
        assertEquals(RemotePlace.Films, RemotePad.asked.value)
        RemotePad.ask(RemotePlace.Music)
        assertNull(RemotePad.asked.value)
    }

    @Test
    fun theNamesBeside() {
        val names = listOf("a", "b", "c")
        assertEquals("c", RemotePadRules.beside(names, 0, -1, wraps = true))
        assertNull(RemotePadRules.beside(names, 0, -1, wraps = false))
        assertNull(RemotePadRules.beside(listOf("a"), 0, 1, wraps = true))
        assertNull(RemotePadRules.beside(names, 7, 1, wraps = true))
    }

    @Test
    fun continueOpensWhatWasWatchedLastAndThenTheOtherList() {
        assertEquals(1, RemotePadRules.continueKind(open = false, showing = 0, newest = 1, has = listOf(true, true)))
        assertEquals(0, RemotePadRules.continueKind(open = true, showing = 1, newest = 1, has = listOf(true, true)))
        // Only series were started: it stays there, and films with nothing started are never opened.
        assertEquals(1, RemotePadRules.continueKind(open = false, showing = 0, newest = null, has = listOf(false, true)))
        assertEquals(1, RemotePadRules.continueKind(open = true, showing = 1, newest = 1, has = listOf(false, true)))
    }
}
