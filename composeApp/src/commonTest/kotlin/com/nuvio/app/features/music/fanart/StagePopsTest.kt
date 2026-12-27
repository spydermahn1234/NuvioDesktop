package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.genius.GeniusLines
import com.nuvio.app.features.music.genius.GeniusLink
import com.nuvio.app.features.music.genius.GeniusNote
import com.nuvio.app.features.music.genius.GeniusParse
import com.nuvio.app.features.music.genius.GeniusSong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:pop-ups */
class StagePopsTest {
    private fun hit(id: Int, title: String, by: String, names: String = by, type: String = "song") =
        """{"type":"$type","result":{"id":$id,"title":"$title","artist_names":"$names","primary_artist":{"name":"$by"}}}"""

    private fun hits(vararg all: String) = """{"meta":{"status":200},"response":{"hits":[${all.joinToString(",")}]}}"""

    @Test
    fun theSongItselfIsPickedAndNoTranslation() {
        val body = hits(hit(1, "Last Boat Home (Traducción)", "Genius Traducciones"), hit(2, "Last Boat Home (Live)", "The Harbour"), hit(3, "Last Boat Home", "The Harbour"), hit(4, "Last Boat Home", "Somebody Else"))
        assertEquals(3L, GeniusParse.pick(body, "Last Boat Home", "Harbour"))
        assertEquals(3L, GeniusParse.pick(body, "Last Boat Home (Remastered 2009)", "The Harbour"))
        assertNull(GeniusParse.pick(body, "First Boat Home", "The Harbour"))
        assertNull(GeniusParse.pick("no json", "Last Boat Home", "The Harbour"))
        assertEquals(5L, GeniusParse.pick(hits(hit(5, "Duet", "Mina", "Mina & Otto Lamp")), "Duet", "Otto Lamp"))
    }

    @Test
    fun songAndNotesAreRead() {
        val song = assertNotNull(GeniusParse.song("""{"response":{"song":{"id":9,"title":"Last Boat Home","primary_artist":{"name":"The Harbour"},"release_date_for_display":"May 4, 1991",
            "recording_location":null,"description":{"plain":"?"},"writer_artists":[{"name":"Ada"},{"name":"Bo"}],"producer_artists":[{"name":"Ada"}],
            "song_relationships":[{"relationship_type":"samples","type":"samples","songs":[{"title":"Old Tide","primary_artist":{"name":"Kelp"}}]},{"relationship_type":"translations","songs":[{"title":"X","primary_artist":{"name":"Y"}}]},{"type":"sampled_in","songs":[]}]}}}"""))
        assertEquals("", song.about)
        assertEquals("", song.recordedAt)
        assertEquals(listOf(GeniusLink(GeniusLink.Tie.Samples, "Old Tide", "Kelp")), song.links)
        assertEquals(listOf("Samples “Old Tide” by Kelp.", "Written by Ada and Bo.", "Produced by Ada.", "Released on May 4, 1991."), PopRules.facts(song).map { it.text })
        val (notes, all) = GeniusParse.notes("""{"response":{"referents":[
            {"fragment":"[Chorus]","annotations":[{"verified":false,"votes_total":5,"body":{"plain":"A long enough text about nothing."}}]},
            {"fragment":"Counting all the lamps","annotations":[{"verified":false,"votes_total":50,"body":{"plain":"The lamps are the years he has lost."}},{"verified":true,"votes_total":1,"body":{"plain":"I counted them  from my\nwindow, really. https://example.com/x"}}]},
            {"fragment":"One more boat","annotations":[{"verified":false,"votes_total":-3,"body":{"plain":"Readers voted this one down."}}]},
            {"is_description":true,"fragment":"Last Boat Home","annotations":[{"body":{"plain":"The description of the whole song."}}]}]}}""")
        assertEquals(4, all)
        assertEquals(listOf(GeniusNote("Counting all the lamps", "I counted them from my window, really.", true, 1)), notes)
        assertEquals(song, GeniusParse.decode(GeniusParse.encode(song)))
    }

    private val lines = listOf("Morning came in on a borrowed tide", "And nobody told the sea", "Hold the light", "Counting all the lamps along the wall", "Hold the light", "Don't leave me here")

    @Test
    fun aPieceFindsItsLine() {
        assertEquals(3, GeniusLines.lineOf("lamps along the wall", lines))
        assertEquals(0, GeniusLines.lineOf("[Verse 1]\nMorning came in on a borrowed tide\nAnd nobody told the sea", lines))
        assertEquals(2, GeniusLines.lineOf("Hold the light!", lines))
        assertEquals(5, GeniusLines.lineOf("Don’t leave me here", lines))
        assertNull(GeniusLines.lineOf("the", lines))
        assertNull(GeniusLines.lineOf("Something else was sung", lines))
    }

    @Test
    fun aBubbleIsWholeSentences() {
        assertEquals("One thing. Two things.", PopRules.shorten("One thing. Two things. X" + "x".repeat(130) + "."))
        assertNull(PopRules.shorten("x".repeat(200) + "."))
    }

