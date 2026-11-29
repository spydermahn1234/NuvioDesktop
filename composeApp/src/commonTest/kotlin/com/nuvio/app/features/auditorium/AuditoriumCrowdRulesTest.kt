package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class AuditoriumCrowdRulesTest {
    private val big = CrowdFacts(popularity = 120.0, voteCount = 20_000, releaseYear = 2026, afterCredits = false)
    private val credits = CrowdFacts(popularity = 40.0, voteCount = 9_000, releaseYear = 2019, afterCredits = true)

    /** The Modern hall's seats as [AuditoriumHall]'s buildSeats lays them out, on a 1920 x 1080 view. */
    private fun modernLayout(): CrowdLayout {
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
                !(abs(x - aisleL) < aisleHalf || abs(x - aisleR) < aisleHalf)
            }
            CrowdRowLayout(cols, leftAisle = (aisleL - cx - stagger) / seatW, rightAisle = (aisleR - cx - stagger) / seatW)
        })
    }

    private val layout = modernLayout()
    private val lastRow = layout.rows.lastIndex
    private val seatCount = layout.rows.sumOf { it.cols.size }

    private fun planOf(
        size: CrowdSize = CrowdSize.Busy,
        seed: Int = 42,
        theme: AuditoriumTheme = AuditoriumTheme.Modern,
        facts: CrowdFacts? = null,
        obstruct: Boolean = true,
    ) = CrowdRules.plan(layout, size, seed, theme, facts, obstruct)

    private fun moment(phase: CrowdPhase, ms: Long, lights: Float = 1f, video: Boolean = false) =
        CrowdMoment(phase, ms, timeSec = ms / 1000f, houseLights = lights, videoOnScreen = video)

    private fun frameAt(plan: CrowdPlan, phase: CrowdPhase, ms: Long, lights: Float = 1f, video: Boolean = false) =
        CrowdRules.frame(plan, layout, moment(phase, ms, lights, video), AuditoriumLength.Normal)

    // ---- how full ----

    @Test
    fun sizeForThresholdsAndNull() {
        assertEquals(CrowdSize.Busy, CrowdRules.sizeFor(null, 2026))
        assertEquals(CrowdSize.Busy, CrowdRules.sizeFor(CrowdFacts(null, null, null, false), 2026))
        assertEquals(CrowdSize.SoldOut, CrowdRules.sizeFor(CrowdFacts(95.0, 100, 1999, false), 2026))
        assertEquals(CrowdSize.SoldOut, CrowdRules.sizeFor(CrowdFacts(20.0, 2_000, 2026, false), 2026), "a big new release")
        assertEquals(CrowdSize.Busy, CrowdRules.sizeFor(CrowdFacts(20.0, 400, 2025, false), 2026), "new, few votes yet")
        assertEquals(CrowdSize.Packed, CrowdRules.sizeFor(CrowdFacts(35.0, 2_000, 2015, false), 2026))
        assertEquals(CrowdSize.Busy, CrowdRules.sizeFor(CrowdFacts(10.0, 12_000, 1994, false), 2026))
        assertEquals(CrowdSize.Quiet, CrowdRules.sizeFor(CrowdFacts(5.0, 1_200, 2001, false), 2026))
        assertEquals(CrowdSize.Handful, CrowdRules.sizeFor(CrowdFacts(1.0, 40, 1971, false), 2026))
    }

    @Test
    fun seedForIsStableAndNeverNegative() {
        assertEquals(CrowdRules.seedFor("tt0111161"), CrowdRules.seedFor("tt0111161"))
        assertNotEquals(CrowdRules.seedFor("tt0111161"), CrowdRules.seedFor("tt0068646"))
        for (id in listOf("", "x", "tt9999999999999999", "a very long id with spaces and ünïcode ".repeat(20))) {
            assertTrue(CrowdRules.seedFor(id) >= 0, id)
        }
    }

    @Test
    fun doorsScaleWithLength() {
        assertEquals(CrowdRules.DOORS_MS, CrowdRules.doorsMs(AuditoriumLength.Normal))
        assertEquals((CrowdRules.DOORS_MS * AuditoriumLength.Short.scale).toLong(), CrowdRules.doorsMs(AuditoriumLength.Short))
    }

    // ---- the plan ----

    @Test
    fun planIsDeterministicForASeed() {
        assertEquals(planOf(seed = 7), planOf(seed = 7))
        assertNotEquals(planOf(seed = 7), planOf(seed = 8))
    }

    @Test
    fun planTakesTheSizesShareOfSeats() {
        for (size in CrowdSize.entries) {
            val share = planOf(size = size).patrons.size / seatCount.toFloat()
            assertTrue(abs(share - size.share) <= 0.03f, "$size: $share")
        }
    }

    @Test
    fun everyoneHasTheirOwnRealSeat() {
        for (seed in 1..20) for (size in CrowdSize.entries) {
            val plan = planOf(size = size, seed = seed)
            val seats = plan.patrons.map { it.row to it.col }
            assertEquals(seats.size, seats.toSet().size, "two in one seat")
            for (p in plan.patrons) assertTrue(p.col in layout.rows[p.row].cols, "row ${p.row} has no col ${p.col}")
            assertEquals(plan.patrons.indices.toList(), plan.patrons.map { it.id })
            for (p in plan.patrons) p.partner?.let { assertEquals(p.id, plan.patrons[it].partner, "partners pair up") }
        }
    }

    @Test
    fun palaceAndModernDressDifferently() {
        val palace = planOf(size = CrowdSize.SoldOut, theme = AuditoriumTheme.Palace).patrons
        val banned = setOf(PatronShape.Hood, PatronShape.Cap, PatronShape.Beanie, PatronShape.Kid)
        assertTrue(palace.none { it.shape in banned || it.prop == PatronProp.Phone })
        val modern = planOf(size = CrowdSize.SoldOut, theme = AuditoriumTheme.Modern).patrons
        assertTrue(modern.none { it.shape == PatronShape.Hat })
    }

    @Test
    fun exactlyOneTallInTheLastRowWhenObstructed() {
        for (seed in 1..10) {
            val tall = planOf(seed = seed, size = CrowdSize.Handful, obstruct = true).patrons.filter { it.tall }
            assertEquals(1, tall.size)
            assertEquals(lastRow, tall[0].row)
            val nearest = layout.rows[lastRow].cols.minOf { abs(it) }
            assertEquals(nearest, abs(tall[0].col))
            assertTrue(planOf(seed = seed, obstruct = false).patrons.none { it.tall })
        }
    }

    @Test
    fun staysOnlyWithAnAfterCreditsScene() {
        assertTrue(planOf(facts = big).patrons.none { it.stays })
        assertTrue(planOf(facts = null).patrons.none { it.stays })
        val stayers = planOf(facts = credits).patrons.count { it.stays }
        assertTrue(stayers in 3..12, "$stayers stay")
    }

    @Test
    fun driveInAndNoSeatsGiveEmpty() {
        assertEquals(CrowdPlan.Empty, planOf(theme = AuditoriumTheme.DriveIn))
        assertEquals(CrowdPlan.Empty, CrowdRules.plan(CrowdLayout(emptyList()), CrowdSize.Busy, 1, AuditoriumTheme.Modern, null, true))
        val bare = CrowdLayout(listOf(CrowdRowLayout(emptyList(), -3f, 3f)))
        assertEquals(CrowdPlan.Empty, CrowdRules.plan(bare, CrowdSize.Busy, 1, AuditoriumTheme.Palace, null, true))
    }

    // ---- frames ----

    @Test
    fun latecomersSeatsStayEmptyThroughTheDoors() {
        val plan = planOf(size = CrowdSize.SoldOut)
        val late = plan.patrons.filter { it.latecomer }
        assertEquals(2, late.size)
        assertTrue(late.all { !it.fromFront && it.arriveMs in 4_000L..25_000L })
        var ms = 0L
        while (ms <= CrowdRules.DOORS_MS) {
            val f = frameAt(plan, CrowdPhase.Doors, ms)
            for (p in late) assertEquals(0f, f.poses[p.id].visible, "latecomer ${p.id} at $ms")
            ms += 250L
        }
    }

    @Test
    fun allDoorsWalksAreFinishedByTheEndOfTheDoors() {
        for (seed in 1..10) {
            val plan = planOf(size = CrowdSize.SoldOut, seed = seed)
            for (length in AuditoriumLength.entries) {
                val f = CrowdRules.frame(
                    plan, layout, moment(CrowdPhase.Doors, CrowdRules.doorsMs(length)), length,
                )
                for (p in plan.patrons) {
                    if (p.latecomer) continue
                    val pose = f.poses[p.id]
                    assertEquals(0f, pose.rise, "seat ${p.id}")
                    assertEquals(1f, pose.visible)
                    assertEquals(p.row.toFloat(), pose.row)
                    assertEquals(p.col.toFloat(), pose.col)
                }
            }
        }
    }

    @Test
    fun someoneIsWalkingInDuringTheDoors() {
        val plan = planOf(size = CrowdSize.Packed)
        val f = frameAt(plan, CrowdPhase.Doors, 4_000L)
        assertTrue(f.poses.any { it.visible > 0f && it.rise > 0.9f })
        assertTrue(f.poses.any { it.visible == 0f }, "not everyone is in yet")
    }

    @Test
    fun everyoneSeatedAtThePreshowsStartButTheLatecomers() {
        val plan = planOf(size = CrowdSize.SoldOut)
        val f = frameAt(plan, CrowdPhase.Preshow, 0L, lights = 0f, video = true)
        for (p in plan.patrons) {
            val pose = f.poses[p.id]
            if (p.latecomer) {
                assertEquals(0f, pose.visible)
            } else {
                assertEquals(0f, pose.rise)
                assertEquals(1f, pose.visible)
                assertEquals(0f, pose.phone, "phones are off in the pre-show")
            }
        }
        // A latecomer comes in crouched with a torch, then sits.
        val late = plan.patrons.first { it.latecomer }
        val walking = frameAt(plan, CrowdPhase.Preshow, late.arriveMs + 300L, lights = 0f).poses[late.id]
        assertEquals(1f, walking.visible)
        assertEquals(0.6f, walking.rise)
        assertEquals(1f, walking.torch)
        assertTrue(walking.row > lastRow)
        val sat = frameAt(plan, CrowdPhase.Preshow, late.arriveMs + 60_000L, lights = 0f).poses[late.id]
        assertEquals(0f, sat.rise)
        assertEquals(0f, sat.torch)
        assertEquals(late.col.toFloat(), sat.col)
    }

    @Test
    fun slouchIsFullWheneverTheVideoIsOnScreen() {
        val plan = planOf()
        val tall = plan.patrons.first { it.tall }
        for (phase in CrowdPhase.entries) for (ms in listOf(0L, 3_000L, 4_500L, 9_000L)) {
            assertEquals(1f, CrowdRules.frame(plan, layout, moment(phase, ms, 0.5f, video = true), AuditoriumLength.Normal).poses[tall.id].slouch)
        }
        assertEquals(0f, frameAt(plan, CrowdPhase.Doors, 9_000L).poses[tall.id].slouch)
        assertEquals(0f, frameAt(plan, CrowdPhase.Opening, 1_000L).poses[tall.id].slouch)
        assertEquals(1f, frameAt(plan, CrowdPhase.Opening, AuditoriumRules.OPEN_SETTLED).poses[tall.id].slouch)
        assertEquals(1f, frameAt(plan, CrowdPhase.Glide, 100L, lights = 0f).poses[tall.id].slouch)
        assertTrue(plan.patrons.filter { !it.tall }.all { p -> frameAt(plan, CrowdPhase.Preshow, 0L).poses[p.id].slouch == 0f })
    }

    @Test
    fun phonesGoDarkAsTheLightsDim() {
        val plan = planOf(size = CrowdSize.SoldOut)
        val phones = plan.patrons.filter { it.prop == PatronProp.Phone }
        assertTrue(phones.isNotEmpty())
        val up = frameAt(plan, CrowdPhase.Opening, 0L, lights = 1f)
        assertTrue(phones.all { up.poses[it.id].phone > 0.99f })
        val dim = frameAt(plan, CrowdPhase.Opening, 2_000L, lights = 0.3f)
        assertEquals(1, phones.count { dim.poses[it.id].phone > 0.5f }, "one straggler")
        val dark = frameAt(plan, CrowdPhase.Opening, 2_400L, lights = 0f)
        assertTrue(phones.all { dark.poses[it.id].phone == 0f })
    }

    @Test
    fun murmurHushesWithTheLightsAndIsSilentInThePreshow() {
        for (size in CrowdSize.entries) {
            for (ms in listOf(0L, 5_000L, 60_000L)) {
                assertEquals(0f, CrowdRules.murmur(size, moment(CrowdPhase.Preshow, ms, 0f), AuditoriumLength.Normal))
                assertEquals(0f, CrowdRules.murmur(size, moment(CrowdPhase.Glide, ms, 0f), AuditoriumLength.Normal))
            }
            for (lights in listOf(0f, 0.2f, 0.35f)) {
                assertEquals(0f, CrowdRules.murmur(size, moment(CrowdPhase.Opening, 1_500L, lights), AuditoriumLength.Normal))
            }
            assertTrue(CrowdRules.murmur(size, moment(CrowdPhase.Opening, 0L, 1f), AuditoriumLength.Normal) > 0.3f)
            assertTrue(CrowdRules.murmur(size, moment(CrowdPhase.Doors, 10_000L), AuditoriumLength.Normal) > 0.3f)
            assertEquals(0f, CrowdRules.murmur(size, moment(CrowdPhase.Closing, 1_000L, 0f), AuditoriumLength.Normal))
        }
        assertEquals(0f, CrowdRules.activity(CrowdSize.Busy, moment(CrowdPhase.Glide, 500L, 0f), AuditoriumLength.Normal))
        assertTrue(CrowdRules.activity(CrowdSize.Busy, moment(CrowdPhase.Doors, 5_000L), AuditoriumLength.Normal) > 0.4f)
        assertTrue(CrowdRules.activity(CrowdSize.Busy, moment(CrowdPhase.Preshow, 7_000L, 0f), AuditoriumLength.Normal) > 0.1f)
    }

    @Test
    fun everyoneButTheStayersIsGoneByTheEndOfTheClosing() {
        for (seed in 1..10) for (size in listOf(CrowdSize.Quiet, CrowdSize.SoldOut)) {
            val plan = planOf(size = size, seed = seed, facts = credits)
            val end = AuditoriumRules.CLOSE_FADE_START + CrowdRules.CLOSING_LINGER_MS
            val f = frameAt(plan, CrowdPhase.Closing, end, lights = 1f)
            for (p in plan.patrons) {
                val pose = f.poses[p.id]
                if (p.stays) {
                    assertEquals(1f, pose.visible)
                    assertEquals(0f, pose.rise, "stayer ${p.id} stays seated")
                } else {
                    val gone = pose.visible == 0f || pose.row > lastRow + 1.5f || pose.row < -0.7f
                    assertTrue(gone, "patron ${p.id} still in at row ${pose.row}")
                }
            }
            // Everyone starts the closing seated, latecomers too.
            val start = frameAt(plan, CrowdPhase.Closing, 0L, lights = 0f)
            assertTrue(start.poses.all { it.rise == 0f && it.visible == 1f })
            // And someone is up and leaving in the middle of it.
            val mid = frameAt(plan, CrowdPhase.Closing, 6_000L, lights = 1f)
            assertTrue(mid.poses.any { it.rise > 0.9f })
        }
    }

    @Test
    fun frameNeverThrowsForOddInput() {
        val plan = planOf(size = CrowdSize.SoldOut, facts = credits)
        val odd = listOf(
            CrowdMoment(CrowdPhase.Doors, -5_000L, Float.NaN, Float.NaN, false),
            CrowdMoment(CrowdPhase.Closing, Long.MAX_VALUE, Float.POSITIVE_INFINITY, 7f, true),
            CrowdMoment(CrowdPhase.Preshow, Long.MIN_VALUE, -1e9f, -3f, false),
            CrowdMoment(CrowdPhase.Opening, 3_000L, 1e7f, 0.5f, false),
        )
        val layouts = listOf(
            layout,
            CrowdLayout(emptyList()),
            CrowdLayout(listOf(CrowdRowLayout(emptyList(), Float.NaN, Float.NaN))),
            CrowdLayout(listOf(CrowdRowLayout(listOf(0, 1, 2), -1.5f, 3.5f))),
        )
        for (l in layouts) for (m in odd) for (phase in CrowdPhase.entries) {
            val f = CrowdRules.frame(plan, l, m.copy(phase = phase), AuditoriumLength.Normal)
            assertEquals(plan.patrons.size, f.poses.size)
            assertTrue(f.poses.all { !it.row.isNaN() && !it.col.isNaN() && !it.rise.isNaN() && !it.bob.isNaN() })
            CrowdRules.murmur(CrowdSize.Busy, m.copy(phase = phase), AuditoriumLength.Normal)
            CrowdRules.activity(CrowdSize.Busy, m.copy(phase = phase), AuditoriumLength.Normal)
        }
        // A one-row hall plans and poses too.
        val one = CrowdLayout(listOf(CrowdRowLayout(listOf(-2, -1, 0, 1, 2), -3.5f, 3.5f)))
        val small = CrowdRules.plan(one, CrowdSize.SoldOut, 3, AuditoriumTheme.Modern, credits, true)
        assertTrue(small.patrons.isNotEmpty())
        for (phase in CrowdPhase.entries) for (ms in 0L..20_000L step 500L) {
            CrowdRules.frame(small, one, moment(phase, ms, 0.5f), AuditoriumLength.Normal)
        }
        assertEquals(CrowdFrame(emptyList()), CrowdRules.frame(CrowdPlan.Empty, layout, moment(CrowdPhase.Doors, 0L), AuditoriumLength.Normal))
    }

    @Test
    fun idleMotionIsSmooth() {
        val plan = planOf(size = CrowdSize.Packed)
        var prev = frameAt(plan, CrowdPhase.Opening, 0L, lights = 1f)
        var t = 0f
        while (t < 60f) {
            t += 1f / 60f
            val f = CrowdRules.frame(plan, layout, CrowdMoment(CrowdPhase.Opening, 0L, t, 1f, false), AuditoriumLength.Normal)
            for (i in f.poses.indices) {
                assertTrue(abs(f.poses[i].turn - prev.poses[i].turn) < 0.08f, "turn jumps for ${plan.patrons[i].id} at $t")
                assertTrue(abs(f.poses[i].lean - prev.poses[i].lean) < 0.08f, "lean jumps at $t")
                assertTrue(abs(f.poses[i].turn) <= 1f)
            }
            prev = f
        }
    }

    @Test
    fun latecomersWhoCameInSitThroughTheGlide() {
        val plan = CrowdRules.plan(layout, CrowdSize.SoldOut, 7, AuditoriumTheme.Modern, null, obstruct = true)
        val late = plan.patrons.filter { it.latecomer }
        assertTrue(late.isNotEmpty())
        val glide = { played: Long ->
            CrowdRules.frame(
                plan, layout,
                CrowdMoment(CrowdPhase.Glide, 100L, 1f, 0f, videoOnScreen = false, preshowPlayedMs = played),
                AuditoriumLength.Normal,
            )
        }
        // No pre-show (or a short one): they never came in.
        for (p in late) assertEquals(0f, glide(0L).poses[p.id].visible)
        // A long pre-show: they are in their seats.
        val f = glide(120_000L)
        for (p in late) {
            assertEquals(1f, f.poses[p.id].visible)
            assertEquals(0f, f.poses[p.id].rise)
        }
    }
}
