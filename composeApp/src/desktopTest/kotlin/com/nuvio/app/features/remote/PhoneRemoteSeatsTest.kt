package com.nuvio.app.features.remote
// FORK (Spyder): Nick's Auditorium (pick your seat), not in UmbraProjects. See CLAUDE.md.

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// fork:auditorium seat. The same line is read on the phone by SeatsLineTest (remote-android).
class PhoneRemoteSeatsTest {
    @Test
    fun theSeatingPlanTravelsAsOneLine() {
        val line = PhoneRemoteLibraryLines.seatsLine(
            RemoteSeatsScreen(
                title = "Jurassic Park",
                rows = listOf(-6 to "oo.oooxooo.oo", -4 to "o.ooooo.o", -3 to "o.xoo.o"),
                row = 1,
                col = 2,
            ),
        )
        assertEquals("SEATS 1 Jurassic%20Park 1 2 -6,oo.oooxooo.oo;-4,o.ooooo.o;-3,o.xoo.o", line)
        assertEquals(
            "SEATS 1 Film - - 0,ox",
            PhoneRemoteLibraryLines.seatsLine(RemoteSeatsScreen("Film", listOf(0 to "ox"), null, null)),
        )
        assertEquals("SEATS 0", PhoneRemoteLibraryLines.seatsLine(null))
    }

    @Test
    fun aSeatPickedOnThePhone() {
        assertEquals(RemoteMessage.PickSeat(RemoteSeatPick(2, -3)), PhoneRemoteProtocol.parse("PICK_SEAT 2 -3"))
        assertEquals(RemoteMessage.PickSeat(RemoteSeatPick.Behind), PhoneRemoteProtocol.parse("PICK_SEAT back"))
        assertNull(PhoneRemoteProtocol.parse("PICK_SEAT 2"))
        assertNull(PhoneRemoteProtocol.parse("PICK_SEAT"))
        assertNull(PhoneRemoteProtocol.parse("PICK_SEAT x y"))
    }
}
