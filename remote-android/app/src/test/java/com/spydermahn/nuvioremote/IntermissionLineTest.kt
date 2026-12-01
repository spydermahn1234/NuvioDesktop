package com.spydermahn.nuvioremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** fork:intermission - the same lines the PC's PhoneRemoteIntermissionTest builds: change both together. */
class IntermissionLineTest {
    private fun info(line: String, nowMs: Long = 1_000L) = (ServerLine.parse(line, nowMs) as ServerLine.Intermission).info

    @Test
    fun readsTheIntervalAndCountsDownOnThePhonesClock() {
        val interval = info("INTERMISSION 1 420000 600000 Lawrence%20of%20Arabia", nowMs = 5_000L)!!
        assertEquals(IntermissionInfo("Lawrence of Arabia", 420_000L, 600_000L, 5_000L), interval)
        assertEquals(420_000L, interval.remainingAt(5_000L))
        assertEquals(419_000L, interval.remainingAt(6_000L))
        assertEquals(0L, interval.remainingAt(500_000L))
        // A clock that seems to run backwards never adds time.
        assertEquals(420_000L, interval.remainingAt(4_000L))
    }

    @Test
    fun theCardGoesOnZeroAndABlankTitleIsEmpty() {
        assertNull(info("INTERMISSION 0"))
        val untitled = info("INTERMISSION 1 0 600000 -")!!
        assertEquals("", untitled.title)
        assertEquals(0L, untitled.remainingMs)
        // A remaining time past the interval is held to its length.
        assertEquals(600_000L, info("INTERMISSION 1 900000 600000 Film")!!.remainingMs)
    }

    @Test
    fun brokenLinesAreIgnored() {
        assertTrue(ServerLine.parse("INTERMISSION", 0L) is ServerLine.Other)
        assertTrue(ServerLine.parse("INTERMISSION 1 abc 600000 Film", 0L) is ServerLine.Other)
        assertTrue(ServerLine.parse("INTERMISSION 1 1000", 0L) is ServerLine.Other)
    }

    @Test
    fun theCountdownReadsLikeTheTvs() {
        assertEquals("9:41", IntermissionLines.countdown(9 * 60_000L + 40_001L))
        assertEquals("10:00", IntermissionLines.countdown(600_000L))
        assertEquals("0:01", IntermissionLines.countdown(1L))
        assertEquals("0:00", IntermissionLines.countdown(-5L))
    }
}
