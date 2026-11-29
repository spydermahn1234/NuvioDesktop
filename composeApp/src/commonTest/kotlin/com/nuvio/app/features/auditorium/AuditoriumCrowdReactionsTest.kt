package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:auditorium reactions - the detector, the poses and the applause. */
class AuditoriumCrowdReactionsTest {
    // ---- the detector, on made-up loudness envelopes (one value per 20 ms frame) ----

    /** A music bed around [db] with a little movement, [ms] long. */
    private fun bed(db: Float, ms: Int, seed: Int = 1): List<Float> =
        (0 until ms / CrowdReactionDetector.HOP_MS).map { i -> db + 1.5f * sin(i * 0.37f + seed) }

    private fun run(frames: List<Float>, comedy: Boolean = false): List<Pair<Int, CrowdHeardEvent>> {
        val d = CrowdReactionDetector()
        val out = ArrayList<Pair<Int, CrowdHeardEvent>>()
        frames.forEachIndexed { i, db -> d.feed(db, comedy)?.let { out += (i * CrowdReactionDetector.HOP_MS) to it } }
        return out
    }

    @Test
    fun aSteadyTrailerGetsNoReaction() {
        assertTrue(run(bed(-24f, 60_000)).isEmpty())
    }

    @Test
    fun aSuddenHitAfterAQuietStretchIsAFlinch() {
        val frames = bed(-24f, 8_000) + bed(-42f, 2_000) + bed(-14f, 1_500) + bed(-24f, 4_000)
        val heard = run(frames)
        val flinch = heard.firstOrNull { it.second.kind == CrowdReactionKind.Flinch }
        assertNotNull(flinch, "$heard")
        // Within 150 ms of the hit (at 10 s).
        assertTrue(flinch.first in 10_000..10_150, "at ${flinch.first}")
        assertTrue(flinch.second.strength in 0.35f..1f)
        // A bigger jump is a stronger flinch.
        val bigger = run(bed(-24f, 8_000) + bed(-50f, 2_000) + bed(-8f, 1_500))
            .first { it.second.kind == CrowdReactionKind.Flinch }
        assertTrue(bigger.second.strength > flinch.second.strength)
    }

    @Test
    fun aGentleRiseIsNoFlinch() {
        val ramp = (0 until 150).map { i -> -40f + 26f * i / 150f } // 26 dB over 3 s
        val heard = run(bed(-24f, 8_000) + bed(-40f, 2_000) + ramp + bed(-14f, 1_000))
        assertTrue(heard.none { it.second.kind == CrowdReactionKind.Flinch }, "$heard")
    }

    @Test
    fun flinchesAreAtLeastFifteenSecondsApartAndReactionsSixSeconds() {
        val hit = bed(-42f, 1_500) + bed(-14f, 600) + bed(-24f, 1_900)
        var frames = bed(-24f, 8_000)
        repeat(12) { frames = frames + hit } // a hit every 4 s for 48 s
        val heard = run(frames)
        val flinches = heard.filter { it.second.kind == CrowdReactionKind.Flinch }.map { it.first }
        assertTrue(flinches.size >= 2, "$heard")
        for (k in 1 until flinches.size) assertTrue(flinches[k] - flinches[k - 1] >= 15_000, "$flinches")
        val all = heard.map { it.first }
        for (k in 1 until all.size) assertTrue(all[k] - all[k - 1] >= 6_000, "$heard")
    }

    @Test
    fun nothingInTheFirstThreeSeconds() {
        // Silence then the music starting is the start of every trailer, not a scare.
        val heard = run(bed(-90f, 1_000) + bed(-14f, 6_000))
        assertTrue(heard.isEmpty(), "$heard")
    }

