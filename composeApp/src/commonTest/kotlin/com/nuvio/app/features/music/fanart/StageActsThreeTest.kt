// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:third-act */
class StageActsThreeTest {
    private fun line(from: Long, text: String, each: Long = 300L) = text.split(' ').let { w -> Scene(Kind.Line, from - 300, from + w.size * each + 200, w.mapIndexed { i, t -> Word(t, from + i * each, from + (i + 1) * each) }) }

    @Test
    fun wordsAreCutWhereTheyAreSaid() {
        for ((word, parts) in mapOf("lullaby" to 3, "time" to 1, "little" to 2, "walked" to 1, "wanted" to 2, "the" to 1, "harbour" to 2, "yesterday" to 3, "money" to 2, "rhythm" to 1, "I'm" to 1, "roses" to 2, "yeah" to 1, "believe" to 2)) {
            val got = RapRules.syllables(word)
            assertEquals(parts, got.size, "$word: $got")
            assertEquals(word, got.joinToString(""))
        }
        assertEquals(listOf("la", "la", "la"), listOf("lalala").flatMap(RapRules::syllables))
    }

    @Test
    fun whatSoundsAlikeRhymesAndWhatLooksAlikeDoesNot() {
        for ((a, b) in listOf("light" to "bite", "blue" to "you", "know" to "throw", "pain" to "game", "run" to "done", "said" to "head", "town" to "down", "money" to "honey", "station" to "nation", "sky" to "die", "street" to "beat", "back" to "track", "door" to "more", "rhyme" to "time", "there" to "care", "walking" to "talking", "word" to "bird"))
            assertEquals(RapRules.sound(a), RapRules.sound(b), "$a and $b")
        for ((a, b) in listOf("love" to "move", "home" to "come", "cough" to "tough", "night" to "not", "food" to "good", "cat" to "cap", "now" to "know")) assertNotEquals(RapRules.sound(a), RapRules.sound(b), "$a and $b")
        assertNull(RapRules.sound("hm"))
    }

    private val rap = listOf("Every little boat is coming home tonight", "Every man aboard is looking for a light", "Nobody is waiting when they reach the shore", "Nobody is singing like they did before")

    @Test
    fun fourLinesOfRapAreOnePage() {
        val scenes = rap.mapIndexed { i, t -> line(4_000L + i * 1_700L, t, 200L) }
        assertTrue(RapRules.isRap(scenes, listOf(0, 1, 2, 3)), "${scenes.map(RapRules::speed)}")
        val r = assertNotNull(RapRules.rhymes(scenes, listOf(0, 1, 2, 3)))
        assertEquals(r.words[0 to 6], r.words[1 to 7])
        assertEquals(r.words[2 to 7], r.words[3 to 7].let { r.words[3 to 6] ?: it })
        assertNotEquals(r.words[0 to 6], r.words[3 to 6])
        assertNull(RapRules.rhymes(listOf(line(0, "one two house"), line(2_000, "a green window"), line(4_000, "over the water"), line(6_000, "is this hat")), listOf(0, 1, 2, 3)))
        val acts = FanartDirector.plan(scenes, SongShape(listOf(SongSection(0, 60_000, SectionKind.Verse))), extras = StageExtras()) { _, _ -> 0 }.acts
        assertEquals(List(4) { Act.Rhyme }, acts)
        // Sung slowly the same words are no rap.
        val slow = rap.mapIndexed { i, t -> line(4_000L + i * 6_000L, t, 600L) }
        assertTrue(FanartDirector.plan(slow, SongShape(listOf(SongSection(0, 60_000, SectionKind.Verse))), extras = StageExtras()) { _, _ -> 0 }.acts.none { it == Act.Rhyme })
    }

    @Test
    fun everySyllableIsAHit() {
        val hits = RapRules.hits(listOf(Word("lullaby", 1_000, 1_600), Word("now", 1_600, 1_900)))
        assertEquals(listOf(0, 0, 0, 1), hits.map { it.word })
        assertEquals(listOf(1_000L, 1_200L, 1_400L, 1_600L), hits.map { it.fromMs })
        assertEquals(7, hits[2].to)
    }

    @Test
    fun onlyALineThatCountsIsACountdown() {
        assertTrue(NumberRules.counts("one two three go".split(' ')) && NumberRules.counts("1, 2, 3".split(' ')))
        assertFalse(NumberRules.counts("you are the one".split(' ')) || NumberRules.counts("two of us as one".split(' ')))
        assertEquals("3", NumberRules.of("Three,"))
        assertNull(NumberRules.of("tree"))
        assertEquals(mapOf(0 to Act.Count, 1 to Act.Mirror, 2 to Act.Stop, 3 to Act.Wet), WordActRules.plain(listOf("One, two, three", "It is only you and me", "Stop right there", "Tears again")))
    }

    @Test
    fun everythingStandsStillForAMomentAndNeverIntoTheNextLine() {
        val s = line(4_000, "now stop it", 400)
        val r = assertNotNull(StopRules.still(s, null, 500))
        assertEquals(500, r.last - r.first)
        assertEquals(r.first, StopRules.shown(listOf(r), r.first + 300))
        assertEquals(r.last + 1, StopRules.shown(listOf(r), r.last + 1))
        assertNull(StopRules.still(s, s.copy(inMs = r.first + 100), 500))
        assertNull(StopRules.still(line(4_000, "go on"), null, 500))
    }

