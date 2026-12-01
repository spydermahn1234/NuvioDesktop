package com.spydermahn.nuvioremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** fork:side-a-side-b - the same lines the PC's PhoneRemoteRecordTest builds: change both together. */
class RecordLineTest {
    private fun info(line: String) = (ServerLine.parse(line, 0L) as ServerLine.Record).info

    @Test
    fun readsTheRecordAndWhetherItWaitsToBeTurnedOver() {
        assertEquals(RecordInfo('A', false, "Abbey Road"), info("RECORD 1 A 0 Abbey%20Road"))
        val waiting = info("RECORD 1 A 1 Abbey%20Road")!!
        assertTrue(waiting.awaitingFlip)
        assertEquals('B', waiting.nextSide)
        assertEquals(RecordInfo('B', false, "Abbey Road"), info("RECORD 1 B 0 Abbey%20Road"))
    }

    @Test
    fun noRecordAndABlankTitle() {
        assertNull(info("RECORD 0"))
        assertEquals("", info("RECORD 1 A 0 -")!!.title)
    }

    @Test
    fun brokenLinesAreIgnored() {
        assertTrue(ServerLine.parse("RECORD", 0L) is ServerLine.Other)
        assertTrue(ServerLine.parse("RECORD 1 A 0", 0L) is ServerLine.Other)
        assertTrue(ServerLine.parse("RECORD 1 AB 0 Film", 0L) is ServerLine.Other)
        assertTrue(ServerLine.parse("RECORD 1 A maybe Film", 0L) is ServerLine.Other)
    }
}
