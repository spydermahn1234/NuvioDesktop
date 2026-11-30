package com.nuvio.app.features.remote
// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.preroll.intermission.IntermissionPhase
import com.nuvio.app.features.preroll.intermission.IntermissionRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// fork:intermission. The phone's side (its IntermissionLineTest) comes with the countdown card.
class PhoneRemoteIntermissionTest {
    private fun request(phase: IntermissionPhase, remainingMs: Long = 420_000L) =
        IntermissionRequest("movie|tt0056172|tt0056172", "Lawrence of Arabia", null, phase, remainingMs, 600_000L)

    @Test
    fun theIntervalTravelsAsOneLineOnlyWhileItCountsDown() {
        assertEquals(
            "INTERMISSION 1 420000 600000 Lawrence%20of%20Arabia",
            PhoneRemoteLibraryLines.intermissionLine(request(IntermissionPhase.Covering)),
        )
        assertEquals("INTERMISSION 0", PhoneRemoteLibraryLines.intermissionLine(null))
        for (phase in listOf(IntermissionPhase.Waiting, IntermissionPhase.Offered, IntermissionPhase.Reopening, IntermissionPhase.Done, IntermissionPhase.Skipped)) {
            assertEquals("INTERMISSION 0", PhoneRemoteLibraryLines.intermissionLine(request(phase)), phase.name)
        }
    }

    @Test
    fun theCountdownStaysWithinTheIntervalAndABlankTitleIsADash() {
        assertEquals(
            "INTERMISSION 1 0 600000 -",
            PhoneRemoteLibraryLines.intermissionLine(request(IntermissionPhase.Covering, -5L).copy(title = " ")),
        )
        assertEquals(
            "INTERMISSION 1 600000 600000 Lawrence%20of%20Arabia",
            PhoneRemoteLibraryLines.intermissionLine(request(IntermissionPhase.Covering, 900_000L)),
        )
    }

    @Test
    fun backNowFromThePhone() {
        assertEquals(RemoteMessage.BackNow, PhoneRemoteProtocol.parse("BACK_NOW"))
        assertEquals(RemoteMessage.BackNow, PhoneRemoteProtocol.parse("BACK_NOW extra"))
        assertNull(PhoneRemoteProtocol.parse("BACK_NOWW"))
    }
}
