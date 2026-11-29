package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium surround crowd, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource

class AuditoriumCrowdSurroundTest {
    private val rate = 48_000
    private val layouts = listOf(CrowdSpeakers.Stereo, CrowdSpeakers.Surround51, CrowdSpeakers.Surround71)

    @AfterTest
    fun clearSpace() = AuditoriumCrowdSpace.clear()

    private fun deg(d: Float): Float = d * PI.toFloat() / 180f

    private fun gains(speakers: CrowdSpeakers, degrees: Float): FloatArray =
        FloatArray(speakers.channels).also { speakers.gains(deg(degrees), it) }

    // ---- speakers and panning ----

    @Test
    fun surroundIsOnByDefault() {
        assertTrue(AuditoriumSettings().surroundCrowd)
        assertFalse(AuditoriumSettings(surroundCrowd = false).surroundCrowd)
    }

    @Test
    fun channelLayoutsFollowWaveFormatExtensibleOrder() {
        assertEquals(CrowdSpeakers.Surround71, CrowdSpeakers.forChannels(8))
        assertEquals(CrowdSpeakers.Surround51, CrowdSpeakers.forChannels(6))
        assertEquals(CrowdSpeakers.Stereo, CrowdSpeakers.forChannels(2))
        assertEquals(CrowdSpeakers.Stereo, CrowdSpeakers.forChannels(4))
        for (s in listOf(CrowdSpeakers.Surround51, CrowdSpeakers.Surround71)) {
            assertEquals(2, s.centre)
            assertEquals(3, s.lfe)
            assertFalse(2 in s.ring.toList() || 3 in s.ring.toList(), "centre/LFE must not be panned to")
        }
        // 7.1: straight right is SR (7), straight behind is BL/BR equally, ahead is FL/FR equally.
        val right = gains(CrowdSpeakers.Surround71, 90f)
        assertEquals(1f, right[7], 1e-4f)
        val behind = gains(CrowdSpeakers.Surround71, 180f)
        assertEquals(behind[4], behind[5], 1e-4f)
        assertTrue(behind[4] > 0.7f)
        val ahead = gains(CrowdSpeakers.Surround71, 0f)
        assertEquals(ahead[0], ahead[1], 1e-4f)
        // 5.1: the left surround at -110 degrees.
        assertEquals(1f, gains(CrowdSpeakers.Surround51, -110f)[4], 1e-4f)
        // Stereo: left is the left channel.
        val left = gains(CrowdSpeakers.Stereo, -90f)
        assertEquals(1f, left[0], 1e-4f)
        assertEquals(0f, left[1], 1e-4f)
    }

    @Test
    fun panningIsConstantPowerAllRound() {
        for (s in layouts) {
            var d = -180f
            while (d <= 180f) {
                val g = gains(s, d)
                var power = 0f
                for (x in g) power += x * x
                assertEquals(1f, power, 1e-3f, "${s.name} at $d degrees")
                assertTrue(g.all { it >= -1e-6f && it.isFinite() })
                if (!s.isStereo) {
                    assertEquals(0f, g[s.centre], 0f)
                    assertEquals(0f, g[s.lfe], 0f)
                    assertTrue(g.count { it > 1e-4f } <= 2, "pairwise: at most two speakers")
                }
                d += 2.5f
            }
        }
    }

    @Test
    fun azimuthsOfPlacesAndEvents() {
        assertEquals(0f, CrowdSpeakers.azimuthOf(0f, -1f), 1e-5f)
        assertEquals(PI.toFloat(), abs(CrowdSpeakers.azimuthOf(0f, 1f)), 1e-5f)
        assertEquals(PI.toFloat() / 2f, CrowdSpeakers.azimuthOf(1f, 0f), 1e-5f)
        for (pan in listOf(-1f, -0.5f, 0f, 0.3f, 1f)) {
            assertTrue(abs(CrowdSpeakers.eventAzimuth(pan, behind = true)) >= PI.toFloat() / 2f - 1e-4f)
            assertTrue(abs(CrowdSpeakers.eventAzimuth(pan, behind = false)) <= PI.toFloat() / 2f + 1e-4f)
        }
        // Left stays left behind you.
        assertTrue(CrowdSpeakers.eventAzimuth(-0.6f, behind = true) < 0f)
    }

    // ---- the bed ----

