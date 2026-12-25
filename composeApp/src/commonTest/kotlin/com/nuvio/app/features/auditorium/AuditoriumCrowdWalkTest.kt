package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.abs
import kotlin.math.round
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:auditorium walk - legs that hold the floor, ways that keep off the screen, and the small things people do. */
class AuditoriumCrowdWalkTest {
    private val layout = HallPlan.layout()
    private val n = AuditoriumLength.Normal

    private fun plan(seed: Int, size: CrowdSize = CrowdSize.SoldOut) =
        CrowdRules.plan(layout, size, seed, AuditoriumRules.HALL, null, obstruct = true)

    private fun at(plan: CrowdPlan, phase: CrowdPhase, ms: Long, lights: Float = 1f) =
        CrowdRules.frame(plan, layout, CrowdMoment(phase, ms, ms / 1000f, lights, videoOnScreen = false), n)

    private val closingEnd = AuditoriumRules.CLOSE_FADE_START + CrowdRules.CLOSING_LINGER_MS

    private fun walks(): List<Triple<Int, CrowdPhase, LongRange>> = (1..4).flatMap {
        listOf(Triple(it, CrowdPhase.Doors, 0L..CrowdRules.DOORS_MS), Triple(it, CrowdPhase.Closing, 2_600L..closingEnd))
    }

    @Test
    fun aFootThatIsDownNeverSlides() {
        var checked = 0
        for ((seed, phase, range) in walks()) {
            val plan = plan(seed)
            var before = at(plan, phase, range.first)
            for (ms in range step 16L) {
                val now = at(plan, phase, ms)
                for (i in now.poses.indices) {
                    val a = before.poses[i].stride ?: continue
                    val b = now.poses[i].stride ?: continue
                    // Only while they are really walking: turning on the spot shuffles the feet round.
                    if (a.effort < 0.99f || b.effort < 0.99f || b.step - a.step !in 0f..0.5f) continue
                    val down = round(a.step + 0.5f - 0.5f).toInt()
                    if (abs(a.step - down) > 0.35f || abs(b.step - down) > 0.35f) continue
                    val (p, q) = if (down % 2 == 0) a.left to b.left else a.right to b.right
                    assertEquals(0f, p.lift)
                    assertTrue(abs(p.row - q.row) < 1e-3f && abs(p.col - q.col) < 1e-3f, "seed $seed $phase $ms: patron $i slides")
                    checked++
                }
                before = now
            }
        }
        assertTrue(checked > 5_000, "$checked steps seen")
    }

    @Test
    fun everyStepOnTheStairsLandsOnAStair() {
        val plan = plan(3)
        var checked = 0
        for (ms in 0L..CrowdRules.DOORS_MS step 40L) for (pose in at(plan, CrowdPhase.Doors, ms).poses) {
            val s = pose.stride ?: continue
            if (s.effort < 0.99f || pose.row !in 0.4f..3.9f) continue
            for (foot in listOf(s.left, s.right)) {
                if (foot.lift > 0f) continue
                val stair = foot.row * WalkRoute.STEPS_PER_ROW
                // Within the middle of it (the feet are a little either side of their line).
                assertTrue(abs(stair - round(stair)) < 0.25f, "a foot at row ${foot.row} at $ms")
                checked++
            }
        }
        assertTrue(checked > 200)
    }

    @Test
    fun noWayInOrOutGoesInFrontOfTheScreen() {
        val half = AuditoriumRules.SEAT_SCREEN_WIDTH / 2f
        for ((seed, phase, range) in walks()) {
            val plan = plan(seed)
            for (ms in range step 80L) {
                val frame = at(plan, phase, ms)
                for (pose in frame.poses + listOfNotNull(frame.usher)) {
                    if (pose.visible <= 0f || pose.row >= 0f) continue
                    val out = abs(pose.col + HallPlan.stagger(0)) * HallPlan.seatW(0)
                    assertTrue(out > half + 0.6f * HallPlan.seatW(0), "seed $seed $phase $ms: at row ${pose.row}, $out from the middle")
                }
            }
        }
    }

