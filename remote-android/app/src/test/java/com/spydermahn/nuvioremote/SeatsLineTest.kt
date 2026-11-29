package com.spydermahn.nuvioremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** fork:auditorium seat - the same line the PC's PhoneRemoteSeatsTest builds: change both together. */
class SeatsLineTest {
    @Test
    fun readsTheSeatingPlan() {
        val line = "SEATS 1 Jurassic%20Park 1 2 -6,oo.oooxooo.oo;-4,o.ooooo.o;-3,o.xoo.o"
        val seats = (ServerLine.parse(line, 0L) as ServerLine.Seats).info!!
        assertEquals("Jurassic Park", seats.title)
        assertEquals(1, seats.row)
        assertEquals(2, seats.col)
        assertEquals(
            listOf(SeatRowInfo(-6, "oo.oooxooo.oo"), SeatRowInfo(-4, "o.ooooo.o"), SeatRowInfo(-3, "o.xoo.o")),
            seats.rows,
        )
        // The seventh letter of the front row is column 0.
        assertEquals(0, seats.rows[0].colAt(6))
        assertEquals('x', seats.rows[0].cells[6])
    }

    @Test
    fun behindTheLastRowAndNoPlan() {
        val behind = (ServerLine.parse("SEATS 1 Film - - 0,ox", 0L) as ServerLine.Seats).info!!
        assertNull(behind.row)
        assertNull(behind.col)
        assertEquals(listOf(SeatRowInfo(0, "ox")), behind.rows)
        assertNull((ServerLine.parse("SEATS 0", 0L) as ServerLine.Seats).info)
    }
}
