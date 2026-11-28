package com.spydermahn.nuvioremote

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ForgeTest {
    private fun m(id: String, outcome: String) = ForgeMission(id, "spydermahn1234/NuvioDesktop", id, outcome, "")

    @Test
    fun needsYouAndRevertedComeFirst() {
        val missions = listOf(m("a", "nothing"), m("b", "shipped"), m("c", "reverted"), m("d", "progress"), m("e", "needs_you"), m("f", "shipped"))
        assertEquals(listOf("e", "c", "b", "f", "d", "a"), Forge.ordered(missions).map { it.id })
        assertEquals(listOf("c", "e"), Forge.needsYou(missions).map { it.id })
    }

    @Test
    fun labelsAndTones() {
        assertEquals("Needs you", Forge.label("needs_you"))
        assertEquals("In progress", Forge.label("progress"))
        assertEquals(ForgeTone.Bad, Forge.tone("reverted"))
        assertEquals(ForgeTone.Good, Forge.tone("shipped"))
        assertEquals(ForgeTone.Quiet, Forge.tone("nothing"))
        assertEquals("NuvioDesktop", Forge.repoName("spydermahn1234/NuvioDesktop"))
    }

    @Test
    fun plans() {
        val plans = listOf(
            ForgePlan("Film hooks", "r", "planned", 4, 5),
            ForgePlan("Old", "r", "done", 3, 3),
            ForgePlan("Asked", "r", "needs_you", 0, 4),
            ForgePlan("New", "r", "planned", 0, 6),
        )
        assertEquals(listOf("Film hooks", "Asked", "New"), Forge.activePlans(plans).map { it.title })
        assertEquals("Phase 4 of 5 shipped", Forge.planLine(plans[0]))
        assertEquals("Waiting for you", Forge.planLine(plans[2]))
        assertEquals("Not started · 6 phases", Forge.planLine(plans[3]))
    }

    @Test
    fun finishedLine() {
        val zone = ZoneId.of("Europe/London")
        val now = Instant.parse("2026-11-28T21:00:00Z")
        assertEquals("today 20:28", Forge.finishedLine("2026-11-28T20:28:00Z", now, zone))
        assertEquals("yesterday 08:10", Forge.finishedLine("2026-11-27T08:10:00Z", now, zone))
        assertEquals("Nov 26 21:05", Forge.finishedLine("2026-11-26T21:05:00Z", now, zone))
        assertEquals("", Forge.finishedLine("not a time", now, zone))
    }
}
