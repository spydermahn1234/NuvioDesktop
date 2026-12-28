// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:word-signs */
class StageSignsTest {
    private fun scenes(vararg lines: Pair<Long, String>) = FanartShowRules.scenes("", lines.map { LyricLine(it.first, it.second) }, 120_000)

    private fun signsOf(scenes: List<FanartShowRules.Scene>, asked: Map<Int, Pair<String, Sign>> = emptyMap(), acts: List<Act> = List(scenes.size) { Act.Poster }) =
        SignRules.plan(scenes, acts, asked).map { (i, a) -> scenes[i].words[a.word].text to a.sign }

    @Test
    fun aWordBringsItsSign() {
        assertEquals(Sign.Heart, Sign.of("Love,"))
        assertEquals(Sign.Heart, Sign.of("(love)"))
        assertEquals(Sign.Star, Sign.of("star\u2019s"))
        assertNull(Sign.of("glove"))
        assertNull(Sign.of("the"))
        // No word calls two of them: which one came would be chance.
        val all = Sign.entries.flatMap { it.calls }
        assertEquals(all.size, all.toSet().size, "twice: ${all.groupBy { it }.filter { it.value.size > 1 }.keys}")
    }

    @Test
    fun oneSignALineAndNotTheSameOneAgainAtOnce() {
        val s = scenes(4_000L to "I love the moon", 7_000L to "love me", 10_000L to "love and stars", 16_000L to "love again")
        assertEquals(listOf("love" to Sign.Heart, "stars" to Sign.Star, "love" to Sign.Heart), signsOf(s))
    }

    @Test
    fun theAiGoesBeforeThePlainWordsAndALineWithItsOwnPageHasNone() {
        val s = scenes(4_000L to "My empire of love", 9_000L to "the moon is down")
        val lines = s.indices.filter { s[it].kind == FanartShowRules.Kind.Line }
        assertEquals("empire" to Sign.Crown, signsOf(s, mapOf(lines[0] to ("Empire" to Sign.Crown))).first())
        assertEquals("love" to Sign.Heart, signsOf(s, mapOf(lines[0] to ("castle" to Sign.Crown))).first())
        assertTrue(signsOf(s, acts = List(s.size) { Act.Heart }).isEmpty())
    }

    @Test
    fun theAnswerIsReadAndKept() {
        val d = WordActRules.parse("{\"acts\": [{\"line\": 2, \"act\": \"forever\"}], \"signs\": [{\"line\": 3, \"word\": \"empire\", \"sign\": \"crown\"}, {\"line\": 4, \"word\": \"x\", \"sign\": \"dragon\"}, {\"line\": 5, \"word\": \"split\", \"sign\": \"broken heart\"}], \"second\": [1]}", 10)
        assertEquals(SongDirections(mapOf(1 to Act.Forever), setOf(0), mapOf(2 to ("empire" to Sign.Crown), 4 to ("split" to Sign.BrokenHeart))), d)
        assertEquals(d, WordActRules.decode(WordActRules.encode(d!!)))
        val none = d.copy(signs = emptyMap())
        assertEquals(none, WordActRules.decode(WordActRules.encode(none)))
    }

    @Test
    fun theSameMovementDoesNotComeTooOften() {
        val s = FanartShowRules.scenes("", List(20) { LyricLine(4_000L + it * 4_000L, "la la love") }, 100_000)
        val acts = FanartDirector.plan(s, SongShape(listOf(SongSection(0, 100_000, SectionKind.Verse))), List(20) { it to Act.Heart }.toMap()) { _, _ -> 0 }.acts
        val at = acts.indices.filter { acts[it] == Act.Heart }
        assertTrue(at.size in 2..3 && at.zipWithNext().all { (a, b) -> b - a >= 9 }, "$at")
    }

    @Test
    fun everyShapeStaysOnThePageAndHasNoJump() {
        for ((name, line) in mapOf("heart" to LetterLine.Heart, "forever" to LetterLine.Forever, "rainbow" to LetterLine.Rainbow, "spiral" to LetterLine.Spiral)) {
            val n = 400
            val all = List(n + 1) { line.at(line.length * it / n) }
            assertTrue(all.all { (p, _) -> p.x in -860f..860f && p.y in -450f..450f }, "$name leaves the page: ${all.minOf { it.first.y }}..${all.maxOf { it.first.y }}")
            assertTrue(all.zipWithNext().all { (a, b) -> hypot(a.first.x - b.first.x, a.first.y - b.first.y) <= line.length / n * 1.05f }, "$name jumps")
            if (line.closed) assertTrue(hypot(all.first().first.x - all[n - 1].first.x, all.first().first.y - all[n - 1].first.y) < line.length / n * 1.5f, "$name is open")
        }
    }
}
