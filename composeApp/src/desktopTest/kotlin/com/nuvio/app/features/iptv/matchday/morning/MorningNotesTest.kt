// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import com.nuvio.app.features.curator.CuratorAsker
import com.nuvio.app.features.discover.DiscoverAiError
import com.nuvio.app.features.discover.DiscoverAiException
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import com.nuvio.app.features.iptv.matchday.MatchdayNotesState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** fork:morning-after - what goes out for an editorial verdict, what is let in, and that a restart asks nothing. */
class MorningNotesTest {
    private val i = Issue.issue
    private val facts = MorningNotesRules.facts(i)
    private val every = facts.indices.joinToString(",") { "\"f${it + 1}\"" }
    private fun one(text: String, ids: String = every) = """{"text":"$text","factIds":[$ids]}"""
    private fun answer(vararg s: String) = """{"sentences":[${s.joinToString(",")}]}"""
    private val good = answer(one("Marsh gave United the lead."), one("Cole won it for United."))

    @Test
    fun `only facts of the match leave`() {
        val sent = MorningNotesRules.request(i, "en").let { it.system + it.user }
        assertTrue("Northbridge Rovers" in sent && "65 words" in sent && "\"f1\"" in sent)
        for (no in listOf("demo-28", "praised", "patience", "wanted change", "left-back who", "360", "9001", "profile", "reveal")) assertFalse(no in sent, no)
    }

    @Test
    fun `a sentence without ground, or another outcome, and none of it is used`() {
        assertEquals("Marsh gave United the lead. Cole won it for United.", MorningNotesRules.read(good, i))
        for (bad in listOf(
            "", "sorry", answer(), """{"sentences":"x"}""", """{"sentences":[{"text":"Fine."}]}""", """{"sentences":[{"text":"Fine.","factIds":["f1"],"url":"x"}]}""", answer(one("Fine.", "")), answer(one("Fine.", "\"f99\"")),
            answer(one("Rovers won.")).replace("Rovers won", "United lost"), answer(one("It was a draw.")), answer(one("Ronaldo scored.")), answer(one("Cole scored 5.")), answer(one("Cole is injured.")), answer(one("The manager said \\\"wait\\\".")), answer(one("The manager said “wait”.")),
            answer(one("Marsh gave United the lead."), one("Messi scored.")), answer(*Array(14) { one("Marsh gave United the lead.") }),
        )) assertNull(MorningNotesRules.read(bad, i), bad)
    }

    private inner class Bench(val store: MorningStore) {
        var asker = CuratorAsker(DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, chatGptAccount = "a", consentGiven = true), 1, "en")
        var reply: Result<String> = Result.success(good)
        var rest = 0
        var wait: CompletableDeferred<Unit>? = null
        val notes = MorningNotes(CoroutineScope(Dispatchers.Unconfined), { asker }, { _, _, single -> if (single.claim()) { wait?.await(); reply } else Result.failure(IllegalStateException()) }, { rest }, {}, store::note)
        fun add(of: MorningIssue = i) = notes.add(of, store.state.value.reader.notes)
        val kept get() = store.state.value.reader.notes[notes.print(i)]
    }

    @Test
    fun `one press is one request, and after a restart it is there without one`() {
        val disk = PaperDisk()
        val a = Bench(MorningStore(disk).also { it.open(1) })
        assertEquals(0, a.notes.sent)
        a.add(); a.add()
        assertEquals(1, a.notes.sent); assertNotNull(a.kept)
        val b = Bench(MorningStore(disk).also { it.open(1) })
        b.add()
        assertEquals(0, b.notes.sent); assertEquals(a.kept, b.kept)
        val c = Bench(MorningStore(disk).also { it.open(2) })
        assertNull(c.kept)
        // Another score or another language has none yet.
        val put = MorningRules.take(Issue.issues, Issue.corrected, Issue.zone).last()
        assertFalse(b.notes.print(put) == b.notes.print(i))
        b.asker = b.asker.copy(language = "de"); assertNull(b.kept)
    }

    @Test
    fun `an answer that comes after the page, the profile or the sign-in has gone is not kept`() {
        for (leave in listOf<(Bench) -> Unit>({ it.notes.drop() }, { it.store.close(); it.store.open(2); it.asker = it.asker.copy(profile = 2) }, { it.asker = it.asker.copy(signIns = 1) })) {
            val a = Bench(MorningStore(PaperDisk()).also { it.open(1) })
            a.wait = CompletableDeferred()
            a.add(); assertEquals(MatchdayNotesState.Asking, a.notes.state.value)
            leave(a); a.wait!!.complete(Unit)
            a.store.open(1)
            assertEquals(emptyMap(), a.store.state.value.reader.notes)
            assertEquals(1, a.notes.sent)
        }
    }

    @Test
    fun `offline, signed out, refused and nonsense leave the words that are here`() {
        val a = Bench(MorningStore(PaperDisk()).also { it.open(1) })
        a.asker = a.asker.copy(settings = a.asker.settings.copy(chatGptAccount = null))
        assertFalse(a.notes.offered); a.add()
        assertEquals(MatchdayNotesState.SignIn to 0, a.notes.state.value to a.notes.sent)
        a.asker = a.asker.copy(settings = a.asker.settings.copy(chatGptAccount = "a"))
        a.rest = 60; a.add()
        assertEquals(MatchdayNotesState.Limit to 0, a.notes.state.value to a.notes.sent)
        a.rest = 0
        for ((n, r) in listOf(Result.failure(DiscoverAiException(DiscoverAiError.PlanLimit)), Result.failure(java.io.IOException("offline")), Result.success("{\"sentences\":[")).withIndex()) {
            a.reply = r; a.add()
            assertEquals(n + 1, a.notes.sent)
            assertEquals(if (n == 0) MatchdayNotesState.Limit else MatchdayNotesState.Failed, a.notes.state.value)
        }
        assertNull(a.kept)
        assertTrue(MorningPages(Issue.zone, Issue::clock).verdict(i, a.kept).text.startsWith("Marsh put United ahead"))
    }
}