    @Test
    fun bedKeepsItsPowerAndLeavesCentreAndLfeAlone() {
        for (s in layouts) {
            for (routes in listOf(CrowdBedRules.recordingRoutes(s), CrowdBedRules.synthRoutes(s, rate))) {
                for (side in 0..1) {
                    val power = routes.filter { it.side == side }.sumOf { (it.gain * it.gain).toDouble() }
                    assertEquals(1.0, power, 1e-3, "${s.name} side $side")
                }
                if (!s.isStereo) {
                    assertTrue(routes.none { it.channel == s.centre || it.channel == s.lfe })
                    // Mostly sides and rears: the fronts get the least.
                    val front = routes.filter { it.channel <= 1 }.maxOf { it.gain }
                    val rest = routes.filter { it.channel > 3 }.maxOf { it.gain }
                    assertTrue(front < rest)
                }
            }
            assertEquals(CrowdBedRules.recordingRoutes(s).maxOf { it.source } + 1, CrowdBedRules.loopsFor(s))
        }
    }

    private fun correlation(a: FloatArray, b: FloatArray): Double {
        var ab = 0.0
        var aa = 0.0
        var bb = 0.0
        for (i in a.indices) {
            ab += a[i].toDouble() * b[i]
            aa += a[i].toDouble() * a[i]
            bb += b[i].toDouble() * b[i]
        }
        return ab / sqrt(aa * bb)
    }

    @Test
    fun synthBedIsDecorrelatedAcrossTheSurrounds() {
        val s = CrowdSpeakers.Surround71
        val mix = CrowdSurroundMix(s, rate)
        val frames = 512
        val rng = Random(3)
        val chans = Array(s.channels) { FloatArray(frames * 40) }
        val stereo = FloatArray(frames * 2)
        val spatial = FloatArray(frames * s.channels)
        val out = FloatArray(frames * s.channels)
        for (b in 0 until 40) {
            for (k in stereo.indices) stereo[k] = rng.nextFloat() * 2f - 1f
            mix.mix(null, stereo, spatial, frames, 1f, out)
            for (i in 0 until frames) for (c in 0 until s.channels) chans[c][b * frames + i] = out[i * s.channels + c]
        }
        // SL (6) and BR (5) both carry the left signal, at different delays: decorrelated.
        assertTrue(abs(correlation(chans[6], chans[5])) < 0.05)
        assertTrue(abs(correlation(chans[6], chans[0])) < 0.05)
        // The front left is the left signal itself, so it correlates with itself in time.
        assertEquals(0f, chans[2].maxOf { abs(it) }, 0f)
        assertEquals(0f, chans[3].maxOf { abs(it) }, 0f)
    }

    @Test
    fun recordingLoopsStartAtDifferentPoints() {
        val samples = FloatArray(48_000 * 60 * 2) { (it % 977) / 977f - 0.5f }
        val clip = CrowdClip(rate, samples)
        val starts = (0 until 3).map { k -> CrowdLoop(clip, 42 + 7919 * k, rate).position }
        assertEquals(3, starts.toSet().size)
        assertTrue(abs(starts[0] - starts[1]) > rate / 10 || abs(starts[0] - starts[2]) > rate / 10)
    }

    // ---- the synth's seat events ----

    @Test
    fun synthEventsGoAroundYouAndNeverToTheCentre() {
        val s = CrowdSpeakers.Surround51
        val synth = CrowdSynth(seed = 11, sampleRate = rate, speakers = s)
        val out = FloatArray(512 * 2)
        val spatial = FloatArray(512 * s.channels)
        val energy = DoubleArray(s.channels)
        repeat(600) {
            spatial.fill(0f)
            synth.render(out, 512, 0.6f, 1f, babble = false, spatial = spatial)
            for (i in 0 until 512) for (c in 0 until s.channels) {
                val x = spatial[i * s.channels + c]
                assertTrue(x.isFinite())
                energy[c] += x.toDouble() * x
            }
        }
        assertEquals(0.0, energy[2])
        assertEquals(0.0, energy[3])
        assertTrue(energy[4] + energy[5] > energy[0] + energy[1], "mostly behind: ${energy.toList()}")
    }

    // ---- walkers ----

    private fun pose(row: Float, col: Float, rise: Float = 1f, visible: Float = 1f) =
        PatronPose(row, col, rise, 0f, 0f, 0f, 0f, 0f, visible, 0f)

