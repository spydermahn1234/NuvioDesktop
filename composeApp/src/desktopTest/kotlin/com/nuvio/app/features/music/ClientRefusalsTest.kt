package com.nuvio.app.features.music

import kotlin.test.Test
import kotlin.test.assertEquals

/** fork:client-refusals - a client that YouTube refuses for every song is asked no more for a while. */
class ClientRefusalsTest {
    @Test
    fun aClientRefusedTwiceIsLeftOutWhileAnotherWorks() {
        val r = ClientRefusals()
        r.served("WEB_CREATOR")
        r.refused("WEB_REMIX", 0)
        assertEquals(emptySet(), r.leftOut(0), "One song may be the song's own trouble")
        r.refused("WEB_REMIX", 1)
        assertEquals(setOf("WEB_REMIX"), r.leftOut(2))
        assertEquals(emptySet(), r.leftOut(2 + ClientRefusals.LEFT_OUT_MS))
    }

    @Test
    fun withNothingBetterAllOfThemAreAsked() {
        val r = ClientRefusals()
        repeat(3) { r.refused("WEB_REMIX", 0) }
        assertEquals(emptySet(), r.leftOut(1))
        r.served("WEB_CREATOR")
        assertEquals(setOf("WEB_REMIX"), r.leftOut(1))
        r.refused("WEB_CREATOR", 1)
        assertEquals(emptySet(), r.leftOut(2), "The one that worked no longer does")
    }

    @Test
    fun aRenewedCookieIsNotAnotherAccount() {
        val before = "SID=a; HSID=b; SAPISID=c; __Secure-YEC=1; SIDCC=x"
        assertEquals(youTubeAccountKey(before), youTubeAccountKey("__Secure-YEC=2; SAPISID=c; SIDCC=y; SID=a; HSID=b"))
        assertEquals(false, youTubeAccountKey(before) == youTubeAccountKey("SID=other; HSID=b; SAPISID=c"))
        assertEquals("PREF=1", youTubeAccountKey("PREF=1"))
    }

    @Test
    fun aLinkThatServesClearsItsClient() {
        val r = ClientRefusals()
        repeat(2) { r.refused("WEB_REMIX", 0) }
        r.served("WEB_REMIX")
        r.refused("WEB_REMIX", 1)
        r.served("WEB_CREATOR")
        assertEquals(emptySet(), r.leftOut(2))
    }
}
