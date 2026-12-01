// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import kotlin.math.sin

/** fork:side-a-side-b - Dropping: record down, needle in. Playing. Lifted: needle back to rest. Flipping: turned over. */
enum class RecordTurntablePhase { Dropping, Playing, Lifted, Flipping }

/** [recordDrop] 0 held above, 1 on the platter; [armAngle] degrees from rest towards the spindle; [flipTurn] 0..1. */
data class RecordFrame(val recordDrop: Float, val armAngle: Float, val flipTurn: Float)

/** fork:side-a-side-b - pure timing for [RecordTurntable]: (phase, elapsed) -> frame, no clock. */
object RecordTurntableRules {
    const val DROP_MS = 900L
    const val NEEDLE_MS = 1_200L
    const val FLIP_MS = 1_400L
    const val ARM_REST = 0f
    const val ARM_LEAD_IN = 14.5f
    const val ARM_RUN_OUT = 33f

    fun durationMs(phase: RecordTurntablePhase): Long = when (phase) {
        RecordTurntablePhase.Dropping -> DROP_MS + NEEDLE_MS
        RecordTurntablePhase.Playing -> 0L
        RecordTurntablePhase.Lifted -> NEEDLE_MS
        RecordTurntablePhase.Flipping -> FLIP_MS
    }

    /** The needle [positionMs] into a side [sideLengthMs] long: lead-in at the start, run-out at the end. */
    fun armAngle(positionMs: Long, sideLengthMs: Long): Float {
        if (sideLengthMs <= 0L) return ARM_LEAD_IN
        val t = (positionMs.toDouble() / sideLengthMs).coerceIn(0.0, 1.0).toFloat()
        return ARM_LEAD_IN + (ARM_RUN_OUT - ARM_LEAD_IN) * t
    }

    /** The frame [elapsedMs] into [phase]; past the phase's end it holds. [playingArm] is [armAngle] while playing. */
    fun frame(phase: RecordTurntablePhase, elapsedMs: Long, playingArm: Float = ARM_LEAD_IN): RecordFrame = when (phase) {
        RecordTurntablePhase.Dropping ->
            RecordFrame(ease(elapsedMs, DROP_MS), ARM_LEAD_IN * ease(elapsedMs - DROP_MS, NEEDLE_MS), 0f)
        RecordTurntablePhase.Playing -> RecordFrame(1f, playingArm.coerceIn(ARM_REST, ARM_RUN_OUT), 0f)
        RecordTurntablePhase.Lifted -> RecordFrame(1f, ARM_RUN_OUT * (1f - ease(elapsedMs, NEEDLE_MS)), 0f)
        RecordTurntablePhase.Flipping -> {
            val t = ease(elapsedMs, FLIP_MS)
            RecordFrame(1f - 0.5f * sin(kotlin.math.PI * t).toFloat(), ARM_REST, t) // half lifted mid-turn
        }
    }

    /** What reduced motion shows straight away. */
    fun endFrame(phase: RecordTurntablePhase, playingArm: Float = ARM_LEAD_IN) = frame(phase, durationMs(phase), playingArm)

    private fun ease(ms: Long, length: Long): Float {
        val x = (ms.toFloat() / length).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }
}