    @Test
    fun layoutMatchesTheHallsRows() {
        assertEquals(5, CrowdSpaceRules.layoutFor(AuditoriumTheme.Palace).rows.size)
        assertEquals(4, CrowdSpaceRules.layoutFor(AuditoriumTheme.Modern).rows.size)
        assertTrue(CrowdSpaceRules.layoutFor(AuditoriumTheme.DriveIn).rows.isEmpty())
        for (row in CrowdSpaceRules.layoutFor(AuditoriumTheme.Modern).rows) {
            assertTrue(row.cols.isNotEmpty())
            assertTrue(row.leftAisle < 0f && row.rightAisle > 0f)
        }
    }

    @Test
    fun posesMapAroundYou() {
        val theme = AuditoriumTheme.Modern
        val behind = assertNotNull(CrowdSpaceRules.position(theme, pose(5f, 0f)))
        assertEquals(1f, behind.second, 1e-4f)
        val front = assertNotNull(CrowdSpaceRules.position(theme, pose(-1f, 0f)))
        assertEquals(-1f, front.second, 1e-4f)
        val lastRow = assertNotNull(CrowdSpaceRules.position(theme, pose(3f, 0f)))
        assertTrue(lastRow.second < 0f && lastRow.second > -0.3f, "the last row is just ahead of you: $lastRow")
        val right = assertNotNull(CrowdSpaceRules.position(theme, pose(2f, 8f)))
        assertTrue(right.first > 0.3f)
        val left = assertNotNull(CrowdSpaceRules.position(theme, pose(2f, -8f)))
        assertTrue(left.first < -0.3f)
        assertNull(CrowdSpaceRules.position(AuditoriumTheme.DriveIn, pose(1f, 0f)))
    }

    @Test
    fun onlyThoseUpAndMovingWalk() {
        val theme = AuditoriumTheme.Palace
        val before = CrowdFrame(listOf(pose(4.5f, 3f), pose(2f, 1f, rise = 0f), pose(1f, 2f, rise = 0.6f), pose(3f, 0f)))
        val after = CrowdFrame(listOf(pose(4.4f, 3f), pose(2f, 1.2f, rise = 0f), pose(1f, 2f, rise = 0.6f), pose(3f, 0.2f, visible = 0f)))
        val walkers = CrowdSpaceRules.walkers(theme, after, before)
        assertEquals(listOf(0), walkers.map { it.id })
        assertTrue(CrowdSpaceRules.walkers(theme, after, null).isEmpty())
    }

    @Test
    fun trackerPublishesLatecomersDuringThePreshow() {
        val tracker = CrowdSpaceTracker(AuditoriumTheme.Modern, CrowdSize.Packed, 5, null, obstruct = false)
        var most = 0
        var ms = 0L
        while (ms < CrowdRules.PRESHOW_SPREAD_MS) {
            val moment = CrowdMoment(CrowdPhase.Preshow, ms, ms / 1000f, 0.1f, videoOnScreen = true)
            tracker.offer(moment, AuditoriumLength.Normal)
            most = maxOf(most, AuditoriumCrowdSpace.walkers.size)
            for (w in AuditoriumCrowdSpace.walkers) {
                assertTrue(w.x in -1f..1f && w.z in -1f..1f)
            }
            ms += 50
        }
        assertTrue(most > 0, "someone walks in during the pre-show")
    }

    // ---- reactions ----

    private fun dbfs(x: Float): Float = 20f * log10(x.coerceAtLeast(1e-9f))

    @Test
    fun reactionsAreFiniteBoundedAndLevelled() {
        for (kind in CrowdReactionKind.entries) {
            for (strength in listOf(0f, 0.5f, 1f)) {
                val sound = ReactionSoundSynth.render(kind, strength, seed = 9, sampleRate = rate)
                for (stem in sound.stems) {
                    assertTrue(stem.azimuth.isFinite())
                    for (x in stem.samples) assertTrue(x.isFinite() && abs(x) <= 0.9f, "$kind $x")
                }
                if (kind == CrowdReactionKind.Hush) {
                    assertTrue(sound.stems.isEmpty())
                    assertTrue(sound.duck in 0.45f..0.55f && sound.duckSeconds >= 3f)
                    continue
                }
                assertTrue(sound.stems.size >= 3, "$kind is spread round the room")
                val loudest = dbfs(ReactionSoundSynth.loudestRms(sound, rate))
                assertTrue(loudest <= ReactionSoundSynth.MAX_DBFS + 0.5f, "$kind $strength at $loudest dBFS")
                assertEquals(ReactionSoundSynth.levelFor(kind, strength), loudest, 1.5f, "$kind $strength")
            }
        }
        val applause = ReactionSoundSynth.render(CrowdReactionKind.Applause, 1f, 1, rate)
        val gasp = ReactionSoundSynth.render(CrowdReactionKind.Gasp, 1f, 1, rate)
        assertTrue(ReactionSoundSynth.loudestRms(applause, rate) > ReactionSoundSynth.loudestRms(gasp, rate))
        assertTrue(applause.frames / rate.toFloat() in 3.5f..4.6f)
        val laugh = ReactionSoundSynth.render(CrowdReactionKind.Laugh, 1f, 1, rate)
        assertTrue(laugh.frames / rate.toFloat() in 2f..3f)
    }

