// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import com.nuvio.app.features.music.record.RecordTurntablePhase.Dropping
import com.nuvio.app.features.music.record.RecordTurntablePhase.Flipping
import com.nuvio.app.features.music.record.RecordTurntablePhase.Lifted
import com.nuvio.app.features.music.record.RecordTurntablePhase.Playing
import com.nuvio.app.features.music.record.RecordTurntableRules as R
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecordTurntableRulesTest {
    @Test
    fun dropLowersTheRecordThenSwingsTheNeedleIn() {
        assertEquals(RecordFrame(0f, R.ARM_REST, 0f), R.frame(Dropping, 0L))
        assertEquals(RecordFrame(1f, R.ARM_REST, 0f), R.frame(Dropping, R.DROP_MS), "needle waits for the record")
        val half = R.frame(Dropping, R.DROP_MS + R.NEEDLE_MS / 2).armAngle
        assertTrue(half > R.ARM_REST && half < R.ARM_LEAD_IN)
        assertEquals(RecordFrame(1f, R.ARM_LEAD_IN, 0f), R.endFrame(Dropping))
    }

    @Test
    fun timePastThePhaseHoldsItsEndFrame() {
        for (phase in RecordTurntablePhase.entries) assertEquals(R.endFrame(phase), R.frame(phase, 60_000L), "$phase")
        assertEquals(R.frame(Dropping, 0L), R.frame(Dropping, -500L))
    }

    @Test
    fun liftAndFlip() {
        assertEquals(R.ARM_RUN_OUT, R.frame(Lifted, 0L).armAngle)
        assertEquals(RecordFrame(1f, R.ARM_REST, 0f), R.endFrame(Lifted))
        val middle = R.frame(Flipping, R.FLIP_MS / 2)
        assertEquals(0.5f, middle.flipTurn, 0.001f)
        assertEquals(0.5f, middle.recordDrop, 0.001f)
        assertEquals(R.ARM_REST, middle.armAngle, "needle stays up while the record turns")
        assertEquals(1f, R.endFrame(Flipping).flipTurn)
        assertEquals(1f, R.endFrame(Flipping).recordDrop, 0.0001f)
    }

    @Test
    fun armFollowsTheSide() {
        assertEquals(R.ARM_LEAD_IN, R.armAngle(0L, 600_000L))
        assertEquals(R.ARM_RUN_OUT, R.armAngle(900_000L, 600_000L))
        assertEquals(R.ARM_LEAD_IN, R.armAngle(5_000L, 0L), "unknown side length sits at the lead-in")
        val mid = (R.ARM_LEAD_IN + R.ARM_RUN_OUT) / 2f
        assertEquals(RecordFrame(1f, mid, 0f), R.frame(Playing, 12_345L, R.armAngle(300_000L, 600_000L)))
    }
}
