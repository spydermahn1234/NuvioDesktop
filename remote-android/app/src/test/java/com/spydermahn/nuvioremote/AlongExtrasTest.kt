package com.spydermahn.nuvioremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlongExtrasTest {
    private val extract = """
        Gremlins is a 1984 American comedy horror film directed by Joe Dante. Billy is given a strange creature as a pet.

        == Plot ==
        Billy Peltzer is given a mogwai named Gizmo as a Christmas present. The creature is killed at the end of the film.

        == Cast ==
        Zach Galligan as Billy Peltzer

        == Production ==
        === Development ===
        Chris Columbus wrote the screenplay as a writing sample while he was a student at New York University. Steven Spielberg liked it enough to produce it.
        This made it the first script he sold.

        === Filming ===
        Principal photography took place on the Universal Studios backlot in California, on the same street seen in Back to the Future.

        === Ending ===
        The original script had a much darker ending in which the mother is decapitated and the dog is eaten.

        == Music ==
        Jerry Goldsmith composed the score, which includes a memorable synthesizer theme for the gremlins themselves.

        == Reception ==
        Critics praised the film's mix of comedy and horror, and many felt the final act was its strongest part.
    """.trimIndent()

    @Test
    fun readsOnlyTheMakingOfSections() {
        val facts = AlongExtrasRules.wikipediaFacts(extract)
        val text = facts.joinToString("\n") { it.text }
        assertTrue(text.contains("Chris Columbus wrote the screenplay"))
        assertTrue(text.contains("Universal Studios backlot"))
        assertTrue(text.contains("Jerry Goldsmith"))
        assertFalse("lead skipped", text.contains("strange creature as a pet"))
        assertFalse("plot never read", text.contains("Gizmo"))
        assertFalse("ending section never read", text.contains("decapitated"))
        assertFalse("reception never read", text.contains("Critics"))
        assertFalse("cast list never read", text.contains("Zach Galligan as"))
        assertTrue(facts.all { it.source == AlongExtrasRules.WIKIPEDIA })
    }

    @Test
    fun kindsFollowTheSection() {
        val facts = AlongExtrasRules.wikipediaFacts(extract)
        assertEquals("Behind the scenes", facts.first { "Columbus" in it.text }.kind)
        assertEquals("Filmed at", facts.first { "backlot" in it.text }.kind)
        assertEquals("Music", facts.first { "Goldsmith" in it.text }.kind)
    }

    @Test
    fun aNoteNeverStartsMidThought() {
        val notes = AlongExtrasRules.paragraphNotes("This made it the first script he sold, and the studio loved the result very much.")
        assertTrue(notes.isEmpty())
    }

    @Test
    fun spoilerWordsAreCaughtButNotInsideOtherWords() {
        assertTrue(AlongExtrasRules.looksSpoilery("The twist was kept secret from the cast."))
        assertTrue(AlongExtrasRules.looksSpoilery("Stripe dies in the department store."))
        assertTrue(AlongExtrasRules.looksSpoilery("The plot was rewritten twice."))
        assertFalse(AlongExtrasRules.looksSpoilery("The puppeteers studied for months, spending long days on their skills."))
    }

    @Test
    fun imdbIsCutAtTheSpoilerSection() {
        val html = """
            <section><div class="ipc-html-content-inner-div" role="presentation">Gizmo&#39;s voice was provided by Howie Mandel, who improvised many of the sounds.</div></section>
            <section><div class="ipc-html-content-inner-div" role="presentation">Short.</div></section>
            <section><div class="ipc-html-content-inner-div" role="presentation">Steven Spielberg makes a cameo in a wheelchair at the inventors&#39; convention.</div></section>
            <section data-testid="sub-section-spoilers"><div class="ipc-html-content-inner-div" role="presentation">The gremlin leader Stripe melts in the fountain in the final moments.</div></section>
        """.trimIndent()
        val trivia = AlongExtrasRules.imdbTrivia(html)
        assertEquals(2, trivia.size)
        assertEquals("Gizmo's voice was provided by Howie Mandel, who improvised many of the sounds.", trivia[0].text)
        assertTrue(trivia.none { "Stripe" in it.text })
        assertTrue(trivia.all { it.source == AlongExtrasRules.IMDB })
    }

    @Test
    fun aBlockPageGivesNothing() {
        assertTrue(AlongExtrasRules.imdbTrivia("<html><body>Request blocked</body></html>").isEmpty())
    }

    @Test
    fun picksTheFilmArticle() {
        val results = listOf("Gremlins", "Gremlins 2: The New Batch", "Gremlins (1984 film)", "Gremlins (video game)")
        assertEquals("Gremlins (1984 film)", AlongExtrasRules.pickArticle(results, "Gremlins", "1984"))
        assertEquals("Gremlins", AlongExtrasRules.pickArticle(listOf("Gremlins", "Gremlins (video game)"), "Gremlins", null))
        assertEquals("Alien (film)", AlongExtrasRules.pickArticle(listOf("Alien", "Alien (film)"), "Alien", "1979"))
        assertNull(AlongExtrasRules.pickArticle(listOf("Gremlins 2: The New Batch"), "Gremlins", "1984"))
    }

    @Test
    fun readsTheYearAndTheImdbId() {
        assertEquals("1984", AlongExtrasRules.yearOf("1984 · Comedy"))
        assertNull(AlongExtrasRules.yearOf("S1E2 · Pilot"))
        assertEquals("tt0087363", AlongExtrasRules.imdbIdIn("""{"claims":{"P345":[{"mainsnak":{"datavalue":{"value":"tt0087363","type":"string"}}}]}}"""))
    }

    @Test
    fun factsAreSpreadAndOnlyShownOnceReached() {
        val facts = (1..5).flatMap { i ->
            listOf(AlongExtra("Trivia", "Wikipedia fact $i", AlongExtrasRules.WIKIPEDIA), AlongExtra("Trivia", "IMDb fact $i", AlongExtrasRules.IMDB))
        }
        val duration = 106 * 60_000L
        val placed = AlongExtrasRules.placeExtras(facts, duration)
        assertEquals(10, placed.size)
        assertEquals(AlongExtrasRules.WIKIPEDIA, placed[0].source)
        assertEquals(AlongExtrasRules.IMDB, placed[1].source)
        assertTrue(placed.first().atMs >= 4 * 60_000L)
        assertTrue(placed.last().atMs <= duration * 9 / 10)
        assertTrue(placed.zipWithNext().all { (a, b) -> b.atMs - a.atMs >= AlongExtrasRules.MIN_GAP_MS })
        assertEquals(placed, AlongExtrasRules.placeExtras(facts, duration))
        assertTrue(AlongExtrasRules.revealedExtras(placed, 60_000L).isEmpty())
        assertEquals(placed, AlongExtrasRules.revealedExtras(placed, duration))
    }

    @Test
    fun aShortFilmGetsFewerExtras() {
        val facts = (1..12).map { AlongExtra("Trivia", "fact $it", AlongExtrasRules.WIKIPEDIA) }
        val placed = AlongExtrasRules.placeExtras(facts, 20 * 60_000L)
        assertTrue(placed.zipWithNext().all { (a, b) -> b.atMs - a.atMs >= AlongExtrasRules.MIN_GAP_MS })
        assertTrue(AlongExtrasRules.placeExtras(facts, 0L).isEmpty())
    }

    @Test
    fun mergesWithThePcNotesInFilmOrder() {
        val pc = listOf(AlongNote(300_000L, "Cast", "", "pc"))
        val extra = listOf(AlongNote(240_000L, "Trivia", "", "phone", source = "IMDb"))
        assertEquals(listOf("phone", "pc"), AlongExtrasRules.merged(pc, extra).map { it.text })
    }

    @Test
    fun statusLineForExtras() {
        assertEquals("Looking it up on Wikipedia and IMDb…", alongExtrasLine(AlongExtras("Gremlins", emptyList(), done = false), 0, 0))
        assertNull(alongExtrasLine(AlongExtras("Gremlins", emptyList(), done = true), 0, 0))
        val facts = listOf(AlongExtra("Trivia", "x", "Wikipedia"), AlongExtra("Trivia", "y", "IMDb"))
        assertEquals("Plus 1 of 2 extras from Wikipedia and IMDb", alongExtrasLine(AlongExtras("Gremlins", facts, done = true), 2, 1))
    }
}
