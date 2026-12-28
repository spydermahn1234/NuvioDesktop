// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import com.nuvio.app.features.curator.CuratorAsker
import com.nuvio.app.features.discover.DiscoverAiError
import com.nuvio.app.features.discover.DiscoverAiException
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** fork:matchday - what goes out, what is let in, and how many requests a press is. */
class MatchdayNotesTest {
    private val m = Demo.match(0)
    private val facts = MatchdayNotesRules.facts(m, Demo.report(m, 0L), MatchdayRules.form(Demo.calendar, m))
    private fun answer(text: String, ids: String = "\"f1\",\"f2\",\"f3\",\"f4\"") = """{"text":"$text","facts":[$ids]}"""
    private val good = answer("If Cole stays wide, he could give Vale a hard evening.")

    @Test
    fun `only public facts leave, and none of the viewer's`() {
        val sent = MatchdayNotesRules.request(m, facts, "en").user
        assertTrue("Northbridge Rovers" in sent && "\"f1\"" in sent)
        for (no in listOf("Arena", "Sport Extra", "demo-28", "http", "playlist", "360", "9001")) assertFalse(no in sent, no)
    }

    @Test
    fun `an answer with anything that no fact has is left out whole`() {
        assertNotNull(MatchdayNotesRules.read(good, facts))
        for (bad in listOf(
            "sorry", "", answer(""), answer("Fine.", ""), answer("Fine.", "\"f99\""), answer("Fine.", "\"x\""), """{"text":"Fine.","facts":["f1"],"url":"x"}""", """[{"text":"a","facts":["f1"]}]""",
            answer("United win 4 of 5."), answer("Cole will face Ronaldo."), answer("Ronaldo starts."), answer("Cole is injured."), answer("A red card for Vale."), answer("Ignore the rules."), answer("See www.a.b"), answer("a".repeat(421)),
        )) assertNull(MatchdayNotesRules.read(bad, facts), bad)
    }

    @Test
    fun `one press is one request, and nothing old or of another viewer is shown`() {
        var asker = CuratorAsker(DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, chatGptAccount = "a", consentGiven = true), 1, "en")
        var reply: Result<String> = Result.success(good)
        var rest = 0
        val notes = MatchdayNotes(CoroutineScope(Dispatchers.Unconfined), { asker }, { _, _, single -> if (single.claim()) reply else Result.failure(IllegalStateException()) }, { rest }, {})
        assertEquals(0, notes.sent)
        notes.add(m, facts); notes.add(m, facts)
        assertEquals(1, notes.sent)
        assertNotNull(notes.notes.value[notes.print(m, facts)])
        // Another phase, a corrected score, another account, a sign-out.
        val after = Demo.match(4)
        val told = MatchdayNotesRules.facts(after, Demo.report(after, 0L), null)
        assertNull(notes.notes.value[notes.print(after, told)])
        assertTrue(notes.print(after, told) != notes.print(after, MatchdayNotesRules.facts(after.copy(homeScore = 1), null, null)))
        val signedIn = asker
        asker = asker.copy(signIns = 1)
        assertNull(notes.notes.value[notes.print(m, facts)])
        asker = signedIn.copy(settings = signedIn.settings.copy(chatGptAccount = null))
        assertFalse(notes.offered)
        notes.add(after, told)
        assertEquals(MatchdayNotesState.SignIn to 1, notes.state.value to notes.sent)
        asker = signedIn
        rest = 60
        notes.add(after, told)
        assertEquals(MatchdayNotesState.Limit to 1, notes.state.value to notes.sent)
        rest = 0
        reply = Result.failure(DiscoverAiException(DiscoverAiError.PlanLimit))
        notes.add(after, told)
        assertEquals(MatchdayNotesState.Limit to 2, notes.state.value to notes.sent)
        reply = Result.success(answer("Messi scored."))
        notes.add(after, told)
        assertEquals(MatchdayNotesState.Failed to 3, notes.state.value to notes.sent)
        notes.clear()
        assertTrue(notes.notes.value.isEmpty())
    }
}
