// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.nuvio.app.features.tonight.room

import com.nuvio.app.features.curator.CuratorAsker
import com.nuvio.app.features.discover.AiSingleRequest
import com.nuvio.app.features.discover.DiscoverAiError
import com.nuvio.app.features.discover.DiscoverAiException
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import com.nuvio.app.features.tonight.minutesTonight
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

internal class FakeDisk : RoomDisk {
    val map = HashMap<String, String>()
    var writes = 0
    override fun get(key: String): String? = map[key]
    override fun put(key: String, value: String) { map[key] = value; writes++ }
}

class RoomDeskTest {
    private val disk = FakeDisk()
    private val store = RoomStore(disk)
    private val desk = RoomDesk(store)
    private fun at(time: String, day: String = "2026-12-29") = Instant.parse("${day}T$time:00Z").toEpochMilli()
    private val wish get() = RoomWish(roomPool, 100, desk.session?.choices ?: RoomChoices(), desk.session?.rejected.orEmpty())
    private fun enter(night: String = "2026-12-29", profile: Int = 1, now: String = "19:15") = desk.enter(profile, night, at("23:00"), at(now))
    private val film = PlanTitle(PlanRef("movie", "film", "Airplane!"), 88)
    private val draft = PlanDraft(at("19:15"), at("23:00"), 45, 10, film = film, windMinutes = 50)
    private fun accept(d: PlanDraft = draft, now: String = "19:15") = desk.accept(PlanProposal(desk.plan?.rev ?: 0, d.finishMs, d.windMinutes, EveningPlanner.plan(d) as PlanResult.Ready), at(now))

    @Test
    fun allIsOffAndNothingIsWrittenUntilSomebodySaysSo() {
        enter()
        desk.deal(wish, 5)
        desk.ask(wish)
        assertEquals(RoomSwitch(), store.state.value.switch)
        assertEquals(RoomConsent(), store.state.value.consent)
        assertEquals(0, disk.writes)
    }

    @Test
    fun theSameEveningGoesOn() {
        enter()
        desk.deal(wish, 5)
        val hand = desk.session!!.hand
        desk.go(RoomPlace.Picks)
        enter(now = "20:15")
        assertEquals(hand, desk.session!!.hand)
        assertEquals(RoomPlace.Picks, desk.place)
        assertTrue(desk.back())
        assertFalse(desk.back(), "the first page leads back to the picker")
        enter(night = "2026-12-30")
        assertNull(desk.session!!.hand)
        enter(night = "2026-12-30", profile = 2)
        assertEquals(2, desk.session!!.profile)
    }

    @Test
    fun turnedDownAndUndone() {
        enter()
        desk.ask(wish)
        val first = desk.session!!.one!!
        desk.turnDown(RoomReason.TooLong, wish, 5)
        val next = desk.session!!.one
        assertTrue(next == null || next.minutesTonight()!! < first.minutesTonight()!!)
        assertTrue(first.key in desk.session!!.rejected)
        desk.undo()
        assertEquals(first, desk.session!!.one)
        assertTrue(desk.session!!.rejected.isEmpty() && desk.session!!.before == null)
        desk.deal(wish, 5)
        val hand = desk.session!!.hand!!
        desk.slot = RoomSlot.Absorbed
        desk.turnDown(null, wish, 5)
        assertEquals(listOf(hand[0], hand[2]), desk.session!!.hand!!.let { listOf(it[0], it[2]) })
        assertEquals(0, disk.writes, "a reason is never written down")
        // All are turned down in the end, and it stops.
        desk.slot = null
        repeat(80) { desk.turnDown(RoomReason.DontFancy, wish, 5) }
        assertNull(desk.session!!.one)
    }

    @Test
    fun aPlanIsKeptAndComesBackWithoutPlaying() {
        enter()
        assertEquals(PlanAnswer.Accepted, accept())
        assertEquals(1, desk.plan!!.rev)
        val kept = disk.map.getValue("room.v1.plan")
        assertTrue("Airplane!" in kept)
        val again = RoomDesk(RoomStore(disk)).also { it.enter(1, "2026-12-29", at("23:00"), at("20:00")) }
        assertEquals(desk.plan, again.plan)
        assertNull(again.playing)
        val over = RoomDesk(RoomStore(disk)).also { it.enter(1, "2026-12-30", at("23:00", "2026-12-30"), at("08:00", "2026-12-30")) }
        assertNull(over.plan)
        // A second press on the same page finds the plan it made.
        enter()
        val stale = PlanProposal(0, draft.finishMs, 50, EveningPlanner.plan(draft) as PlanResult.Ready)
        desk.accept(stale, at("19:15"))
        assertEquals(PlanAnswer.Replaced, desk.accept(stale, at("19:15")))
    }

