// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecordCueRulesTest {
    private val sides = RecordSides(listOf(RecordSide('A', listOf(0, 1)), RecordSide('B', listOf(2, 3))), fromVinyl = true)
    private val other = RecordSides(listOf(RecordSide('A', listOf(0)), RecordSide('B', listOf(1))), fromVinyl = false)
    private val playingA = RecordPlayState(sides)
    private val waiting = playingA.copy(awaitingFlip = true)
    private val playingB = RecordPlayState(sides, side = 1)

    @Test
    fun noRecordNoSound() {
        assertNull(RecordCueRules.cueFor(null, null))
        assertNull(RecordCueRules.cueFor(playingA, null))
        assertNull(RecordCueRules.cueFor(waiting, null))
    }

    @Test
    fun aRecordStartingDropsTheNeedle() {
        assertEquals(RecordCue.Drop, RecordCueRules.cueFor(null, playingA))
        assertEquals(RecordCue.Drop, RecordCueRules.cueFor(playingA, RecordPlayState(other)))
    }

    @Test
    fun theEndOfASideLiftsItAndTheFlipDropsItAgain() {
        assertEquals(RecordCue.Lift, RecordCueRules.cueFor(playingA, waiting))
        assertEquals(RecordCue.Drop, RecordCueRules.cueFor(waiting, playingA))
        assertEquals(RecordCue.Drop, RecordCueRules.cueFor(waiting, playingB))
    }

    @Test
    fun nothingElseMakesASound() {
        assertNull(RecordCueRules.cueFor(playingA, playingA))
        assertNull(RecordCueRules.cueFor(playingA, playingB))
        assertNull(RecordCueRules.cueFor(waiting, waiting))
    }
}
