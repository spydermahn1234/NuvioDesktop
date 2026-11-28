package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FilmHookRulesTest {
    private fun message(event: FilmHookEvent = FilmHookEvent.START, seq: Long = 7) = FilmHookMessage(
        event = event,
        seq = seq,
        kind = FilmHookKind.Film,
        id = "tmdb:603",
        positionS = 125,
        title = "Amélie & Co = 2 films",
    )

    @Test
    fun everyEventRoundTrips() {
        FilmHookEvent.entries.forEachIndexed { i, event ->
            val sent = message(event, seq = i.toLong())
            assertEquals(sent, FilmHookMessage.decode(sent.encode()))
        }
    }

    @Test
    fun encodedLineIsOneLineInTheWireFormat() {
        val line = message().encode()
        assertTrue(line.startsWith("NUVIO1 START seq=7 kind=film id=tmdb%3A603 t=125 title="))
        assertFalse(line.contains('\n'))
        assertEquals(7, line.split(' ').size)
    }

    @Test
    fun decodeTakesKeysInAnyOrderAndIgnoresUnknownOnes() {
        val decoded = FilmHookMessage.decode("  NUVIO1 PAUSE t=60 extra=1 kind=episode seq=3 id= title=  ")
        assertEquals(FilmHookMessage(FilmHookEvent.PAUSE, 3, FilmHookKind.Episode, "", 60, ""), decoded)
    }

    @Test
    fun malformedLinesDecodeToNull() {
        assertNull(FilmHookMessage.decode("START seq=1 kind=film id=x t=1 title=x"))
        assertNull(FilmHookMessage.decode("NUVIO2 START seq=1 kind=film id=x t=1 title=x"))
        assertNull(FilmHookMessage.decode("NUVIO1 BOOM seq=1 kind=film id=x t=1 title=x"))
        assertNull(FilmHookMessage.decode("NUVIO1 START kind=film id=x t=1 title=x"))
        assertNull(FilmHookMessage.decode("NUVIO1 START seq=1 kind=film id=x t=soon title=x"))
        assertNull(FilmHookMessage.decode("NUVIO1 START seq=-1 kind=film id=x t=1 title=x"))
        assertNull(FilmHookMessage.decode("NUVIO1 START seq=1 kind=radio id=x t=1 title=x"))
        assertNull(FilmHookMessage.decode("NUVIO1 START seq=1 kind=film id=x t=1 title"))
        assertNull(FilmHookMessage.decode("NUVIO1 START seq=1 kind=film t=1 title=" + "a".repeat(512)))
        assertNull(FilmHookMessage.decode(""))
    }

    @Test
    fun repeatFilterPassesASeqOnce() {
        val filter = FilmHookRepeatFilter()
        assertTrue(filter.fresh(message(seq = 1)))
        assertFalse(filter.fresh(message(seq = 1)))
        assertFalse(filter.fresh(message(seq = 1)))
        assertTrue(filter.fresh(message(seq = 2)))
    }

    @Test
    fun repeatFilterForgetsBeyondCapacity() {
        val filter = FilmHookRepeatFilter(capacity = 2)
        assertTrue(filter.fresh(message(seq = 1)))
        assertTrue(filter.fresh(message(seq = 2)))
        assertTrue(filter.fresh(message(seq = 3)))
        assertTrue(filter.fresh(message(seq = 1)))
    }

    @Test
    fun liveNeverSendsAndKindFollowsTheFlags() {
        assertFalse(FilmHookRules.sends(FilmHookKind.Live))
        assertTrue(FilmHookRules.sends(FilmHookKind.Film))
        assertTrue(FilmHookRules.sends(FilmHookKind.Episode))
        assertEquals(FilmHookKind.Live, FilmHookRules.kindOf(isLive = true, isEpisode = true))
        assertEquals(FilmHookKind.Episode, FilmHookRules.kindOf(isLive = false, isEpisode = true))
        assertEquals(FilmHookKind.Film, FilmHookRules.kindOf(isLive = false, isEpisode = false))
    }
}