    @Test
    fun onlyThePlayerMakesItPlay() {
        enter()
        accept()
        desk.seen("Airplane!", 0, 88 * MINUTE, running = false)
        assertNull(desk.playing, "it is only opening")
        desk.seen("Something else", 5 * MINUTE, 88 * MINUTE, running = true)
        assertNull(desk.playing)
        desk.seen("airplane!", 30 * MINUTE + 1, 88 * MINUTE, running = true)
        assertEquals("film", desk.playing)
        assertEquals(58, desk.left["film"])
        desk.seen("Airplane!", 31 * MINUTE, 88 * MINUTE, running = false)
        assertEquals("film", desk.playing, "paused is still on")
        desk.seen(null, 0, 0, false)
        assertNull(desk.playing)
        assertTrue(desk.done.isEmpty(), "left half way")
        desk.seen("Airplane!", 82 * MINUTE, 88 * MINUTE, running = true)
        desk.seen(null, 0, 0, false)
        assertEquals(setOf("film"), desk.done)
        desk.endPlan()
        assertNull(desk.plan)
        assertEquals("", disk.map["room.v1.plan"])
    }

    @Test
    fun forTwoNothingIsWritten() {
        enter()
        desk.go(RoomPlace.Together)
        desk.go(RoomPlace.Person)
        desk.agree(RoomPerson("Nick", listOf("Horror")), wish)
        assertTrue(desk.session!!.people.isEmpty() && desk.session!!.joint == null, "one is not two")
        assertEquals(1, desk.person)
        desk.agree(RoomPerson(null, listOf("Comedy"), avoid = "Horror"), wish)
        assertEquals(listOf(RoomPlace.Tonight, RoomPlace.Joint), desk.stack)
        val three = desk.session!!.joint!!
        assertEquals(3, three.map { it.second.key }.distinct().size)
        assertTrue(three.none { "Horror" in it.second.genres })
        assertEquals(RoomPerson(), desk.people[0], "what was filled in is gone")
        desk.joint(wish, three.map { it.second.key }.toSet())
        assertTrue(desk.session!!.joint!!.none { it.second.key in three.map { t -> t.second.key } })
        accept()
        assertNull(disk.map["room.v1.plan"]?.takeIf { it.isNotEmpty() })
        desk.part()
        assertTrue(desk.session!!.people.isEmpty())
        assertEquals("", disk.map.values.joinToString(""))
    }

    @Test
    fun aFilmIsCountedOnceItPlaysAndOnlyWhereThatIsAllowed() {
        val short = roomFilm("s", 88)
        fun play(night: String) {
            desk.enter(1, night, at("23:00", night), at("19:15", night))
            desk.use(RoomChoices(workTomorrow = true))
            desk.chose(short)
            desk.seen(short.name, 10_000, 88 * MINUTE, true)
            desk.seen(short.name, 2 * MINUTE, 88 * MINUTE, true)
            desk.seen(short.name, 3 * MINUTE, 88 * MINUTE, true)
        }
        play("2026-12-01")
        assertTrue(store.state.value.evidence.nights.isEmpty())
        store.consent { it.copy(history = true, learn = true) }
        play("2026-12-02")
        assertEquals(listOf(RoomNight("2026-12-02", 88, true)), store.state.value.evidence.nights)
        // A trailer has the film's name too, and Tuesday says nothing about work.
        desk.enter(1, "2026-12-03", at("23:00", "2026-12-03"), at("19:15", "2026-12-03"))
        desk.chose(short)
        desk.seen(short.name, 2 * MINUTE, 88 * MINUTE, true)
        desk.use(RoomChoices(workTomorrow = false))
        desk.chose(short)
        desk.seen(short.name, 90_000, 2 * MINUTE, true)
        assertEquals(1, store.state.value.evidence.nights.size)
        assertFalse(short.name in disk.map.values.joinToString(), "no title is kept")
        store.consent { it.copy(learn = false) }
        assertTrue(store.state.value.evidence.nights.isEmpty())
    }

