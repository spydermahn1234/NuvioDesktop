// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecordCrackleSynthTest {
    private val drop = RecordCrackleSynth.drop()
    private val lift = RecordCrackleSynth.lift()
    private val peak = (RecordCrackleSynth.PEAK * Short.MAX_VALUE).roundToInt()

    @Test
    fun theSoundsAreDeterministic() {
        assertContentEquals(drop, RecordCrackleSynth.drop())
        assertContentEquals(lift, RecordCrackleSynth.lift())
    }

    @Test
    fun theDropIsOneSecondAndTheLiftIsShort() {
        assertEquals(RecordCrackleSynth.RATE, drop.size)
        assertEquals(RecordCrackleSynth.LIFT_MS * RecordCrackleSynth.RATE / 1_000, lift.size)
        assertTrue(lift.size < drop.size / 2)
    }

    @Test
    fun bothPeakAtTheQuietLevel() {
        assertEquals(0.12, RecordCrackleSynth.PEAK)
        for (sound in listOf(drop, lift)) {
            val loudest = sound.maxOf { abs(it.toInt()) }
            assertTrue(abs(loudest - peak) <= 1, "peaks at $loudest, not $peak")
        }
    }

    @Test
    fun neitherClicksAtItsEdges() {
        val near = 0.01 * Short.MAX_VALUE
        for (sound in listOf(drop, lift)) {
            assertEquals(0, sound.first().toInt())
            assertEquals(0, sound.last().toInt())
            for (i in sound.size - 8 until sound.size) assertTrue(abs(sound[i].toInt()) < near, "sample $i is ${sound[i]}")
        }
    }

    @Test
    fun theCrackleFadesOut() {
        fun energy(from: Int, to: Int) = (from until to).sumOf { drop[it].toDouble() * drop[it] }
        val quarter = drop.size / 4
        assertTrue(energy(quarter, 2 * quarter) > energy(3 * quarter, drop.size))
    }
}