    @Test
    fun aSwellToAPeakThatCutsIsAGasp() {
        val swell = (0 until 150).map { i -> -34f + 24f * i / 150f } // up 24 dB over 3 s
        val frames = bed(-26f, 8_000) + bed(-34f, 2_000) + swell + bed(-10f, 300) + bed(-55f, 2_000) + bed(-26f, 3_000)
        val heard = run(frames)
        val gasp = heard.firstOrNull { it.second.kind == CrowdReactionKind.Gasp }
        assertNotNull(gasp, "$heard")
        val cutAt = 8_000 + 2_000 + 3_000 + 300
        assertTrue(gasp.first in cutAt..cutAt + 250, "at ${gasp.first}")
    }

    @Test
    fun aHeldQuietAfterLoudIsAHush() {
        val frames = bed(-20f, 8_000) + bed(-45f, 4_000) + bed(-20f, 2_000)
        val heard = run(frames)
        val hush = heard.firstOrNull { it.second.kind == CrowdReactionKind.Hush }
        assertNotNull(hush, "$heard")
        // After 2.5 s of the quiet (it starts at 8 s; the 200 ms level takes a moment to fall).
        assertTrue(hush.first in 10_500..11_000, "at ${hush.first}")
        // A short pause is no hush.
        assertTrue(run(bed(-20f, 8_000) + bed(-45f, 1_500) + bed(-20f, 4_000)).none { it.second.kind == CrowdReactionKind.Hush })
    }

    /** A punchline: talk, a short loud burst, a pause; repeated [times] times 11 s apart. */
    private fun jokes(times: Int): List<Float> {
        var frames = bed(-26f, 8_000)
        repeat(times) { frames = frames + bed(-26f, 8_000) + bed(-17f, 700) + bed(-45f, 1_200) + bed(-26f, 1_100) }
        return frames
    }

    @Test
    fun laughsOnlyInAComedyAndRarely() {
        assertTrue(run(jokes(12)).none { it.second.kind == CrowdReactionKind.Laugh })
        // A punchline is no scare and no gasp.
        assertTrue(run(jokes(12), comedy = true).none { it.second.kind == CrowdReactionKind.Flinch || it.second.kind == CrowdReactionKind.Gasp })
        val laughs = run(jokes(12), comedy = true).filter { it.second.kind == CrowdReactionKind.Laugh }.map { it.first }
        assertTrue(laughs.isNotEmpty(), "no laughs")
        // Twelve punchlines over two minutes: never more than a laugh every 20 s.
        assertTrue(laughs.size <= 6, "$laughs")
        for (k in 1 until laughs.size) assertTrue(laughs[k] - laughs[k - 1] >= 20_000, "$laughs")
    }

    @Test
    fun comedyIsReadFromGenreNames() {
        assertTrue(CrowdReactionDetector.isComedy(listOf("Action", "Comedy")))
        assertTrue(CrowdReactionDetector.isComedy(listOf("romantic comedy")))
        assertTrue(!CrowdReactionDetector.isComedy(listOf("Horror")))
        assertTrue(!CrowdReactionDetector.isComedy(emptyList()))
    }

    @Test
    fun rmsOfSilenceAndFullScale() {
        assertEquals(CrowdReactionDetector.FLOOR_DB, CrowdReactionDetector.rmsDb(FloatArray(160), 0, 160))
        val full = FloatArray(160) { 1f }
        assertEquals(0f, CrowdReactionDetector.rmsDb(full, 0, 160), 0.01f)
        val half = FloatArray(160) { 0.5f }
        assertEquals(-6.02f, CrowdReactionDetector.rmsDb(half, 0, 160), 0.05f)
    }

    // ---- the poses ----

    private fun layout(): CrowdLayout {
        val w = 1920f
        val cx = w / 2f
        val rows = 4
        return CrowdLayout((0 until rows).map { r ->
            val f = r / (rows - 1f)
            val seatW = w * (0.036f + 0.085f * f.pow(1.5f)) * 1.18f
            val aisleHalf = seatW * 0.55f
            val aisleL = w * (0.17f - 0.15f * f)
            val aisleR = w - aisleL
            val stagger = if (r % 2 == 1) seatW * 0.5f else 0f
            val n = ceil(w / 2f / seatW).toInt() + 2
            val cols = (-n..n).filter { i ->
                val x = cx + stagger + i * seatW
                !(abs(x - aisleL) < aisleHalf || abs(x - aisleR) < aisleHalf) && x > 0f && x < w
            }
            CrowdRowLayout(cols, leftAisle = (aisleL - cx - stagger) / seatW, rightAisle = (aisleR - cx - stagger) / seatW)
        })
    }

