// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight.room

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class EveningPlannerTest {
    private val london = ZoneId.of("Europe/London")
    private fun at(time: String, day: String = "2026-12-29") = Instant.parse("${day}T$time:00Z").toEpochMilli()
    private fun clock(ms: Long) = Instant.ofEpochMilli(ms).toString().substring(11, 16)
    private fun List<PlanSlot>.said() = map { "${it.id} ${clock(it.startMs)}-${clock(it.endMs)}" }
    private fun title(id: String, minutes: Int) = PlanTitle(PlanRef("movie", id, id), minutes)
    private fun live(from: String, to: String, name: String = "Match") = PlanSlot("live", PlanKind.Live, name, at(from), at(to), channel = "One")

    /** evening.json of the handoff. */
    private val evening = PlanDraft(at("19:15"), at("23:00"), musicMinutes = 45, breakMinutes = 10, film = title("film", 88), extras = listOf(title("documentary", 32)), windMinutes = 50)
    private fun ready(d: PlanDraft) = assertIs<PlanResult.Ready>(EveningPlanner.plan(d))
    private fun accepted(d: PlanDraft = evening) = EveningPlan(1, d.finishMs, d.windMinutes, ready(d).slots)

    @Test
    fun theEveningOfTheHandoff() {
        val r = ready(evening)
        assertEquals(listOf("mix 19:15-20:00", "break 20:00-20:10", "film 20:10-21:38", "extra 21:38-22:10", "windDown 22:10-23:00"), r.slots.said())
        assertEquals(225, r.slots.sumOf { it.minutes })
        assertTrue(r.dropped.isEmpty())
    }

    @Test
    fun twentyFiveMinutesLate() {
        val plan = accepted()
        assertEquals(25, EveningPlanner.lateBy(plan.slots, at("20:35"), null, emptySet()))
        val r = assertIs<PlanResult.Ready>(EveningPlanner.replan(plan, at("20:35"), 25))
        assertEquals(listOf("mix 19:15-20:00", "break 20:00-20:10", "film 20:35-22:03", "windDown 22:03-23:00"), r.slots.said())
        assertEquals(listOf("extra"), r.dropped.map { it.id })
        assertEquals(88, r.slots[2].minutes)
        assertEquals(57, r.slots[3].minutes)
        // A preview changes nothing.
        assertEquals(accepted(), plan)
    }

    @Test
    fun atTwentyFiveToEightTheMusicHasTwentyFiveMinutesLeft() {
        val slots = accepted().slots
        val now = at("19:35")
        assertEquals(25, ((slots[0].endMs - now) / MINUTE).toInt())
        assertEquals(SlotState.Suggested, EveningPlanner.states(slots, now, null, emptySet())["mix"], "nothing says that it plays")
        assertEquals(SlotState.Playing, EveningPlanner.states(slots, now, "mix", emptySet())["mix"])
        assertEquals(SlotState.Next, EveningPlanner.states(slots, now, null, emptySet())["break"])
        assertEquals(SlotState.Missed, EveningPlanner.states(slots, at("21:50"), null, emptySet())["film"])
        assertEquals(SlotState.Done, EveningPlanner.states(slots, at("21:50"), null, setOf("film"))["film"])
    }

    @Test
    fun aSecondOrALateAcceptChangesNothing() {
        val plan = accepted()
        val r = assertIs<PlanResult.Ready>(EveningPlanner.replan(plan, at("20:35"), 25))
        val offer = PlanProposal(1, plan.finishMs, 50, r)
        assertEquals(PlanAnswer.Accepted, EveningPlanner.answer(plan, offer, at("20:36")))
        assertEquals(PlanAnswer.Replaced, EveningPlanner.answer(plan.copy(rev = 2), offer, at("20:36")))
        assertEquals(PlanAnswer.Stale, EveningPlanner.answer(plan, offer, at("20:45")))
        assertEquals(PlanAnswer.Stale, EveningPlanner.answer(plan, offer, at("23:00")))
    }

    @Test
    fun exactlyInTimeAndOneMinuteOver() {
        val d = PlanDraft(at("20:00"), at("21:28"), film = title("film", 88))
        assertEquals(listOf("film 20:00-21:28"), ready(d).slots.said())
        val over = assertIs<PlanResult.Clash>(EveningPlanner.plan(d.copy(finishMs = at("21:27"))))
        assertEquals(PlanClash.NoRoom to 1, over.why to over.short)
        assertEquals(PlanClash.Past, assertIs<PlanResult.Clash>(EveningPlanner.plan(d.copy(finishMs = at("20:00")))).why)
        assertEquals(PlanClash.NoRoom, assertIs<PlanResult.Clash>(EveningPlanner.plan(d.copy(finishMs = at("20:19")))).why)
    }

    @Test
    fun musicGivesWayThenABreakThatMay() {
        val tight = evening.copy(finishMs = at("21:58"), extras = emptyList())
        // 163 minutes, 50 of them at the end: 113 for a film of 88, ten of a break and what is left of the music.
        assertEquals(listOf("mix 19:15-19:30", "break 19:30-19:40", "film 19:40-21:08", "windDown 21:08-21:58"), ready(tight).slots.said())
        val tighter = ready(tight.copy(finishMs = at("21:35")))
        assertEquals(listOf("film", "windDown"), tighter.slots.map { it.id })
        assertEquals(setOf("mix", "break"), tighter.dropped.map { it.id }.toSet())
        assertIs<PlanResult.Clash>(EveningPlanner.plan(tight.copy(finishMs = at("21:35"), breakMust = true)))
    }

    @Test
    fun aProgrammeKeepsItsTimeAndIsSeenWhole() {
        val r = ready(evening.copy(fixed = listOf(live("20:00", "21:00")), extras = emptyList(), finishMs = at("23:45")))
        assertEquals(listOf("mix 19:15-20:00", "live 20:00-21:00"), r.slots.said().take(2))
        val film = r.slots.first { it.id == "film" }
        assertEquals("film 21:10-22:38", listOf(film).said().single())
        assertEquals(PlanClash.LiveBegun, assertIs<PlanResult.Clash>(EveningPlanner.plan(evening.copy(fixed = listOf(live("19:00", "20:00"))))).why)
        assertEquals(PlanClash.Overlap, assertIs<PlanResult.Clash>(EveningPlanner.plan(evening.copy(fixed = listOf(live("20:00", "21:00"), live("20:30", "21:30", "Other"))))).why)
        assertEquals(PlanClash.NoRoom, assertIs<PlanResult.Clash>(EveningPlanner.plan(evening.copy(fixed = listOf(live("22:00", "22:40"))))).why)
    }

    @Test
    fun timeThatIsNotFreeIsNeverUsed() {
        val kept = PlanSlot("kept", PlanKind.Kept, "", at("20:30"), at("21:00"))
        for (late in 0..120 step 5) {
            val plan = accepted(evening.copy(extras = listOf(title("x", 10), title("y", 25)), windMinutes = 10, fixed = listOf(kept), finishMs = at("23:59")))
            val r = EveningPlanner.replan(plan, at("19:15") + late * MINUTE, late)
            if (r !is PlanResult.Ready) continue
            r.slots.sortedBy { it.startMs }.zipWithNext().forEach { (a, b) -> assertTrue(a.endMs <= b.startMs, "$late: ${r.slots.said()}") }
            assertEquals(88, r.slots.first { it.id == "film" }.minutes)
        }
    }

    @Test
    fun aPremiereIsOnePieceWithItsFilm() {
        val d = PlanDraft(at("20:00"), at("22:00"), film = title("film", 88), premiereMinutes = 20, afterMinutes = 10)
        assertEquals(listOf("premiere 20:00-20:20", "film 20:20-21:48", "after 21:48-21:58"), ready(d).slots.said())
        assertEquals(listOf("after"), ready(d.copy(finishMs = at("21:50"))).dropped.map { it.id })
        assertIs<PlanResult.Clash>(EveningPlanner.plan(d.copy(finishMs = at("21:47"))))
        val plan = accepted(d.copy(finishMs = at("23:00")))
        val late = assertIs<PlanResult.Ready>(EveningPlanner.replan(plan, at("20:30"), 30))
        assertEquals(listOf("premiere 20:30-20:50", "film 20:50-22:18", "after 22:18-22:28"), late.slots.said())
    }

    @Test
    fun whatPlaysIsLeftAlone() {
        val plan = accepted()
        // The film began late and was paused: 70 minutes are left at 21:30.
        val r = assertIs<PlanResult.Ready>(EveningPlanner.replan(plan, at("21:30"), 0, playing = "film", left = mapOf("film" to 70)))
        assertEquals("film 20:10-22:40", r.slots.said()[2])
        assertEquals(listOf("extra"), r.dropped.map { it.id })
        assertEquals(20, r.slots.last().minutes)
        val over = assertIs<PlanResult.Ready>(EveningPlanner.replan(plan, at("22:30"), 0, playing = "film", left = mapOf("film" to 45)))
        assertEquals(15, over.overrun)
        assertEquals(0, EveningPlanner.lateBy(plan.slots, at("22:30"), "film", emptySet()))
        assertEquals(45, EveningPlanner.leftMinutes(0, 44 * MINUTE + 1))
        // One that was left half way is finished from there.
        assertEquals(50, assertIs<PlanResult.Ready>(EveningPlanner.replan(plan, at("21:00"), 0, left = mapOf("film" to 50))).slots.first { it.id == "film" }.minutes)
    }

    @Test
    fun aFilmThatNoLongerFitsIsSaidAndNotCut() {
        val c = assertIs<PlanResult.Clash>(EveningPlanner.replan(accepted(), at("21:00"), 50))
        assertEquals(PlanClash.NoRoom to 18, c.why to c.short)
    }

    @Test
    fun theClocksOfLondon() {
        val spring = LocalDate.parse("2027-03-28")
        val missing = assertIs<EveningPlanner.WallTime.Missing>(EveningPlanner.wall(spring, 90, london))
        assertEquals("2027-03-28T01:00:00Z", Instant.ofEpochMilli(missing.ms).toString())
        val twice = assertIs<EveningPlanner.WallTime.Twice>(EveningPlanner.wall(LocalDate.parse("2026-10-25"), 90, london))
        assertEquals(60 * MINUTE, twice.secondMs - twice.firstMs)
        // From 23:30 to the first 01:30 is two hours, on the clock and in truth.
        assertEquals(twice.firstMs, EveningPlanner.finishOf(Instant.parse("2026-10-24T22:30:00Z").toEpochMilli(), 90, london))
        assertIs<EveningPlanner.WallTime.At>(EveningPlanner.wall(LocalDate.parse("2026-12-29"), 23 * 60, london))
    }

    @Test
    fun bedtimeOfThisEvening() {
        fun finish(now: String, bed: Int, day: String = "2026-12-29") = Instant.ofEpochMilli(EveningPlanner.finishOf(at(now, day), bed, london)).toString().take(16)
        assertEquals("2026-12-29T23:00", finish("19:15", 23 * 60))
        assertEquals("2026-12-30T00:30", finish("19:15", 30))
        assertEquals("2026-12-29T23:00", finish("23:45", 23 * 60), "it is over: nothing is planned into tomorrow unasked")
        assertEquals("2026-12-29T23:30", finish("00:30", 23 * 60 + 30, "2026-12-30"))
        assertEquals("2026-12-30T01:00", finish("00:30", 60, "2026-12-30"))
    }
}