    private val song = SongShape(listOf(SongSection(0, 20_000, SectionKind.Verse), SongSection(20_000, 40_000, SectionKind.Chorus), SongSection(40_000, 60_000, SectionKind.Verse), SongSection(60_000, 80_000, SectionKind.Chorus), SongSection(80_000, 100_000, SectionKind.Chorus), SongSection(110_000, 130_000, SectionKind.Chorus)))

    @Test
    fun theChorusGrowsAndTheLastOneDoesEverything() {
        val choruses = Growth.of(song)
        assertEquals(3, choruses.size)
        val all = listOf(25_000L, 70_000L, 90_000L, 120_000L).map { Growth.at(choruses, it) }
        assertEquals(listOf(0, 1, 1, 2), all.map { it.number })
        assertTrue(all[0].size < all[1].size && all[1].size < all[3].size && all[3].size == 1f && all[3].last)
        assertEquals(1f, Growth.at(choruses, 5_000).size)
        assertEquals(1f, Growth(0, 1).size)
        val scenes = (0 until 32).map { line(1_000L + it * 4_000L, "hold the light again") }
        val acts = FanartDirector.plan(scenes, song, extras = StageExtras(person = true, choruses = choruses)) { _, _ -> 0 }.acts
        val end = scenes.indices.filter { scenes[it].words[0].fromMs >= 110_000 }
        assertTrue(end.size >= 4 && end.map { acts[it] }.toSet().size == end.size, "${end.map { acts[it] }}")
        assertTrue(Act.Grow in acts && Act.Jump in acts && Act.Fill in acts, "$acts")
        assertTrue(Act.Orbit !in acts)
        assertTrue(Act.Orbit !in StageExtras.FINALE)
        assertTrue(Act.Orbit !in FanartDirector.PERSON)
        assertTrue(!StageExtras(person = true).allows(Act.Orbit, 0L))
        assertTrue(FanartDirector.plan(scenes, song, wishes = mapOf(0 to Act.Orbit)) { _, _ -> 0 }.acts.none { it == Act.Orbit })
        assertTrue(FanartDirector.plan(scenes, song, extras = StageExtras(person = false, choruses = choruses)) { _, _ -> 0 }.acts.none { it in FanartDirector.PERSON })
    }

    @Test
    fun wordsPileUpWithoutLyingInOneAnotherAndBurstAtTheDrop() {
        val scenes = (0 until 14).map { line(1_000L + it * 2_000L, "hold the light again") }
        val piles = PileRules.plan(scenes, SongShape(listOf(SongSection(0, 60_000, SectionKind.Verse)), drops = listOf(24_000L)), { true }) { it.length * 0.55f }
        val p = piles.single()
        assertTrue(p.pieces.size >= 20 && p.burstMs == 24_000L)
        assertTrue(p.pieces.all { it.fallsMs < 24_000L && it.x - it.wide / 2f > 0f && it.x + it.wide / 2f < PAGE + 20f && it.y < 140f })
        for ((n, a) in p.pieces.withIndex()) for (b in p.pieces.drop(n + 1)) {
            val across = minOf(a.x + a.wide / 2, b.x + b.wide / 2) - maxOf(a.x - a.wide / 2, b.x - b.wide / 2)
            val up = minOf(a.y + a.size * 0.72f, b.y + b.size * 0.72f) - maxOf(a.y, b.y)
            assertFalse(across > 2f && up > 2f, "$n lies in another")
        }
        assertEquals(1f, PileRules.fallen(PileRules.FALL_MS))
        assertTrue(PileRules.plan(scenes, SongShape(emptyList()), { true }) { 1f }.isEmpty())
        // A song without a drop has its choruses.
        assertEquals(listOf(60_000L, 110_000L), PileRules.bursts(song))
    }

    @Test
    fun aPageOfItsOwnIsBesideTheFace() {
        val face = Box(1_100f, 200f, 1_500f, 700f)
        val (box, size) = RoomRules.best(listOf(face), 8f, 4f, 170f)
        assertTrue(box.right <= face.left && size > 34f)
        assertTrue(RoomRules.side(second = true, listOf(face)).shared(face) == 0f)
        assertTrue(RoomRules.side(second = false, listOf(face)).right <= face.left)
        val cells = RoomRules.mirror(List(5) { 2f }, listOf(Box(800f, 200f, 1_150f, 600f)))
        assertEquals(5, cells.size)
        assertTrue(cells.all { it.x + it.width <= 960f - 190f || it.x >= 960f + 190f })
        assertEquals(cells[0].size, cells[4].size)
    }

    @Test
    fun theSungWordIsInFrontOfTheRing() {
        val words = listOf(Word("a", 1_000, 1_500), Word("b", 2_000, 2_500))
        assertEquals(50f, RingRules.sungAt(words, listOf(0f, 120f), listOf(100f, 100f), 1_000))
        assertEquals(170f, RingRules.sungAt(words, listOf(0f, 120f), listOf(100f, 100f), 2_000))
        assertTrue(RingRules.at(0f, 600f, 100f).near == 1f && RingRules.at(0.5f, 600f, 100f).near < 0.01f)
    }

    @Test
    fun aFileNameIsOneWindowsTakes() {
        assertEquals("2Pac - Who's There.png", StagePoster.fileName("Who's There?", "2Pac"))
        assertEquals("AC DC - T N T.png", StagePoster.fileName("T:N/T", "AC/DC"))
        assertEquals("Nuvio.png", StagePoster.fileName("???", ""))
    }
}