    private val hall = layout()
    private val plan = CrowdRules.plan(hall, CrowdSize.Packed, 7, AuditoriumTheme.Modern, null, obstruct = true)

    private fun preshow(ms: Long, timeSec: Float, reaction: CrowdReaction?) =
        CrowdMoment(CrowdPhase.Preshow, ms, timeSec, houseLights = 0.1f, videoOnScreen = true, reaction = reaction)

    @Test
    fun noReactionLeavesEveryPoseAsItWas() {
        val a = CrowdRules.frame(plan, hall, preshow(30_000L, 30f, null), AuditoriumLength.Normal)
        val b = CrowdRules.frame(plan, hall, preshow(30_000L, 30f, null).copy(reaction = null), AuditoriumLength.Normal)
        assertEquals(a, b)
        // And a reaction that has not reached anyone yet (age 0) changes nothing either.
        val c = CrowdRules.frame(plan, hall, preshow(30_000L, 30f, CrowdReaction(CrowdReactionKind.Flinch, 1f, 0L)), AuditoriumLength.Normal)
        assertEquals(a, c)
    }

    @Test
    fun everyKindMovesSomeSeatedPeopleAndNeverAWalker() {
        // Early in the pre-show, so latecomers are walking in.
        val ms = 40_000L
        val base = CrowdRules.frame(plan, hall, preshow(ms, 40f, null), AuditoriumLength.Normal)
        val walking = plan.patrons.indices.filter { i ->
            val p = plan.patrons[i]
            val pose = base.poses[i]
            pose.visible > 0f && (pose.row != p.row.toFloat() || pose.col != p.col.toFloat())
        }
        for (kind in listOf(CrowdReactionKind.Flinch, CrowdReactionKind.Gasp, CrowdReactionKind.Laugh, CrowdReactionKind.Applause)) {
            val r = CrowdReaction(kind, 0.8f, 600L)
            val f = CrowdRules.frame(plan, hall, preshow(ms, 40f, r), AuditoriumLength.Normal)
            val moved = plan.patrons.indices.count { f.poses[it] != base.poses[it] }
            val seated = plan.patrons.size - walking.size
            assertTrue(moved > seated / 5, "$kind moved only $moved of $seated")
            assertTrue(moved < plan.patrons.size, "$kind moved everyone")
            for (i in walking) assertEquals(base.poses[i], f.poses[i], "$kind moved walker $i")
        }
    }

    @Test
    fun aHushStillsTheIdleMotion() {
        var turnBase = 0f
        var turnHushed = 0f
        for (s in 0 until 60) {
            val t = 20f + s * 0.5f
            val base = CrowdRules.frame(plan, hall, preshow(20_000L, t, null), AuditoriumLength.Normal)
            val hushed = CrowdRules.frame(plan, hall, preshow(20_000L, t, CrowdReaction(CrowdReactionKind.Hush, 0.8f, 2_000L)), AuditoriumLength.Normal)
            turnBase += base.poses.sumOf { abs(it.turn).toDouble() }.toFloat()
            turnHushed += hushed.poses.sumOf { abs(it.turn).toDouble() }.toFloat()
        }
        assertTrue(turnBase > 0f)
        assertTrue(turnHushed < turnBase * 0.4f, "$turnHushed vs $turnBase")
        assertTrue(CrowdReactions.murmurScale(CrowdReaction(CrowdReactionKind.Hush, 0.8f, 2_000L)) < 0.6f)
        assertEquals(1f, CrowdReactions.murmurScale(CrowdReaction(CrowdReactionKind.Flinch, 1f, 200L)))
        assertEquals(1f, CrowdReactions.murmurScale(null))
    }

