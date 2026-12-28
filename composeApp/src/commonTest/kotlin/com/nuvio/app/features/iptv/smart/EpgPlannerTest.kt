// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import com.nuvio.app.features.iptv.IptvReminder
import com.nuvio.app.features.iptv.smart.Evening.ahead
import com.nuvio.app.features.iptv.smart.Evening.ask
import com.nuvio.app.features.iptv.smart.Evening.bass
import com.nuvio.app.features.iptv.smart.Evening.changed
import com.nuvio.app.features.iptv.smart.Evening.changedAt
import com.nuvio.app.features.iptv.smart.Evening.divers
import com.nuvio.app.features.iptv.smart.Evening.engine
import com.nuvio.app.features.iptv.smart.Evening.film
import com.nuvio.app.features.iptv.smart.Evening.film2
import com.nuvio.app.features.iptv.smart.Evening.form
import com.nuvio.app.features.iptv.smart.Evening.moved
import com.nuvio.app.features.iptv.smart.Evening.now
import com.nuvio.app.features.iptv.smart.Evening.orbit
import com.nuvio.app.features.iptv.smart.Evening.until
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:smart-guide - My channel (Checks.md of the brief). */
class EpgPlannerTest {
    private val line = listOf(orbit, film, bass)
    private fun save(slots: List<Airing>, old: EpgPlan?, reminders: List<IptvReminder>, all: List<Airing> = ahead, at: Long = now) = EpgPlanner.save(slots, old, all, reminders, "p", until, 10, at)
    private fun List<IptvReminder>.after(s: EpgPlanner.Saving) = filterNot { it.id in s.remove } + s.add
    private val byHand = IptvReminder("p", "forge", "Forge", "Inside the Engine", engine.startMs, engine.endMs, autoSwitch = true)

    @Test
    fun `the evening of the brief`() {
        val made = assertIs<EpgLine.Ready>(EpgPlanner.line(ahead, form(), ask()))
        assertEquals(line, made.slots)
        assertEquals(listOf(10, 5), made.gaps)
        assertEquals(190, made.minutes)
        assertEquals(15 to 5, made.before to made.after)
        // One minute less, and the first join is not allowed any more.
        assertTrue(assertIs<EpgLine.Ready>(EpgPlanner.line(ahead, form(gap = 9), ask())).slots != line)
    }

    @Test
    fun `one that has begun is never in it, and nothing ends too late`() {
        val made = assertIs<EpgLine.Ready>(EpgPlanner.line(ahead, form(), ask(now = orbit.startMs + 1)))
        assertTrue(orbit !in made.slots)
        assertTrue(made.slots.last().endMs <= until)
        assertEquals(EpgLine.Nothing, EpgPlanner.line(emptyList(), form(), ask()))
    }

    @Test
    fun `a chosen one is in it, or it is said why not`() {
        val made = assertIs<EpgLine.Ready>(EpgPlanner.line(ahead, form(pins = listOf(divers)), ask()))
        assertTrue(divers in made.slots && orbit !in made.slots && film !in made.slots)
        assertIs<EpgLine.Pinned>(EpgPlanner.line(ahead, form(pins = listOf(divers, film)), ask()))
        assertEquals(film2, assertIs<EpgLine.Pinned>(EpgPlanner.line(ahead, form(pins = listOf(film2)), ask())).pin)
        // The one showing that was chosen, not the other one of the same film.
        assertIs<EpgLine.Pinned>(EpgPlanner.line(ahead, form(gap = 0, pins = listOf(orbit, bass)), ask()))
    }

    @Test
    fun `it is the best there is, on any guide`() {
        repeat(150) { seed ->
            val r = Random(seed)
            val all = List(r.nextInt(3, 10)) { i -> val from = now + r.nextInt(0, 200) * MIN; Evening.airing("T$i", listOf("Horizon", "Forge")[r.nextInt(2)], from, from + r.nextInt(15, 80) * MIN, "space".takeIf { r.nextBoolean() }) }
            val gap = listOf(0, 10, 30)[r.nextInt(3)]
            var best = 0 to 0
            fun walk(path: List<Airing>) {
                if (path.isNotEmpty()) { val v = path.sumOf { it.minutes } to path.sumOf { EpgRules.score(it, ask()) }; if (compareValuesBy(v, best, { it.first }, { it.second }) > 0) best = v }
                if (path.size < 6) all.filter { it.minutes >= 20 && it.endMs <= until && (path.isEmpty() || it.startMs - path.last().endMs in 0..gap * MIN) }.forEach { walk(path + it) }
            }
            walk(emptyList())
            val made = EpgPlanner.line(all, form(gap = gap), ask())
            val got = (made as? EpgLine.Ready)?.slots.orEmpty()
            assertEquals(best, got.sumOf { it.minutes } to got.sumOf { EpgRules.score(it, ask()) }, "seed $seed")
        }
    }

