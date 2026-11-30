// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IntervalTuneSynthTest {
    private val samples = IntervalTuneSynth.samples()

    @Test
    fun theTuneIsDeterministic() {
        assertContentEquals(samples, IntervalTuneSynth.samples())
    }

    @Test
    fun theLoopIsSixteenWholeBars() {
        assertEquals(IntervalTuneSynth.BARS * IntervalTuneSynth.BAR_SAMPLES, samples.size)
        assertEquals(0, samples.size % IntervalTuneSynth.BAR_SAMPLES)
        assertEquals(IntervalTuneSynth.RATE * 3 / 5 * 4, IntervalTuneSynth.BAR_SAMPLES) // 100 beats a minute, 4/4
    }

    @Test
    fun theTuneStaysUnderTheCapAndIsNotSilent() {
        val peak = samples.maxOf { abs(it.toInt()) }
        assertTrue(peak <= 0.33 * Short.MAX_VALUE, "the tune peaks at $peak")
        var sum = 0.0
        for (sample in samples) sum += sample.toDouble() * sample
        val rms = sqrt(sum / samples.size)
        assertTrue(rms > 0.03 * Short.MAX_VALUE, "the tune is too quiet: rms $rms")
    }

    @Test
    fun theLoopPointDoesNotClick() {
        val near = 0.01 * Short.MAX_VALUE
        for (i in 0 until 8) assertTrue(abs(samples[i].toInt()) < near, "sample $i is ${samples[i]}")
        for (i in samples.size - 8 until samples.size) assertTrue(abs(samples[i].toInt()) < near, "sample $i is ${samples[i]}")
        assertTrue(abs(samples.last() - samples.first()) < near, "the loop jumps from ${samples.last()} to ${samples.first()}")
    }
}
