package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd sound, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuditoriumCrowdSynthTest {
    private val rate = 48_000
    private val block = 512

    /** Renders [seconds] at the given targets; returns (rms, peak) and checks every sample is finite and in -1..1. */
    private fun run(
        synth: CrowdSynth,
        seconds: Float,
        murmur: Float,
        activity: Float,
        babble: Boolean = true,
    ): Pair<Double, Float> {
        val buffer = FloatArray(block * 2)
        val blocks = (seconds * rate / block).toInt()
        var sum = 0.0
        var peak = 0f
        for (b in 0 until blocks) {
            synth.render(buffer, block, murmur, activity, babble)
            for (x in buffer) {
                assertTrue(x.isFinite() && x >= -1f && x <= 1f, "sample $x out of range")
                sum += x * x
                peak = maxOf(peak, abs(x))
            }
        }
        return sqrt(sum / (blocks * block * 2)) to peak
    }

    @Test
    fun silentWithNoMurmurAndNoActivity() {
        val synth = CrowdSynth(seed = 4, sampleRate = rate)
        val (_, peak) = run(synth, 4f, 0f, 0f)
        assertTrue(peak < 1e-6f, "peak $peak")
    }

    @Test
    fun hushesToSilenceAfterTheHouseLightsGoDown() {
        val synth = CrowdSynth(seed = 9, sampleRate = rate)
        val (busy, _) = run(synth, 5f, 1f, 0f)
        assertTrue(busy > 0.005, "busy rms $busy")
        run(synth, 6f, 0f, 0f) // the hush and the room's tail
        val (_, peak) = run(synth, 1f, 0f, 0f)
        assertTrue(peak < 1e-4f, "peak after the hush $peak")
    }

    @Test
    fun seatsCanCreakWithNoMurmurWhenThereIsActivity() {
        val synth = CrowdSynth(seed = 21, sampleRate = rate)
        val (_, peak) = run(synth, 20f, 0f, 1f)
        assertTrue(peak > 1e-3f, "peak $peak")
    }

    @Test
    fun staysFiniteAndInRangeForManyBlocks() {
        val synth = CrowdSynth(seed = 77, sampleRate = rate)
        val steps = floatArrayOf(1f, 0f, 0.5f, 1f, Float.NaN, 0.2f, 3f, -1f)
        for (i in steps.indices) run(synth, 3f, steps[i], steps[(i + 3) % steps.size])
    }

    @Test
    fun aFullHallIsLouderThanAQuietOne() {
        val (quiet, _) = run(CrowdSynth(seed = 5, sampleRate = rate), 10f, 0.3f, 0f)
        val (full, fullPeak) = run(CrowdSynth(seed = 5, sampleRate = rate), 10f, 1f, 0f)
        assertTrue(full > quiet * 2, "full $full vs quiet $quiet")
        // A quiet background, never loud: about -20 dBFS at most.
        assertTrue(full < 0.1, "full rms $full")
        assertTrue(fullPeak < 0.6f, "full peak $fullPeak")
    }

    @Test
    fun theSameSeedSoundsTheSame() {
        fun render(seed: Int): FloatArray {
            val synth = CrowdSynth(seed, rate)
            val buffer = FloatArray(block * 2)
            val all = FloatArray(block * 2 * 200)
            for (b in 0 until 200) {
                synth.render(buffer, block, 0.8f, 0.6f)
                buffer.copyInto(all, b * block * 2)
            }
            return all
        }
        assertContentEquals(render(3), render(3))
        assertFalse(render(3).contentEquals(render(4)))
    }

    @Test
    fun withTheRecordingTheSynthHasNoVoices() {
        // A real recording carries the murmur: the synth adds no talkers, laughs or air, whatever the murmur.
        val (_, peak) = run(CrowdSynth(seed = 8, sampleRate = rate), 8f, 1f, 0f, babble = false)
        assertTrue(peak < 1e-6f, "peak $peak")
    }

    @Test
    fun withTheRecordingSeatsStillCreak() {
        val (_, peak) = run(CrowdSynth(seed = 21, sampleRate = rate), 20f, 1f, 1f, babble = false)
        assertTrue(peak > 1e-3f, "peak $peak")
    }

    @Test
    fun theVoicesFadeWhenTheRecordingTakesOver() {
        val synth = CrowdSynth(seed = 9, sampleRate = rate)
        run(synth, 4f, 1f, 0f)
        run(synth, 6f, 1f, 0f, babble = false) // the voices ease out and the room's tail dies
        val (_, peak) = run(synth, 1f, 1f, 0f, babble = false)
        assertTrue(peak < 1e-4f, "peak $peak")
    }
}