    @Test
    fun fourOfFiveNights() {
        fun kept(vararg minutes: Int, work: Boolean = true) = RoomKept(consent = RoomConsent(history = true, learn = true), evidence = RoomEvidence(minutes.mapIndexed { i, m -> RoomNight("2026-12-${10 + i}", m, work) }))
        val four = kept(90, 88, 95, 130, 99)
        assertEquals(RoomInsight(4, 5), RoomInsights.pattern(four, "2026-12-29"))
        assertNull(RoomInsights.pattern(kept(90, 88, 95, 130, 140), "2026-12-29"))
        assertNull(RoomInsights.pattern(kept(90, 88, 95, 91), "2026-12-29"))
        assertNull(RoomInsights.pattern(kept(90, 88, 95, 91, 90, work = false), "2026-12-29"))
        assertNull(RoomInsights.pattern(four.copy(consent = RoomConsent(history = true)), "2026-12-29"))
        assertNull(RoomInsights.pattern(four, "2027-02-01"), "too long ago")
        assertNull(RoomInsights.pattern(four.copy(evidence = four.evidence.copy(dismissed = "2026-12-28")), "2026-12-29"))
        assertNotNull(RoomInsights.pattern(four.copy(evidence = four.evidence.copy(dismissed = "2026-11-20")), "2026-12-29"))
        var one = RoomEvidence()
        repeat(5) { one = RoomInsights.count(one, "2026-12-20", 90, true) }
        assertEquals(1, one.nights.size)
        assertEquals(RoomEvidence(), RoomInsights.count(RoomEvidence(), "2026-12-20", 90, null))
    }

    @Test
    fun clearingLeavesTheRestAndAnotherProfileFindsNothing() {
        disk.map["bed"] = "1380"
        disk.map["reshuffleNight"] = "2026-12-29"
        store.switch { it.copy(on = true) }
        store.prefs { it.copy(shortFilms = true) }
        enter()
        accept()
        store.clear()
        assertEquals(RoomPrefs(), store.state.value.prefs)
        assertNull(store.state.value.plan)
        assertTrue(store.state.value.switch.on)
        assertEquals("1380" to "2026-12-29", disk.map["bed"] to disk.map["reshuffleNight"])
        desk.leaveProfile()
        store.forgetProfile()
        assertNull(desk.session)
        assertNull(desk.plan)
        assertEquals(RoomKept(), store.state.value)
    }

    @Test
    fun aBrokenFileIsAFreshStart() {
        disk.map["room.v1.plan"] = "{\"rev\":"
        disk.map["room.v1.consent"] = "[]"
        store.load()
        assertNull(store.state.value.plan)
        assertEquals(RoomConsent(), store.state.value.consent)
    }

    // ---- When somebody is free (context.json of the handoff). ----

    @Test
    fun aContextIsBelievedOnlyWhole() {
        val good = """{"schemaVersion":1,"fixtureOnly":true,"profileKey":"local-test-a","zone":"Europe/London","issuedAt":"2026-12-29T18:55:00Z","expiresAt":"2026-12-29T23:00:00Z","availableFrom":"2026-12-29T19:00:00Z","finishBy":"2026-12-29T23:00:00Z","workTomorrow":true,"blocked":[]}"""
        fun read(text: String, profile: String = "local-test-a", now: String = "19:15", allowed: Boolean = true) = RoomContextRules.read(text, profile, "Europe/London", at(now), allowed)
        assertEquals(true, assertNotNull(read(good)).workTomorrow)
        assertNull(read(good, allowed = false))
        assertNull(read(good, profile = "local-test-b"))
        assertNull(read(good, now = "23:00"), "it has run out")
        assertNull(read(good, now = "18:00"), "it comes from the future")
        for ((a, b) in listOf("\"schemaVersion\":1" to "\"schemaVersion\":2", "Europe/London" to "Europe/Paris", "\"finishBy\":\"2026-12-29T23" to "\"finishBy\":\"2026-12-29T18", "\"expiresAt\":\"2026-12-29" to "\"expiresAt\":\"2027-12-29", "\"blocked\":[]" to "\"blocked\":[{\"start\":\"2026-12-29T21:00:00Z\",\"end\":\"2026-12-29T20:00:00Z\"}]"))
            assertNull(read(good.replace(a, b)), b)
        assertNull(read("work tomorrow, free from seven"))
    }

    // ---- Notes. ----

    private val moon = RoomFact("movie:moon", "Moon", "Sci-fi", 2009, "A worker faces a mystery at a lunar outpost.")

