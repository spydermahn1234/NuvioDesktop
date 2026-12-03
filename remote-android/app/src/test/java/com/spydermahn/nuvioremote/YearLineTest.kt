package com.spydermahn.nuvioremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** fork:your-year - the same lines the PC's PhoneRemoteYearTest builds: change both together. */
class YearLineTest {
    private fun info(line: String) = (ServerLine.parse(line, 0L) as ServerLine.Year).info

    @Test
    fun theSlideArrives() {
        assertEquals(YearInfo(1, 4, false, "MINUTES LISTENED", "4,210 MINUTES", "1,234 PLAYS"),
            info("YEAR 1 1 4 0 MINUTES%20LISTENED 4%2C210%20MINUTES 1%2C234%20PLAYS"))
        assertEquals(YearInfo(2, 4, true, "TOP SONGS", "Let It Be", "2 · The Beatles · 31 PLAYS"),
            info("YEAR 1 2 4 1 TOP%20SONGS Let%20It%20Be 2%20%C2%B7%20The%20Beatles%20%C2%B7%2031%20PLAYS"))
        assertEquals(YearInfo(4, 4, false, "YOUR 2026", "4,210 MINUTES · 300 EPISODES", ""),
            info("YEAR 1 4 4 0 YOUR%202026 4%2C210%20MINUTES%20%C2%B7%20300%20EPISODES -"))
    }

    @Test
    fun closedIsNull() {
        assertNull(info("YEAR 0"))
    }

    @Test
    fun brokenLinesAreIgnored() {
        assertTrue(ServerLine.parse("YEAR", 0L) is ServerLine.Other)
        assertTrue(ServerLine.parse("YEAR 1 1 4 0 KICKER BIG", 0L) is ServerLine.Other)
        assertTrue(ServerLine.parse("YEAR 1 5 4 0 A B C", 0L) is ServerLine.Other)
        assertTrue(ServerLine.parse("YEAR 1 1 4 maybe A B C", 0L) is ServerLine.Other)
    }
}
