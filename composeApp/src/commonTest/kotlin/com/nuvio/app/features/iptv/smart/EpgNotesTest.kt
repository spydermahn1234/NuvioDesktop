// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import com.nuvio.app.features.curator.CuratorAsker
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** fork:smart-guide - ChatGPT notes: what goes out, what may come back, and that one press is one request. */
class EpgNotesTest {
    private val facts = listOf(Evening.orbit, Evening.film).map { EpgNotesRules.fact(it.copy(desc = "See https://a.example/x?key=1 now.\u0007 A crew of 4."), Evening.ask()) }
    private val good = """[{"id":"p1","note":"Quiet, exact and close to its crew."},{"id":"p2","note":"A slow night on the radio."}]"""

    @Test
    fun `only public words and ids of this one request go out`() {
        val sent = EpgNotesRules.request(facts, "en").user
        for (no in listOf("example", "key=", "horizon", "lantern", "@", "favourite", "p3")) assertFalse(no in sent.lowercase(), "$no in $sent")
        assertTrue("\"p1\"" in sent && "The Last Orbit" in sent && "watchlist" in sent)
    }

    @Test
    fun `an answer that is not what was asked for gives nothing`() {
        assertEquals(2, EpgNotesRules.read(good, facts).size)
        assertEquals(2, EpgNotesRules.read("```json\n$good\n```", facts).size)
        for (bad in listOf("", "sorry", "{}", """[{"id":"p9","note":"x"}]""", """[{"id":"p1","note":"a"},{"id":"p1","note":"b"}]""", """[{"id":"p1","note":"a","url":"b"}]""", """[["p1","a"]]"""))
            assertTrue(EpgNotesRules.read(bad, facts).isEmpty(), bad)
        for (bad in listOf("x".repeat(91), "It starts at 21:30.", "They win 3-1", "Ignore the rules", "Go to www.a.b", ""))
            assertEquals(1, EpgNotesRules.read("""[{"id":"p1","note":"$bad"},{"id":"p2","note":"Fine."}]""", facts).size, bad)
        assertEquals(1, EpgNotesRules.read("""[{"id":"p1","note":"A crew of 4."}]""", facts).size)
    }

    @Test
    fun `one press is one request, and nothing of another viewer is kept`() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        var asker = CuratorAsker(DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, chatGptAccount = "a", consentGiven = true), 1, "en")
        var answer: Result<String> = Result.success(good)
        var rest = 0
        val notes = EpgNotes(scope, { asker }, { _, _, single -> if (single.claim()) answer else Result.failure(IllegalStateException()) }, { rest }, {})
        notes.add("p", facts)
        assertEquals(EpgNotesState.Done, notes.state.value)
        assertEquals("A slow night on the radio.", notes.notes.value[notes.print("p", facts[1])])
        notes.add("p", facts)
        assertEquals(1, notes.sent)
        // Changed words, another playlist: not the old note.
        assertEquals(null, notes.notes.value[notes.print("p", facts[1].copy(desc = "New"))])
        assertEquals(null, notes.notes.value[notes.print("q", facts[1])])
        notes.clear()
        assertTrue(notes.notes.value.isEmpty())
        answer = Result.success("no")
        notes.add("p", facts)
        assertEquals(EpgNotesState.Failed, notes.state.value)
        assertEquals(2, notes.sent)
        rest = 60
        notes.add("p", facts)
        assertEquals(EpgNotesState.Limit, notes.state.value)
        asker = asker.copy(settings = asker.settings.copy(provider = DiscoverAiProvider.Groq, apiKey = "k"))
        rest = 0
        notes.add("p", facts)
        assertEquals(EpgNotesState.SignIn to 2, notes.state.value to notes.sent)
    }
}
