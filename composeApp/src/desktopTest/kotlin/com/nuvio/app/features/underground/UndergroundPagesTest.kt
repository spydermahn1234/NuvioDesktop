// FORK (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.discover.AiSingleRequest
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.jsonObject
import org.jetbrains.skia.EncodedImageFormat

/** fork:underground - the pages driven with keys, with made-up titles; nothing is looked up and no model is asked. Screens go to build/test-screenshots (underground_*.png). */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class UndergroundPagesTest {
    private val art: List<String> = System.getProperty("nuvio.test.art")?.let { dir -> File(dir).listFiles { f -> f.name.startsWith("c-") }?.map { "file://${it.path}" }?.sorted() }.orEmpty()
    private fun picture(i: Int) = art.getOrNull(i % maxOf(art.size, 1))
    private val names = listOf("The Ferry", "Harbour Town", "Ring Road", "Cold Signal", "Night Shift", "The Keeper", "Low Water", "Glass Street", "The Long Crossing at Midnight", "Sky Over Tromso", "Paper Moon Rising", "The Quiet Floor",
        "The Invitation List", "Echo Park", "The One Upstairs", "Triangle Sea", "Northbound", "Salt", "Winter Post", "The Last Reel", "Undertow")
    private val genres = listOf("Science fiction", "Mystery", "Drama", "Horror")
    private val films = (0..20).map { i -> UgCandidate(UgRef(UgKind.Film, "tmdb:f%02d".format(i), names[i], "${1994 + i}", art = picture(i), genres = listOf(genres[i % 4], genres[(i + 1) % 4])), 1050.0 - 50 * i, 6.0 + i % 3, 1050 - 50 * i, "en", tags = setOf(genres[i % 4], genres[(i + 1) % 4])) }
    private val bands = listOf("Portishead", "Archive", "Bowery Electric", "Seefeel", "Lamb", "Labradford", "Hooverphonic")

    private inner class Source : UgSource {
        var looked = 0
        var answers = true
        var hold: CompletableDeferred<Unit>? = null
        var warnings: String? = "Contains strong threat and language"
        override suspend fun pool(type: UgType, seed: UgRef?, country: String?): UgPool? {
            looked++
            hold?.await()
            if (!answers) return null
            val key = UgLiveSource.key(type, seed, country)
            if (type == UgType.Music) {
                val from = seed ?: musicSeed()
                // Too few to measure with, as in the handoff: the source's own order, and no depth.
                return UgRanker.pool(key, "artists", bands.mapIndexed { i, n -> UgCandidate(UgRef(UgKind.Artist, "deezer:$i", n, art = picture(i + 3)), near = mapOf(from.key to 1.0 - i * 0.1)) }, 1, from)
            }
            return UgRanker.pool(key, "films by votes on TMDB", films, 1, seed)
        }
        override suspend fun musicSeed() = UgRef(UgKind.Artist, "deezer:0", "Portishead", art = picture(3))
        override suspend fun facts(ref: UgRef) = UgFacts(89, "15", "A story", null)
        override suspend fun albums(artist: UgRef) = listOf(UgAlbum("alb-${artist.name}", "Beat", "1996", "Album"), UgAlbum("alb2-${artist.name}", "Lushlife", "2000", "Album"))
        override suspend fun search(type: UgType, text: String) = films.map { it.ref }.filter { it.name.contains(text, ignoreCase = true) }
        override suspend fun warnings(ref: UgRef) = warnings
    }

    private class Host : UgHost {
        val done = ArrayList<String>()
        var able = true
        override fun playWord(ref: UgRef) = "Play"
        override fun play(ref: UgRef) { done += "play ${ref.name}" }
        override fun offersPremiere(ref: UgRef) = ref.kind == UgKind.Film
        override fun premiere(ref: UgRef) { done += "premiere ${ref.name}" }
        override fun details(ref: UgRef) { done += "details ${ref.name}" }
        override fun playAlbum(album: UgAlbum) { done += "album ${album.id}" }
        override fun openArtist(ref: UgRef) { done += "artist ${ref.name}" }
        override fun find(name: String) { done += "find $name" }
        override val canPlay get() = able
        override fun started(ref: UgRef) = false
        override fun library(type: UgType) = if (type == UgType.Music) emptyList() else listOf(UgRef(UgKind.Film, "tmdb:lib", "From The Library"))
        override fun say(text: String) { done += "say $text" }
    }

    private class Turns : CoroutineDispatcher() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queue.add(block) }
        fun drain() { while (true) (queue.poll() ?: return).run() }
    }

    /** The disk of one test: a second [Desk] on it is the same Nuvio after a start. */
    private inner class Desk(val disk: ConcurrentHashMap<String, String> = ConcurrentHashMap(), val profile: Int = 1) {
        val source = Source()
        val host = Host()
        var now = 1_000L
        var settings = DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, chatGptAccount = "a", consentGiven = true)
        var asks = 0
        var claimed = 0
        var answer: suspend () -> Result<String> = { Result.failure(IllegalStateException("none")) }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val store = UndergroundStore(profile, { disk["$profile/$it"] }, { k, v -> disk["$profile/$k"] = v })
        val notes = UndergroundNotes(scope, store, { UgAsker(settings, profile, "en") }, { 0 }, { _, _, single: AiSingleRequest -> asks++; if (single.claim()) { claimed++; answer() } else Result.failure(IllegalStateException("not wanted")) }, { now })
        val c = UndergroundController(store, source, notes, host, scope, Dispatchers.Unconfined, { now++ }, Random(3))

        fun keys(vararg k: UgKey) = k.forEach { c.key(it) }
        fun does(label: String) {
            val v = c.view()
            val at = v.actions.indexOfFirst { it.label == label }
            assertTrue(at >= 0, "no \"$label\" in ${v.actions.map { it.label }}")
            c.tapAction(at)
        }
        fun menu(label: String) {
            c.key(UgKey.Menu)
            val at = c.view().rows.indexOfFirst { it.title == label }
            assertTrue(at >= 0, "no \"$label\" in the menu ${c.view().rows.map { it.title }}")
            repeat(at) { c.key(UgKey.Down) }
            c.key(UgKey.Ok)
        }
        val title: String? get() = c.view().let { it.rows.getOrNull(it.row)?.title ?: it.title }
    }

    @AfterTest
    fun theReaderOfTheApp() { UndergroundCurator.reader = com.nuvio.app.features.curator.CuratorReader }

    @Test
    fun theFilmRoute() {
        val d = Desk()
        d.does("Set depth")
        assertEquals(65, d.c.view().depth)
        d.keys(UgKey.Right, UgKey.Right)
        assertEquals(75, d.c.view().depth)
        d.keys(UgKey.Back)
        assertEquals(65, d.c.settings.depth, "Back keeps nothing")
        d.does("Set depth")
        d.keys(UgKey.Right, UgKey.Right, UgKey.Ok)
        assertEquals(75, d.c.settings.depth)
        assertEquals(UgPlace.Results, d.c.view().place)
        assertEquals(names[15], d.title, "the first at 75 is f15")
        d.keys(UgKey.Down, UgKey.Down)
        val at = d.title
        d.does("Save")
        d.does("Why this?")
        assertEquals(at, d.c.view().title)
        d.keys(UgKey.Back)
        assertEquals(at, d.title, "the same title is in focus")
        assertEquals("Why this?", d.c.view().let { it.actions[it.action].label })
        d.does("Play")
        assertEquals("play $at", d.host.done.last())
        d.does("Why this?")
        d.does("Premiere")
        assertEquals("premiere $at", d.host.done.last())
        val again = Desk(d.disk)
        assertEquals(75, again.c.settings.depth)
        assertEquals(listOf(at), again.c.picks.map { it.ref.name })
        assertEquals(1, d.source.looked)
        assertEquals(0, d.asks)
    }

    @Test
    fun theMusicRoute() {
        val d = Desk()
        d.does("Explore")
        d.does("Music")
        assertEquals("Archive", d.title, "the seed itself is not in its own list")
        assertEquals("depth data unavailable", d.c.view().over[1])
        d.keys(UgKey.Down)
        assertEquals("Bowery Electric", d.title)
        d.does("Go deeper")
        val stops = { d.c.journey!!.path().map { it.ref.name to it.target } }
        assertEquals(listOf("Portishead" to 55, "Bowery Electric" to 65), stops())
        val shown = assertNotNull(d.title)
        d.does("Another pick")
        assertNotEquals(shown, d.title)
        assertEquals(2, d.c.journey!!.nodes.size, "to look at one is not to go there")
        while (d.title != "Seefeel") d.does("Another pick")
        d.does("Follow")
        assertEquals(listOf("Portishead" to 55, "Bowery Electric" to 65, "Seefeel" to 75), stops())
        // Back to Bowery Electric and the other way from there.
        d.does("My journey")
        assertEquals("Seefeel", d.title)
        d.keys(UgKey.Up)
        d.does("Branch here")
        while (d.title != "Labradford") d.does("Another pick")
        d.does("Follow")
        assertEquals("Labradford", stops().last().first)
        assertEquals(4, d.c.journey!!.nodes.size)
        d.does("My journey")
        d.does("Save journey")
        assertEquals(listOf("Another route from Bowery Electric", "Seefeel"), d.c.view().facts)
        d.menu("Go over to Seefeel")
        assertEquals("Seefeel", stops().last().first)

        val after = Desk(d.disk)
        after.does("The Vault")
        assertEquals("From Portishead", after.title)
        assertEquals("Continue from Seefeel", after.c.view().rows[0].facts[1])
        after.does("Continue")
        assertEquals("Seefeel", after.title)
        assertEquals(listOf("Portishead", "Bowery Electric", "Seefeel"), after.c.view().rows.map { it.title })
        after.does("Create issue")
        assertEquals(listOf("Portishead", "Bowery Electric", "Seefeel"), after.c.issue!!.stops.map { it.ref.name }, "only the way that is on the screen")
        assertTrue(Desk(d.disk, profile = 2).c.journeys.isEmpty())
    }

    @Test
    fun musicPlaysOnlyWhatIsKnown() {
        val d = Desk()
        d.does("Explore")
        d.does("Music")
        d.does("Open artist")
        assertEquals("artist Archive", d.host.done.last())
        d.c.look(d.c.view().ref)
        d.does("Play album")
        assertEquals("album alb-Archive", d.host.done.last())
        d.menu("Show the albums")
        assertEquals("Beat", d.title)
        d.does("Save")
        assertEquals(UgKind.Album, d.c.picks.single().ref.kind)
    }

    @Test
    fun theControlsAreADraft() {
        val d = Desk()
        d.does("Explore")
        d.does("Films")
        d.menu("Discovery controls")
        assertEquals("21 matches in all", d.c.view().small)
        assertEquals(listOf("65%", "75%", "40%", "Worldwide", "Off", "Exclude"), d.c.view().rows.map { it.value })
        repeat(4) { d.keys(UgKey.Down) }
        repeat(7) { d.keys(UgKey.Right) }
        assertEquals("7 out of 10", d.c.view().rows[4].value)
        assertEquals("14 matches in all", d.c.view().small)
        d.does("More filters")
        d.keys(UgKey.Down, UgKey.Down, UgKey.Right)
        d.keys(UgKey.Back)
        d.keys(UgKey.Back)
        assertEquals(UgSettings(), d.c.settings)
        d.menu("Discovery controls")
        repeat(4) { d.keys(UgKey.Down) }
        repeat(9) { d.keys(UgKey.Right) }
        d.does("Apply")
        assertEquals("Nothing fits these filters", d.c.view().note)
        assertEquals(listOf("Edit filters", "Change seed"), d.c.view().actions.map { it.label })
        assertEquals(9, Desk(d.disk).c.settings.minRating)
        // Numbers are exact.
        d.keys(UgKey.Back)
        d.does("Set depth")
        assertTrue(d.c.type('8') && d.c.type('3'))
        assertEquals(83, d.c.view().depth)
        d.does("Fine-tune")
        assertEquals("83%", d.c.view().rows[0].value)
        d.keys(UgKey.Right, UgKey.Back)
        assertEquals(83, d.c.view().depth, "Back from the controls gives the draft of before")
    }

    @Test
    fun turnedDownAndTakenBack() {
        val d = Desk()
        d.does("Explore")
        d.does("Films")
        val was = d.title
        d.does("Why this?")
        d.does("Not for me")
        d.keys(UgKey.Back)
        assertNotEquals(was, d.title)
        assertEquals(1, Desk(d.disk).store.rejected.size)
        assertTrue(Desk(d.disk, 2).store.rejected.isEmpty())
        d.keys(UgKey.Back)
        val e = Desk(d.disk)
        e.does("Explore"); e.does("Films")
        e.does("Why this?")
        e.does("Not for me")
        e.does("Undo")
        assertEquals(1, e.store.rejected.size)
        assertTrue(e.host.done.isEmpty(), "nothing is marked as watched and nothing plays")
    }

    @Test
    fun theVaultGivesBack() {
        val d = Desk()
        d.does("Explore"); d.does("Films"); d.does("Go deeper"); d.does("My journey"); d.does("Save journey")
        repeat(3) { d.keys(UgKey.Back) }
        d.does("The Vault")
        d.does("Remove")
        assertEquals("No saved journeys yet", d.c.view().note)
        d.does("Undo")
        assertEquals(1, d.c.view().rows.size)
        d.does("History")
        assertTrue(d.c.view().rows.isNotEmpty())
        d.does("Clear history")
        assertTrue(d.c.history.isNotEmpty(), "it asks first")
        d.does("Sure? Press OK again")
        assertTrue(d.c.history.isEmpty())
        assertEquals(1, d.c.journeys.count { it.saved }, "a saved journey stays")
    }

    @Test
    fun aSurpriseIsNamedBeforeItStarts() {
        val d = Desk()
        d.does("Surprise me")
        val a = assertNotNull(d.c.attempt)
        fun told() = d.c.view().let { v -> listOfNotNull(v.title, v.body, v.small, v.ref?.name, v.ref?.art) + v.facts + v.over + v.rows.map { it.title } + v.actions.map { it.label } }
        assertFalse(told().any { a.ref.name in it }, "the name is on the page: ${told()}")
        assertNull(d.c.view().ref)
        d.keys(UgKey.Hold)
        d.keys(UgKey.Menu)
        assertTrue(d.host.done.isEmpty())
        assertEquals(listOf("Reveal title", "Try another"), d.c.view().actions.map { it.label })
        d.does("Try another")
        val b = assertNotNull(d.c.attempt)
        assertNotEquals(a.ref, b.ref)
        a.reveal()
        assertFalse(a.claim(a.ref), "the one before is over")
        d.does("Reveal title")
        assertEquals(b.ref.name, d.c.view().title)
        d.keys(UgKey.Ok, UgKey.Ok, UgKey.Ok)
        assertEquals(listOf("premiere ${b.ref.name}"), d.host.done, "it starts once")
        // Left before it began: nothing starts.
        val e = Desk()
        e.does("Surprise me")
        val left = assertNotNull(e.c.attempt)
        e.does("Reveal title")
        e.keys(UgKey.Back)
        assertFalse(left.claim(left.ref))
        assertTrue(e.host.done.isEmpty())
        // Without the official words, or without anything to play it with, no film is offered.
        val f = Desk().apply { source.warnings = null; does("Surprise me") }
        assertNull(f.c.attempt)
        assertNull(Desk().apply { host.able = false; does("Surprise me") }.c.attempt)
    }

    @Test
    fun theIssue() {
        class Reader(override val minimum: Int) : UgReader {
            var got: UgDraft? = null
            override val maximum = 8
            override fun takes(kind: UgKind) = kind != UgKind.Artist
            override val asksItself = true
            override fun open(draft: UgDraft): Boolean { got = draft; return true }
        }
        // First as if there were no Curator.
        UndergroundCurator.reader = null
        val d = Desk()
        d.does("Explore"); d.does("Music"); d.does("Go deeper"); d.does("Follow"); d.does("My journey"); d.does("Create issue")
        assertEquals("The Curator is needed to publish this issue", d.c.view().small)
        d.does("Save draft")
        assertEquals(1, Desk(d.disk).store.drafts.size)
        d.does("Create issue")
        d.does("Edit picks")
        d.keys(UgKey.Down, UgKey.Down)
        val moved = d.title
        d.does("Up")
        assertEquals(moved, d.title, "the focus goes with it")
        assertEquals(moved, d.c.issue!!.stops[0].ref.name)
        d.does("Remove")
        assertEquals(2, d.c.issue!!.stops.size)
        d.keys(UgKey.Back)
        assertEquals(3, d.c.issue!!.stops.size, "Back takes the changes away")
        val reader = Reader(4)
        UndergroundCurator.reader = reader
        assertEquals("Add pick", d.c.view().actions[0].label)
        UndergroundCurator.reader = Reader(3).also { r ->
            assertTrue(UgIssueRules.problem(d.c.issue!!, r)!!.startsWith("Choose a record"))
        }
        d.does("Edit picks")
        repeat(3) { d.keys(UgKey.Down); d.does("Next record") }
        d.c.type('!')
        d.does("Done")
        assertEquals("From Portishead!", d.c.view().title)
        d.does("Continue to The Curator")
        assertEquals(3, (UndergroundCurator.reader as Reader).got?.stops?.size)
        assertNull(d.c.issue)
        assertEquals(0, d.asks)
    }

    @Test
    fun goDeeperFromATitlesOwnPage() {
        val d = Desk()
        d.c.startFrom(films[4].ref)
        assertEquals(UgPlace.Deeper, d.c.view().place)
        assertEquals("From ${names[4]}", d.c.view().over[0])
        assertEquals(1, d.c.journey!!.nodes.size)
        d.does("Follow")
        val depths = d.c.journey!!.path().map { it.depth ?: 20.0 }
        assertEquals(depths.sorted(), depths, "each is less known than the last")
        repeat(20) { if (d.c.view().actions[0].label == "Follow") d.does("Follow") }
        assertEquals("Nothing deeper in this group", d.c.view().note)
        assertEquals(listOf("Branch here", "Change filters", "My journey"), d.c.view().actions.map { it.label })
        assertEquals(100, d.c.journey!!.path().last().target)
        val way = d.c.journey!!.path().map { it.depth ?: 0.0 }
        assertEquals(way.sorted().distinct(), way)
    }

    @Test
    fun lateAnswersChangeNothing() {
        val d = Desk()
        val first = CompletableDeferred<Unit>()
        d.source.hold = first
        d.does("Explore"); d.does("Films")
        assertEquals("Looking", d.c.view().note)
        d.source.hold = null
        d.menu("Music")
        assertEquals("Archive", d.title)
        d.keys(UgKey.Down)
        first.complete(Unit)
        assertEquals("Bowery Electric", d.title)
        assertEquals(UgType.Music, d.c.type)
        d.source.answers = false
        d.menu("Series")
        assertEquals("TMDB did not answer", d.c.view().note)
        d.source.answers = true
        d.does("Try again")
        assertNull(d.c.view().note)
    }

    // ---- What ChatGPT is asked. ----

    @Test
    fun nothingIsAskedByItself() {
        val d = Desk()
        d.does("Explore"); d.does("Films")
        val looked = d.source.looked
        repeat(100) { d.menu("Set depth"); d.keys(if (it % 2 == 0) UgKey.Right else UgKey.Left); d.keys(UgKey.Ok) }
        d.does("Why this?"); d.keys(UgKey.Back); d.does("Go deeper"); d.does("Follow"); d.keys(UgKey.Back)
        assertEquals(0, d.asks)
        assertEquals(looked, d.source.looked, "a new depth looks nothing up")
    }

    private fun good(n: Int) = """{"version":1,"items":[${(1..n).joinToString(",") { """{"key":"k$it","reason":"Note number $it.","caveat":"Slow."}""" }}]}"""

    @Test
    fun oneYesIsOneRequest() {
        val d = Desk()
        val gate = CompletableDeferred<Result<String>>()
        d.answer = { gate.await() }
        d.does("Explore"); d.does("Films")
        d.menu("Add editorial notes")
        d.does("Cancel")
        assertEquals(0, d.asks)
        repeat(3) { d.menu("Add editorial notes"); d.does("Ask once") }
        assertEquals(1, d.claimed, "three presses at once are one request")
        val before = d.title
        gate.complete(Result.success(good(6)))
        assertEquals(before, d.title)
        d.does("Why this?")
        assertEquals("Note number 1.", d.c.view().body)
        assertEquals("Slow.", d.c.view().facts[1])
        d.keys(UgKey.Back)
        d.menu("Add editorial notes"); d.does("Ask once")
        assertEquals(1, d.claimed, "what is known is not asked for again")
        val after = Desk(d.disk)
        after.does("Explore"); after.does("Films"); after.does("Why this?")
        assertEquals("Note number 1.", after.c.view().body)
        assertEquals(0, after.asks)
    }

    @Test
    fun aBadAnswerLeavesTheLocalReason() {
        for (bad in listOf("not json", fixture("notes").getValue("invalidResponse").toString(), good(6) + " ".repeat(9000), """{"version":2,"items":[]}""")) {
            val d = Desk()
            d.answer = { Result.success(bad) }
            d.does("Explore"); d.does("Films")
            d.menu("Add editorial notes"); d.does("Ask once")
            d.menu("Add editorial notes"); d.does("Ask once")
            assertEquals(1, d.claimed, "it was asked for again after: ${bad.take(20)}")
            d.does("Why this?")
            assertTrue("have more votes" in d.c.view().body!!)
            val after = Desk(d.disk)
            after.does("Explore"); after.does("Films"); after.menu("Add editorial notes"); after.does("Ask once")
            assertEquals(0, after.claimed, "it was asked for again after a start")
        }
    }

    @Test
    fun neverWithAKeyAndNeverForAnother() {
        val d = Desk()
        d.does("Explore"); d.does("Films")
        val picks = d.c.ranking!!.picks.take(2).map { UgEvidence(it.of.ref, listOf("genres: Drama")) }
        d.settings = d.settings.copy(provider = DiscoverAiProvider.Groq, apiKey = "k")
        assertEquals(UgAsked.NotPossible, d.notes.confirm(null, picks) {})
        d.c.key(UgKey.Menu)
        assertTrue(d.c.view().rows.none { it.title == "Add editorial notes" })
        // Another service was chosen between the yes and the sending.
        val e = Desk()
        val notes = UndergroundNotes(e.scope, e.store, { UgAsker(e.settings, 1, "en") }, { 0 }, { _, _, single -> e.settings = e.settings.copy(provider = DiscoverAiProvider.Groq, apiKey = "k"); if (single.claim()) e.claimed++; Result.failure(IllegalStateException()) }, { 1 })
        notes.confirm(null, picks) {}
        assertEquals(0, e.claimed)
        assertTrue(e.store.notes.isEmpty())
        // The plan's limit is reached.
        val rest = UndergroundNotes(e.scope, Desk().store, { UgAsker(d.settings.copy(provider = DiscoverAiProvider.ChatGpt), 1, "en") }, { 60 }, { _, _, _ -> error("asked") }, { 1 })
        assertEquals(UgAsked.Resting, rest.confirm(null, picks) {})
    }

    @Test
    fun whatIsLetInOfAnAnswer() {
        val f = fixture("notes")
        val wanted = f.getValue("expectedResponse").jsonObject
        assertEquals("The setting stays the same.", UgNoteRules.parse(wanted.toString(), setOf("k1"))["k1"]?.second)
        assertTrue(UgNoteRules.parse(f.getValue("invalidResponse").toString(), setOf("k1")).isEmpty())
        fun one(reason: String, key: String = "k1") = """{"version":1,"items":[{"key":"$key","reason":"$reason"}]}"""
        for (bad in listOf("See https://x.test", "<b>Bold</b>", "[a](b)", "line\\u0007", "x".repeat(181), "")) assertTrue(UgNoteRules.parse(one(bad), setOf("k1")).isEmpty(), bad)
        assertTrue(UgNoteRules.parse("""{"version":1,"items":[{"key":"k1","reason":"A"},{"key":"k1","reason":"B"}]}""", setOf("k1")).isEmpty())
        val prompt = UgNoteRules.prompt(films[0].ref, films.take(9).map { UgEvidence(it.ref, listOf("genres: Drama")) }, "en")
        assertEquals(6, Regex("\"key\"").findAll(prompt.user).count())
        assertFalse("tmdb:" in prompt.user || "file://" in prompt.user)
    }

    // ---- On the screen. ----

    private inner class Stage(val d: Desk, val name: String, w: Int = 1920, h: Int = 1080, val art: String? = picture(0)) {
        var left = 0
        private val turns = Turns()
        private val start = System.nanoTime()
        private val scene = ImageComposeScene(w, h, Density(1.5f), coroutineContext = turns) { UndergroundScreen(d.c, art) { left++ } }
        fun frame() { turns.drain(); scene.render(System.nanoTime() - start).close() }
        fun run(ms: Long) { val end = System.nanoTime() + ms * 1_000_000; while (System.nanoTime() < end) { frame(); Thread.sleep(4) } }
        fun down(k: Key) { scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyDown)) }
        fun up(k: Key) { scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyUp)) }
        fun press(a: Key, b: Key? = null, c: Key? = null) = listOfNotNull(a, b, c).forEach { down(it); frame(); up(it); frame() }
        fun shot(what: String) {
            down(Key.F12); up(Key.F12) // Somebody is there: the gallery does not come.
            run(1500)
            val image = scene.render(System.nanoTime() - start)
            File(File("build/test-screenshots").apply { mkdirs() }, "underground_$name$what.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            image.close()
        }
        fun close() = scene.close()
    }

    @Test
    fun allElevenPages() {
        val d = Desk()
        val s = Stage(d, "")
        try {
            s.shot("01_landing")
            s.press(Key.Enter); s.shot("01b_types")
            s.press(Key.Escape, Key.DirectionRight, Key.Enter); s.shot("02_depth")
            s.press(Key.Enter); s.shot("03_films")
            s.press(Key.Enter); s.shot("08_why")
            s.press(Key.Escape, Key.Menu); s.shot("menu")
            s.press(Key.Escape); d.menu("Discovery controls"); s.shot("07_controls")
            d.does("More filters"); s.shot("07b_more")
            s.press(Key.Escape, Key.Escape); d.menu("Add editorial notes"); s.shot("notes")
            s.press(Key.Escape); d.menu("Music"); s.press(Key.DirectionDown); s.shot("04_music")
            d.does("Go deeper"); s.shot("05_deeper")
            d.does("Follow"); d.does("Follow"); d.does("My journey"); s.press(Key.DirectionUp); d.does("Branch here"); d.does("Follow"); d.does("My journey"); s.shot("06_path")
            d.does("Save journey"); d.does("Create issue"); s.shot("11_issue")
            d.does("Edit picks"); s.press(Key.DirectionDown); s.shot("11b_edit")
            repeat(8) { s.press(Key.Escape) }
            d.does("The Vault"); s.shot("09_vault")
            s.press(Key.Escape); d.does("Surprise me"); s.shot("10_blind")
            s.press(Key.Enter); s.shot("10b_named")
            s.press(Key.Escape); d.menu("Choose where to start"); s.shot("seed")
        } finally { s.close() }
    }

    @Test
    fun aHeldPressIsOnePress() {
        val d = Desk()
        d.does("Explore"); d.does("Films")
        val s = Stage(d, "held")
        try {
            s.run(300)
            s.down(Key.Enter)
            repeat(12) { Thread.sleep(80); s.down(Key.Enter); s.frame() }
            s.up(Key.Enter); s.frame()
            assertEquals(listOf("details ${d.title}"), d.host.done)
            assertEquals(UgPlace.Results, d.c.view().place)
            s.press(Key.Escape, Key.Escape)
            assertEquals(1, s.left, "Back on the first page is Discover's own")
        } finally { s.close() }
    }

    @Test
    fun otherScreensAndLongNames() {
        val d = Desk()
        d.does("Explore"); d.does("Films")
        for ((name, w, h) in listOf(Triple("4k_", 3840, 2160), Triple("tall_", 1920, 1200))) {
            val s = Stage(d, name, w, h)
            try { repeat(4) { d.keys(UgKey.Down) }; s.shot("films") } finally { s.close() }
        }
        val bare = Stage(d, "bare_", art = null)
        try { d.does("Why this?"); bare.shot("why") } finally { bare.close() }
    }

    @Test
    fun anyKeysInAnyOrderAreSurvived() {
        val keys = UgKey.entries
        for (seed in 1..6) {
            val d = Desk()
            val random = Random(seed)
            repeat(3000) {
                when (random.nextInt(12)) { 0 -> d.c.type("crossing 85".random(random)); 1 -> d.c.erase(); 2 -> d.c.look(d.c.view().ref); else -> d.c.key(keys.random(random)) }
                val v = d.c.view()
                assertTrue(v.rows.isEmpty() || v.row in -1..v.rows.lastIndex, "${v.place} ${v.row} of ${v.rows.size}")
                assertTrue(d.c.journeys.all(UgJourneys::sound))
                if (v.place == UgPlace.Blind && d.c.attempt?.revealed == false) assertTrue(v.ref == null && d.c.attempt!!.ref.name !in v.body.orEmpty())
            }
            assertTrue(d.claimed <= d.asks)
        }
    }
}