    @Test
    fun aFlinchJerksHeadsDownFast() {
        val base = CrowdRules.frame(plan, hall, preshow(20_000L, 20f, null), AuditoriumLength.Normal)
        val f = CrowdRules.frame(plan, hall, preshow(20_000L, 20f, CrowdReaction(CrowdReactionKind.Flinch, 1f, 400L)), AuditoriumLength.Normal)
        val down = plan.patrons.indices.count { f.poses[it].bob < base.poses[it].bob - 0.03f }
        assertTrue(down > plan.patrons.size / 5, "only $down")
    }

    @Test
    fun everyReactionIsSmoothAndEndsWhereItStarted() {
        // Stepped at 30 Hz like the pre-show's crowd clock: nothing jumps between two updates, and the last update
        // of a reaction is back at the pose without it (so nothing snaps when the reaction ends).
        for (kind in CrowdReactionKind.entries) {
            val dur = CrowdReactions.durationMs(kind)
            var prev: CrowdFrame? = null
            var ms = 0L
            while (ms < dur) {
                val t = 20f + ms / 1000f
                val f = CrowdRules.frame(plan, hall, preshow(20_000L, t, CrowdReaction(kind, 1f, ms)), AuditoriumLength.Normal)
                val p = prev
                if (p != null) {
                    for (i in f.poses.indices) {
                        val a = p.poses[i]
                        val b = f.poses[i]
                        assertTrue(abs(a.bob - b.bob) < 0.03f, "$kind bob jumps at $ms: ${a.bob} -> ${b.bob}")
                        assertTrue(abs(a.rise - b.rise) < 0.12f, "$kind rise jumps at $ms")
                        assertTrue(abs(a.lean - b.lean) < 0.12f, "$kind lean jumps at $ms")
                    }
                }
                prev = f
                ms += 33L
            }
            val last = CrowdReactions.durationMs(kind) - 1L
            val t = 20f + last / 1000f
            val end = CrowdRules.frame(plan, hall, preshow(20_000L, t, CrowdReaction(kind, 1f, last)), AuditoriumLength.Normal)
            val none = CrowdRules.frame(plan, hall, preshow(20_000L, t, null), AuditoriumLength.Normal)
            for (i in end.poses.indices) {
                assertEquals(none.poses[i].bob, end.poses[i].bob, 0.002f, "$kind bob at its end")
                assertEquals(none.poses[i].rise, end.poses[i].rise, 0.002f, "$kind rise at its end")
                assertEquals(none.poses[i].lean, end.poses[i].lean, 0.002f, "$kind lean at its end")
            }
        }
    }

    @Test
    fun theTallOneNeverRises() {
        val tall = plan.patrons.indexOfFirst { it.tall }
        if (tall < 0) return
        for (kind in CrowdReactionKind.entries) {
            for (age in listOf(300L, 800L, 1_500L, 2_500L)) {
                val f = CrowdRules.frame(plan, hall, preshow(20_000L, 20f, CrowdReaction(kind, 1f, age)), AuditoriumLength.Normal)
                assertEquals(0f, f.poses[tall].rise, "$kind at $age")
            }
        }
    }

    @Test
    fun liveReactionsRunOnTheCrowdsClock() {
        assertNull(CrowdReactions.live(CrowdReactionKind.Gasp, 0.5f, 10f, 9.9f))
        assertEquals(500L, CrowdReactions.live(CrowdReactionKind.Gasp, 0.5f, 10f, 10.5f)?.ageMs)
        assertNull(CrowdReactions.live(CrowdReactionKind.Gasp, 0.5f, 10f, 10f + CrowdReactions.durationMs(CrowdReactionKind.Gasp) / 1000f + 0.1f))
        assertEquals(1f, CrowdReactions.live(CrowdReactionKind.Flinch, 3f, 0f, 0.1f)?.strength)
    }

    // ---- the applause ----

    private fun facts(rating: Double?, votes: Int? = 5_000) =
        CrowdFacts(popularity = 50.0, voteCount = votes, releaseYear = 2020, afterCredits = false, voteAverage = rating)