    private val song = GeniusSong(
        9, "Last Boat Home", "The Harbour", released = "May 4, 1991", writers = listOf("Ada"), producers = listOf("Ada"), about = "The band wrote it on a ferry in one night. It was too long for the radio.",
        links = listOf(GeniusLink(GeniusLink.Tie.SampledIn, "Tide", "Kelp"), GeniusLink(GeniusLink.Tie.SampledIn, "Moor", "Ebb")),
        notes = listOf(GeniusNote("lamps along the wall", "The lamps are the years he has lost.", votes = 4), GeniusNote("nobody told the sea", "The sea is his father.", byArtist = true)),
    )

    private fun timed() = lines.mapIndexed { i, l -> LyricLine(20_000L + i * 15_000L, l) }

    @Test
    fun theyComeWithTheirLineAndNeverTwoAtOnce() {
        val pops = PopRules.schedule(PopRules.plain(song, lines), timed(), 240_000)
        assertTrue(pops.size >= 6, "$pops")
        for ((a, b) in pops.zipWithNext()) {
            assertTrue(b.fromMs >= a.toMs + 1_000 && b.fromMs - a.fromMs >= 12_000, "$a $b")
            assertTrue(a.corner != b.corner)
        }
        assertTrue(pops.all { it.fromMs >= 5_000 && it.toMs <= 228_000 })
        val lamps = pops.single { it.pop.line == 3 }
        assertTrue(lamps.fromMs - 65_000L in 0..4_000L)
        assertEquals(PopKind.Artist, pops.single { it.pop.line == 1 }.pop.kind)
        assertTrue(pops.any { it.pop.text == "Sampled in “Tide” by Kelp, and 1 more." })
        // Without times there are the facts alone; a very short song has none.
        assertTrue(PopRules.schedule(PopRules.plain(song, emptyList()), emptyList(), 200_000).let { p -> p.isNotEmpty() && p.all { it.pop.line == null } })
        assertEquals(emptyList(), PopRules.schedule(PopRules.plain(song, lines), timed(), 15_000))
        assertEquals(emptyList(), PopRules.schedule(PopRules.plain(song, lines), timed(), 0))
    }

    @Test
    fun theNewOnesDoNotTouchTheOneOnThePage() {
        val old = PopRules.schedule(PopRules.plain(song, lines), timed(), 240_000)
        val now = old[1].fromMs + 1_000
        val new = old.map { it.copy(pop = it.pop.copy(text = it.pop.text + " New.")) }
        val both = PopRules.swap(old, new, now)
        assertEquals(old.take(2), both.take(2))
        assertTrue(both.drop(2).isNotEmpty() && both.drop(2).all { it.pop.text.endsWith("New.") && it.fromMs > old[1].toMs })
    }

    @Test
    fun theAnswerOfTheAi() {
        val reply = "Here you go:\n```json\n{\"pops\": [{\"line\": 4, \"kind\": \"meaning\", \"text\": \"Each lamp is a year he lost.\"}, {\"line\": 2, \"kind\": \"meaning\", \"text\": \"The sea is dad.\"}, {\"line\": 0, \"kind\": \"story\", \"text\": \"Written on a ferry.\"}, {\"line\": 0, \"text\": \"${"x".repeat(200)}\"}]}\n```"
        val pops = assertNotNull(PopRules.parse(reply, song, lines))
        assertEquals(listOf(StagePop("Each lamp is a year he lost.", PopKind.Meaning, 3), StagePop("The sea is dad.", PopKind.Artist, 1), StagePop("Written on a ferry.", PopKind.Story)), pops)
        assertEquals(pops, PopRules.decode(PopRules.encode(pops)))
        assertNull(PopRules.parse("I cannot", song, lines))
        assertTrue("4. \"Counting all the lamps along the wall\" means: The lamps" in PopRules.prompt(song, lines))
    }

    @Test
    fun theStoryPage() {
        val rows = PopRules.story(song, timed())
        assertEquals(listOf("The song", "And nobody told the sea", "Counting all the lamps along the wall", "Tide", "Moor", "Who made it"), rows.map { it.title })
        assertEquals(35_000L, rows[1].atMs)
        assertNotNull(rows[3].link)
    }

    @Test
    fun itShootsOutAndSettles() {
        assertEquals(0f, PopRules.size(-5))
        assertTrue((0L..520L step 10).maxOf(PopRules::size) in 1.08f..1.2f)
        assertEquals(1f, PopRules.size(600))
        val plop = PopSynth.plop()
        assertTrue(plop.maxOf { kotlin.math.abs(it.toInt()) } in 9_000..12_000)
        assertTrue(kotlin.math.abs(plop.last().toInt()) < 200)
    }

    @Test
    fun theDirectorIsToldWhatTheLinesMean() {
        assertTrue("4: The lamps" in WordActRules.prompt("T", "A", lines, mapOf(3 to "The lamps are years.")))
        assertTrue("mean" !in WordActRules.prompt("T", "A", lines).substringBefore("Lines:").substringAfter("Second voice"))
    }
}
