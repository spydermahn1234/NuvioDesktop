// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

class EraStingSynthTest {
    private val rate = EraStingSynth.RATE

    private fun rms(samples: ShortArray, start: Int = 0, end: Int = samples.size): Double {
        var sum = 0.0
        for (i in start until end) sum += samples[i].toDouble() * samples[i]
        return sqrt(sum / (end - start))
    }

    @Test
    fun everyStingFitsItsIdentAndEndsSilent() {
        for (ident in EraIdent.entries) {
            val samples = EraStingSynth.samples(ident)
            assertTrue(samples.isNotEmpty(), "$ident is empty")
            assertTrue(samples.size <= ident.durationMs * rate / 1_000, "$ident is longer than the ident")
            val peak = samples.maxOf { abs(it.toInt()) }
            assertTrue(peak <= 0.35 * Short.MAX_VALUE + 1, "$ident peaks at $peak")
            val level = rms(samples)
            assertTrue(level > 0.01 * Short.MAX_VALUE, "$ident is too quiet: rms $level")
            val tail = samples.size - rate / 100
            for (i in tail until samples.size) assertTrue(abs(samples[i].toInt()) < 200, "$ident is not faded at sample $i")
        }
    }

    @Test
    fun stingsAreDeterministic() {
        for (ident in EraIdent.entries) assertContentEquals(EraStingSynth.samples(ident), EraStingSynth.samples(ident), "$ident")
    }

    @Test
    fun leaderBeepsOnTheTwo() {
        assertTrue(EraIdentRules.leaderDigit(EraStingSynth.LEADER_BEEP_MS) == 2)
        val samples = EraStingSynth.samples(EraIdent.Leader)
        val windowStart = 7_000 * rate / 1_000
        val windowEnd = 7_042 * rate / 1_000
        val loudest = samples.indices.maxBy { abs(samples[it].toInt()) }
        assertTrue(loudest in windowStart until windowEnd, "the loudest sample $loudest is outside the beep window")
        val beep = rms(samples, windowStart, windowEnd)
        val restSum = rms(samples, 0, windowStart).let { it * it * windowStart } +
            rms(samples, windowEnd).let { it * it * (samples.size - windowEnd) }
        val rest = sqrt(restSum / (samples.size - (windowEnd - windowStart)))
        assertTrue(beep > 5 * rest, "the beep (rms $beep) does not stand out from the clatter (rms $rest)")
    }
}