    @Test
    fun `a guide of a hundred thousand programmes takes a moment`() {
        val r = Random(1)
        val all = List(100_000) { i -> val from = now + r.nextInt(0, 220) * MIN; Evening.airing("T$i", "C${i % 9_000}", from, from + r.nextInt(20, 90) * MIN) }
        EpgPlanner.line(all, form(), ask())
        val began = System.nanoTime()
        EpgPlanner.line(all, form(), ask())
        val ms = (System.nanoTime() - began) / 1_000_000
        println("planner: $ms ms")
        assertTrue(ms < 3_000, "$ms ms")
    }

    @Test
    fun `swap has only what fits with the others`() {
        val shorter = Evening.airing("Short", "Forge", bass.startMs, bass.startMs + 30 * MIN)
        val clash = Evening.airing("Clash", "Forge", film.endMs - MIN, bass.endMs)
        assertEquals(listOf(shorter), EpgPlanner.swaps(ahead + shorter + clash, line, 2, form(), ask()))
        assertTrue(EpgPlanner.swaps(ahead, line, 1, form(), ask()).isEmpty())
    }

    @Test
    fun `saved twice it is three alerts and no switch, and what was set by hand stays`() {
        val first = save(line, null, listOf(byHand))
        val once = listOf(byHand).after(first)
        assertEquals(3, first.add.size)
        val second = save(line, first.plan, once)
        val twice = once.after(second)
        assertEquals(once, twice)
        assertEquals(listOf(EpgSaved.There, EpgSaved.There, EpgSaved.There), second.said.map { it.second })
        assertEquals(1, twice.count { it.autoSwitch })
        // Taken away: its own go, the other does not, also after the second time.
        assertEquals(listOf(byHand), twice.filterNot { it.id in EpgPlanner.drop(second.plan, twice, "p") })
    }

    @Test
    fun `a reminder that was there is not the line-up's, and stays with its switch`() {
        val own = IptvReminder("p", "lantern", "Lantern", film.title, film.startMs, film.endMs, autoSwitch = true)
        val s = save(line, null, listOf(own))
        assertEquals(EpgSaved.There, s.said[1].second)
        assertEquals(listOf(own), listOf(own).after(s).filterNot { it.id in EpgPlanner.drop(s.plan, listOf(own).after(s), "p") })
        // Made a switch by hand since: it is the viewer's now.
        val mine = listOf(own).after(s).map { it.copy(autoSwitch = true) }
        assertTrue(EpgPlanner.drop(s.plan, mine, "p").isEmpty())
    }

    @Test
    fun `what the guide has no more is not saved`() {
        val s = save(line, null, emptyList(), all = changed)
        assertEquals(EpgSaved.Gone, s.said[1].second)
        assertEquals(2, s.add.size)
        assertEquals(EpgSaved.Begun, save(line, null, emptyList(), at = orbit.startMs).said[0].second)
    }

    @Test
    fun `a later start is seen, and nothing is changed by it`() {
        val plan = save(line, null, emptyList()).plan
        assertNull(EpgPlanner.change(plan, ahead, now))
        val c = EpgPlanner.change(plan, changed, changedAt)!!
        assertEquals(moved, assertIs<EpgFate.Moved>(c.fate).to)
        assertEquals(10, c.overlap)
        assertEquals(bass.key, c.into?.key)
        assertEquals(25, c.wait)
        assertEquals(film2, c.later)
        assertEquals(listOf(orbit, bass), EpgPlanner.repaired(plan, c, keepMoved = false, all = changed))
        assertEquals(listOf(orbit, moved), EpgPlanner.repaired(plan, c, keepMoved = true, all = changed))
        // The guide of that channel is not there: that says nothing.
        assertNull(EpgPlanner.change(plan, ahead.filter { it.channel != "Lantern" }, changedAt))
    }

    @Test
    fun `a name alone does not say that it has moved`() {
        val plan = save(line.map { it.copy(contentId = null) }, null, emptyList()).plan
        assertIs<EpgFate.Unsure>(EpgPlanner.change(plan, changed, changedAt)!!.fate)
        assertEquals(EpgFate.Gone, EpgPlanner.change(plan, ahead - film + Evening.airing("Other", "Lantern", film.startMs, film.endMs), now)!!.fate)
    }

    @Test
    fun `the repair saves its own times and takes the old reminder with it`() {
        val first = save(line, null, listOf(byHand))
        val before = listOf(byHand).after(first)
        val s = save(listOf(orbit, moved), first.plan, before, all = changed, at = changedAt)
        val after = before.after(s)
        assertEquals(setOf(byHand.id, "p:horizon:${orbit.startMs}", "p:lantern:${moved.startMs}"), after.map { it.id }.toSet())
        assertTrue(s.plan.slots.first { it.title == orbit.title }.ours)
    }
}