    @Test
    fun applauseFollowsTheRating() {
        assertEquals(0f, CrowdReactions.applauseStrength(null))
        assertEquals(0f, CrowdReactions.applauseStrength(facts(null)))
        assertEquals(0f, CrowdReactions.applauseStrength(facts(6.9)))
        assertEquals(0.3f, CrowdReactions.applauseStrength(facts(7.0)), 0.001f)
        assertTrue(CrowdReactions.applauseStrength(facts(7.8)) in 0.5f..0.8f)
        assertEquals(1f, CrowdReactions.applauseStrength(facts(8.5)), 0.001f)
        assertEquals(1f, CrowdReactions.applauseStrength(facts(9.4)))
        // A high rating from a handful of votes is no reason to clap; unknown votes are trusted.
        assertEquals(0f, CrowdReactions.applauseStrength(facts(9.0, votes = 12)))
        assertTrue(CrowdReactions.applauseStrength(facts(8.0, votes = null)) > 0f)
    }

    @Test
    fun applausePlaysAsTheLightsComeUp() {
        val loved = facts(8.2)
        val start = AuditoriumRules.CLOSE_LIGHTS_START
        assertNull(CrowdReactions.applauseAt(loved, start - 1L, AuditoriumLength.Normal))
        val at = assertNotNull(CrowdReactions.applauseAt(loved, start + 1_000L, AuditoriumLength.Normal))
        assertEquals(CrowdReactionKind.Applause, at.kind)
        assertEquals(1_000L, at.ageMs)
        assertNull(CrowdReactions.applauseAt(loved, start + CrowdReactions.APPLAUSE_MS, AuditoriumLength.Normal))
        assertNull(CrowdReactions.applauseAt(facts(6.0), start + 1_000L, AuditoriumLength.Normal))
        // Short: the closing runs faster, so the applause starts earlier on the real clock.
        val shortStart = (start * AuditoriumLength.Short.scale).toLong() + 10L
        assertNotNull(CrowdReactions.applauseAt(loved, shortStart, AuditoriumLength.Short))
    }

    @Test
    fun aBigApplauseBringsSomeToTheirFeet() {
        val seated = CrowdRules.frame(plan, hall, preshow(20_000L, 20f, null), AuditoriumLength.Normal)
        fun stood(strength: Float): Int {
            val f = CrowdRules.frame(plan, hall, preshow(20_000L, 20f, CrowdReaction(CrowdReactionKind.Applause, strength, 1_800L)), AuditoriumLength.Normal)
            return plan.patrons.indices.count { f.poses[it].rise > seated.poses[it].rise + 0.5f }
        }
        assertTrue(stood(1f) > plan.patrons.size / 10, "only ${stood(1f)} stood")
        assertEquals(0, stood(0.3f))
    }

    @Test
    fun peopleStandingToLeaveClapWhereTheyStandAndWalkersAreLeftAlone() {
        val ms = AuditoriumRules.CLOSE_LIGHTS_START + 1_000L
        fun closing(r: CrowdReaction?) = CrowdMoment(CrowdPhase.Closing, ms, ms / 1000f, 1f, false, reaction = r)
        val base = CrowdRules.frame(plan, hall, closing(null), AuditoriumLength.Normal)
        val clap = CrowdRules.frame(plan, hall, closing(CrowdReaction(CrowdReactionKind.Applause, 1f, 1_000L)), AuditoriumLength.Normal)
        var standingClappers = 0
        for (i in plan.patrons.indices) {
            val p = plan.patrons[i]
            val b = base.poses[i]
            val atSeat = b.row == p.row.toFloat() && b.col == p.col.toFloat()
            if (b.visible > 0f && !atSeat) assertEquals(b, clap.poses[i], "walker $i")
            if (atSeat && b.rise > 0.9f && clap.poses[i].bob != b.bob) standingClappers++
        }
        assertTrue(standingClappers > 0, "nobody standing clapped")
    }
}