    @Test
    fun strongerApplauseHasMoreClapping() {
        fun busyShare(sound: ReactionSoundClip): Float {
            var on = 0
            var all = 0
            for (stem in sound.stems) for (x in stem.samples) { all++; if (abs(x) > 1e-3f) on++ }
            return on.toFloat() / all
        }
        // Normalised to their levels, the density shows as how much of the time is filled.
        val weak = ReactionSoundSynth.render(CrowdReactionKind.Applause, 0f, 4, rate)
        val strong = ReactionSoundSynth.render(CrowdReactionKind.Applause, 1f, 4, rate)
        assertTrue(strong.stems.size >= weak.stems.size)
        assertTrue(busyShare(strong) >= busyShare(weak) * 0.9f)
    }

    @Test
    fun reactionsAreQuickEnoughForTheSoundThread() {
        // Warm up, then the slowest (applause at full strength) must render well inside the line's 100 ms buffer.
        repeat(2) { ReactionSoundSynth.render(CrowdReactionKind.Applause, 1f, it, rate) }
        val start = TimeSource.Monotonic.markNow()
        ReactionSoundSynth.render(CrowdReactionKind.Applause, 1f, 77, rate)
        ReactionSoundSynth.render(CrowdReactionKind.Gasp, 1f, 77, rate)
        val ms = start.elapsedNow().inWholeMilliseconds
        println("applause + gasp rendered in $ms ms")
        assertTrue(ms < 400, "took $ms ms")
    }

    @Test
    fun userClipBecomesTwoStemsAtItsLevel() {
        val samples = FloatArray(rate * 2 * 2) { if (it % 2 == 0) 0.3f * kotlin.math.sin(it * 0.01f) else 0.2f }
        val sound = ReactionSoundSynth.fromClip(CrowdClip(rate, samples), CrowdReactionKind.Laugh, 1f, rate)
        assertEquals(2, sound.stems.size)
        val loudest = dbfs(ReactionSoundSynth.loudestRms(sound, rate))
        assertEquals(ReactionSoundSynth.levelFor(CrowdReactionKind.Laugh, 1f), loudest, 1f)
    }

    @Test
    fun voicesMixReactionsStepsAndTheHush() {
        for (s in layouts) {
            val voices = ReactionSoundVoices(s, rate, 2)
            assertFalse(voices.busy)
            val out = FloatArray(512 * s.channels)
            voices.play(ReactionSoundSynth.render(CrowdReactionKind.Hush, 1f, 1, rate))
            voices.play(ReactionSoundSynth.render(CrowdReactionKind.Applause, 1f, 1, rate))
            AuditoriumCrowdSpace.publish(listOf(CrowdWalker(1, -0.8f, 0.9f), CrowdWalker(2, 0.5f, 0f)))
            var lowest = 1f
            var energy = 0.0
            val centre = if (s.isStereo) -1 else s.centre
            var centreEnergy = 0.0
            repeat(rate * 5 / 512) {
                out.fill(0f)
                lowest = minOf(lowest, voices.bedGain(512))
                voices.render(out, 512)
                for (k in out.indices) {
                    assertTrue(out[k].isFinite() && abs(out[k]) < 1f)
                    energy += out[k].toDouble() * out[k]
                    if (centre >= 0 && k % s.channels == centre) centreEnergy += out[k].toDouble() * out[k]
                }
            }
            assertTrue(lowest < 0.6f, "the hush dips the bed: $lowest")
            assertTrue(energy > 0.0)
            assertEquals(0.0, centreEnergy)
            AuditoriumCrowdSpace.clear()
            // Once everything has played out, the voices go idle and the bed is back to exactly 1.
            repeat(rate * 6 / 512) {
                out.fill(0f)
                voices.bedGain(512)
                voices.render(out, 512)
            }
            assertFalse(voices.busy, s.name)
            assertEquals(1f, voices.bedGain(512))
        }
    }
}