    @Test
    fun nobodyJumps() {
        for ((seed, phase, range) in walks()) {
            val plan = plan(seed)
            var before = at(plan, phase, range.first)
            for (ms in range step 16L) {
                val now = at(plan, phase, ms)
                for (i in now.poses.indices) {
                    val a = before.poses[i]
                    val b = now.poses[i]
                    if (a.visible <= 0f || b.visible <= 0f) continue
                    val who = "seed $seed $phase $ms patron $i"
                    assertTrue(abs(a.row - b.row) < 0.05f && abs(a.col - b.col) < 0.12f, "$who: ${a.row},${a.col} to ${b.row},${b.col}")
                    assertTrue(abs(WalkRoute.turnTo(a.heading, b.heading)) < 14f, "$who turns from ${a.heading} to ${b.heading}")
                    assertTrue(abs(a.rise - b.rise) < 0.08f, "$who rises from ${a.rise} to ${b.rise}")
                }
                before = now
            }
        }
    }

    @Test
    fun thoseWhoCameTogetherWalkSideBySide() {
        val lanes = plan(5).patrons.map { it.lane }.toSet()
        assertEquals(setOf(0f, HallPlan.LANE), lanes)
    }

    @Test
    fun hatsComeOffAsTheLightsGoDownButNotTheOneInFrontOfYou() {
        val plan = plan(1984)
        val hats = plan.patrons.filter { it.shape == PatronShape.Hat && !it.latecomer }
        val up = at(plan, CrowdPhase.Opening, 0L, lights = 1f)
        val down = at(plan, CrowdPhase.Opening, 2_400L, lights = 0f)
        assertTrue(hats.all { up.poses[it.id].act.hatOff == 0f })
        val off = hats.filter { down.poses[it.id].act.hatOff == 1f }
        assertTrue(off.isNotEmpty() && off.size < hats.size, "${off.size} of ${hats.size} hats off")
        assertTrue(off.none { it.tall })
    }

    @Test
    fun theUsherIsOutAndTheDoorsAreShutBeforeThePreshow() {
        val plan = plan(7)
        val open = at(plan, CrowdPhase.Doors, 6_000L)
        assertEquals(1f, open.doorLeft)
        assertEquals(1f, open.doorRight)
        assertNotNull(open.usher)
        val end = AuditoriumRules.openingSettledMs(n, fromDoors = true)
        val settled = at(plan, CrowdPhase.Opening, end, lights = 0f)
        assertNull(settled.usher)
        assertEquals(0f, settled.doorLeft + settled.doorRight)
        // The door is still open while they go out by it.
        for (ms in 0L..end step 50L) {
            val f = at(plan, CrowdPhase.Opening, ms, lights = 0f)
            if (f.usher != null) assertTrue(f.doorRight > 0.9f, "the usher walks into a door at $ms")
        }
        assertNotNull(at(plan, CrowdPhase.Closing, closingEnd).usher)
    }

    @Test
    fun aDoorOpensForALatecomerAndClosesBehindThem() {
        val plan = (1..40).map { plan(it) }.first { p -> p.patrons.any { it.latecomer && it.fromFront } }
        val late = plan.patrons.filter { it.latecomer && it.fromFront }.maxBy { it.arriveMs }
        fun door(ms: Long) = at(plan, CrowdPhase.Preshow, ms, lights = 0f).let { if (late.aisleRight) it.doorRight else it.doorLeft }
        assertTrue(door(late.arriveMs + 800L) > 0.7f)
        assertEquals(0f, door(late.arriveMs + 6_000L))
    }

    @Test
    fun atMostOneOfThemDropsThePopcornAndItStaysThere() {
        var some = 0
        for (seed in 1..30) {
            val plan = plan(seed)
            val clumsy = plan.patrons.filter { it.spills }
            assertTrue(clumsy.size <= 1)
            if (clumsy.isEmpty()) continue
            some++
            assertEquals(PatronProp.Popcorn, clumsy[0].prop)
            assertNull(at(plan, CrowdPhase.Doors, clumsy[0].arriveMs).spill)
            val after = assertNotNull(at(plan, CrowdPhase.Doors, CrowdRules.DOORS_MS).spill)
            val later = assertNotNull(at(plan, CrowdPhase.Preshow, 1_000L, lights = 0f).spill)
            assertEquals(after.row, later.row)
            assertEquals(after.col, later.col)
        }
        assertTrue(some in 5..29, "$some of 30 films")
    }
}