    @Test
    fun aNoteIsReadOnlyWhenItIsOne() {
        fun read(raw: String) = RoomNotesRules.read(raw, listOf(moon))
        val note = "A quiet lunar outpost makes an intimate setting for a mystery."
        assertEquals(mapOf("movie:moon" to note), read("""{"version":1,"items":[{"key":"k1","note":"$note"}]}"""))
        val bad = listOf(
            """{"version":1,"items":[{"key":"k9","note":"Unknown title"}]}""", """{"version":2,"items":[{"key":"k1","note":"$note"}]}""", """{"version":1,"items":[{"key":"k1","note":"See https://x.y"}]}""",
            """{"version":1,"items":[{"key":"k1","note":"${"a".repeat(141)}"}]}""", """{"version":1,"items":[{"key":"k1","note":"a\u0007b"}]}""", """{"version":1,"items":[{"key":"k1","note":"$note","play":"now"}]}""",
            """{"version":1,"items":[{"key":"k1","note":"$note"},{"key":"k1","note":"Twice"}]}""", """{"version":1,"play":"k1","items":[{"key":"k1","note":"$note"}]}""", """{"version":1,"items":[{"key":"k1","note":"Press OK now"}]}""",
            "no", "[]", """{"version":1,"items":[{"key":"k1","note":"$note"}],"items2":"${"x".repeat(5000)}"}""",
        )
        for (b in bad) assertTrue(read(b).isEmpty(), b.take(80))
    }

    private class Bench(val scope: TestScope, val store: RoomStore) {
        var requests = 0
        var answer: Result<String> = Result.success("""{"version":1,"items":[{"key":"k1","note":"Quiet and strange."}]}""")
        var waits: CompletableDeferred<Unit>? = null
        var asker = CuratorAsker(DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, chatGptAccount = "a", consentGiven = true), 1, "en")
        var prompt = ""
        val notes = RoomNotes(scope, store, { asker }, { _, p, single: AiSingleRequest ->
            if (!single.claim()) Result.failure(DiscoverAiException(DiscoverAiError.Timeout)) else {
                requests++
                prompt = p.user
                waits?.await()
                answer
            }
        }, { 0 }, {}, { 1_000_000L })
    }

    private fun bench(test: Bench.() -> Unit) = runTest { Bench(this, store.also { it.load() }).test() }

    @Test
    fun oneConfirmationIsOneRequest() = bench {
        notes.add(listOf(moon))
        scope.advanceUntilIdle()
        assertEquals(NotesState.Off to 0, notes.state.value to requests)
        store.consent { it.copy(notes = true) }
        waits = CompletableDeferred()
        repeat(4) { notes.add(listOf(moon)) }
        scope.advanceUntilIdle()
        assertEquals(1, requests)
        assertEquals(1, store.state.value.notes.attempts.size)
        waits!!.complete(Unit)
        scope.advanceUntilIdle()
        assertEquals("Quiet and strange.", notes.note(store.state.value, moon))
        notes.add(listOf(moon))
        scope.advanceUntilIdle()
        assertEquals(1, requests, "it is kept")
        assertNull(notes.note(store.state.value, moon.copy(premise = "Another one")), "it was about other words")
        assertEquals(1, notes.sent)
        assertFalse(listOf("19:", "Nick", "mood", "minutes").any { it in prompt }, prompt)
    }

    @Test
    fun whatGoesWrongCostsOneRequestAndNoPicks() = bench {
        store.consent { it.copy(notes = true) }
        answer = Result.failure(DiscoverAiException(DiscoverAiError.PlanLimit))
        notes.add(listOf(moon))
        scope.advanceUntilIdle()
        assertEquals(NotesState.Limit to 1, notes.state.value to requests)
        answer = Result.success("Sorry")
        notes.add(listOf(moon))
        scope.advanceUntilIdle()
        assertEquals(NotesState.Failed to 2, notes.state.value to requests)
        // Turned off, or another profile, while the answer is on its way.
        answer = Result.success("""{"version":1,"items":[{"key":"k1","note":"Late."}]}""")
        waits = CompletableDeferred()
        notes.add(listOf(moon))
        scope.advanceUntilIdle()
        store.consent { it.copy(notes = false) }
        notes.drop()
        waits!!.complete(Unit)
        scope.advanceUntilIdle()
        assertTrue(store.state.value.notes.notes.isEmpty())
        // Never with a key in place of the plan.
        store.consent { it.copy(notes = true) }
        asker = asker.copy(settings = asker.settings.copy(provider = DiscoverAiProvider.Groq, apiKey = "k"))
        notes.add(listOf(moon))
        scope.advanceUntilIdle()
        assertEquals(NotesState.SignIn to 3, notes.state.value to requests)
    }

    @Test
    fun choosingAndPlanningAsksNobody() = bench {
        store.consent { it.copy(notes = true) }
        enter()
        repeat(100) { i ->
            desk.use(RoomChoices(intent = RoomIntent.entries[i % 8]))
            desk.deal(wish, 5)
            desk.ask(wish)
            desk.slot = null
            desk.turnDown(RoomReason.entries[i % 7], wish, 5)
            desk.endPlan()
            accept()
            EveningPlanner.replan(desk.plan!!, at("20:35"), i % 60)
        }
        scope.advanceUntilIdle()
        assertEquals(0 to 0, requests to notes.sent)
    }
}
