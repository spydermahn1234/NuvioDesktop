// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.TimedWord
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:lyric-show - who is on the stage and when, the poster, the pink page and the cut-out's shape. */
class FanartShowRulesTest {
    private val song = listOf(
        LyricLine(5_000, "low water slow water"), LyricLine(8_000, "carry me"), LyricLine(10_000, ""),
        LyricLine(30_000, "hold the light", listOf(TimedWord(30_000, 30_300, "hold"), TimedWord(30_300, 30_500, "the"), TimedWord(30_500, 32_500, "light"))),
    )

    @Test
    fun thereIsAlwaysSomethingOnTheStageAndOneAfterAnother() {
        val scenes = FanartShowRules.scenes("Last Boat Home", song, 60_000)
        assertEquals(listOf(Kind.Title, Kind.Line, Kind.Line, Kind.Rest, Kind.Line, Kind.Title), scenes.map { it.kind })
        assertEquals(0L, scenes.first().inMs)
        assertEquals(60_000L, scenes.last().outMs)
        scenes.zipWithNext().forEach { (a, b) -> assertEquals(a.outMs, b.inMs) }
        // A line is there before its first word is sung, and still there at its last.
        for (s in scenes.filter { it.kind == Kind.Line }) assertTrue(s.inMs < s.words.first().fromMs && s.outMs >= s.words.last().toMs, "$s")
        assertEquals(1, FanartShowRules.sceneAt(scenes, 6_000))
    }

    @Test
    fun aLongNoteIsHeldOnlyWhereItsTimeIsKnown() {
        val scenes = FanartShowRules.scenes("x", song, 60_000)
        assertEquals(listOf(false, false, true), scenes[4].words.map { it.held })
        assertTrue(scenes[2].words.none { it.held })
        assertEquals(0.5f, FanartShowRules.sung(scenes[4].words[2], 31_500), 0.01f)
    }

    @Test
    fun aSongWithNoSungLineShowsItsTitle() {
        assertEquals(listOf(Kind.Title), FanartShowRules.scenes("x", listOf(LyricLine(0, "")), 9_000).map { it.kind })
    }

    @Test
    fun everyLineStaysOnThePageAndInItsOrder() {
        val random = Random(7)
        repeat(300) {
            val widths = List(1 + random.nextInt(16)) { 0.4f + random.nextFloat() * 5f }
            val left = 200f + random.nextFloat() * 1000f
            val somebody = FanartShowRules.Box(left, 200f, left + 400f, 1080f)
            val face = FanartShowRules.Box(left + 80f, 250f, left + 320f, 520f)
            val cells = FanartShowRules.poster(widths, singer = if (it % 3 == 0) null else FanartShowRules.Singer(listOf(face)) { b -> b.shared(somebody) / b.area })
            assertEquals(widths.size, cells.size)
            for (c in cells) {
                assertTrue(c.x >= FanartShowRules.LEFT - 1f && c.x + c.width <= FanartShowRules.LEFT + FanartShowRules.WIDE + 1f, "$c")
                assertTrue(c.base - c.size * FanartShowRules.CAP >= FanartShowRules.TOP - 1f && c.base <= FanartShowRules.TOP + FanartShowRules.HIGH + 1f, "$c")
            }
            cells.zipWithNext().forEach { (a, b) -> assertTrue(b.row > a.row && b.base > a.base || b.row == a.row && b.x > a.x + a.width, "$a $b") }
        }
    }

    /** A close-up: a face that fills most of the height, on shoulders that fill the foot of the page. */
    private val face = FanartShowRules.Box(430f, 120f, 870f, 700f)
    private val shape = listOf(FanartShowRules.Box(420f, 0f, 1040f, 740f), FanartShowRules.Box(180f, 700f, 1560f, 1080f))
    private fun behind(b: FanartShowRules.Box) = (shape.sumOf { b.shared(it).toDouble() }.toFloat() / b.area).coerceAtMost(1f)

    @Test
    fun noWordIsOnAFaceAndNoneLosesItsFirstLetter() {
        val random = Random(3)
        repeat(200) {
            val widths = List(1 + random.nextInt(9)) { 0.6f + random.nextFloat() * 3.4f }
            val firsts = widths.map { minOf(it, 0.65f) }
            for (cutOut in listOf(true, false)) for (c in FanartShowRules.poster(widths, firsts, FanartShowRules.Singer(listOf(face), if (cutOut) ::behind else null)).withIndex()) {
                val (i, w) = c
                val box = FanartShowRules.Box(w.x, w.base - w.size * FanartShowRules.CAP, w.x + w.width, w.base)
                if (w.front) assertTrue(box.shared(face) <= box.area * 0.04f, "$widths: $w is on the face")
                else assertTrue(cutOut && behind(box.copy(right = box.left + firsts[i] * w.size)) <= 0.25f && behind(box) <= 0.35f, "$widths: $w cannot be read")
            }
        }
    }

    @Test
    fun aLineIsReadDownAndNotFromSideToSide() {
        val rows = FanartShowRules.poster(listOf(1.6f, 3.4f, 2.4f, 3.6f, 2.1f), singer = FanartShowRules.Singer(listOf(face), ::behind)).groupBy { it.row }.values.map { r -> (r.first().x + r.last().x + r.last().width) / 2f }
        assertTrue(rows.zipWithNext().all { (a, b) -> abs(a - b) <= 480f }, "$rows")
    }

    @Test
    fun aHeadIsTheTopOfSomebodyWhenNoFaceWasFound() {
        val map = FloatArray(96 * 54) { if (it / 96 >= 10 && it % 96 in 40..55 || it / 96 >= 30 && it % 96 in 20..75) 1f else 0f }
        val head = CutoutRules.head(map, 96, 54)!!
        assertEquals(10 / 54f, head.top, 0.01f)
        assertEquals(40 / 96f, head.left, 0.01f)
        assertTrue(head.bottom < 32 / 54f)
        assertNull(CutoutRules.head(FloatArray(96 * 54), 96, 54))
    }

    @Test
    fun theChorusIsPinkAndNothingElse() {
        val parts = listOf(SongSection(0, 20_000, SectionKind.Verse), SongSection(20_000, 40_000, SectionKind.Chorus), SongSection(40_000, 90_000, SectionKind.Verse))
        val pink = FanartShowRules.choruses(parts, 90_000)
        assertNull(FanartShowRules.pink(pink, 10_000))
        assertEquals(0f..1f, FanartShowRules.pink(pink, 30_000))
        assertNull(FanartShowRules.pink(pink, 45_000))
        val coming = FanartShowRules.pink(pink, 20_000 - FanartShowRules.LEAD_MS + 260)!!
        assertTrue(coming.start == 0f && abs(coming.endInclusive - 0.5f) < 0.05f)
        // A song that is all chorus would only be a pink screen.
        assertEquals(emptyList(), FanartShowRules.choruses(listOf(SongSection(0, 80_000, SectionKind.Chorus)), 90_000))
    }

    @Test
    fun onlySomebodyClearIsCutOut() {
        fun map(inside: (Int, Int) -> Float) = FloatArray(64 * 64) { inside(it % 64, it / 64) }
        assertTrue(CutoutRules.clear(map { x, y -> if (x in 20..44 && y > 12) 1f else 0f }))
        assertFalse(CutoutRules.clear(map { _, _ -> 1f }), "everything")
        assertFalse(CutoutRules.clear(map { x, y -> if (x < 3 && y < 3) 1f else 0f }), "a speck")
        assertFalse(CutoutRules.clear(map { x, y -> (x + y) / 128f }), "a haze")
    }

    @Test
    fun theShapeGoesToTheEdgeInThePicture() {
        // The picture changes at 100 of 192; the coarse map only knows it is between 8 and 9 of 16.
        val guide = FloatArray(192 * 108) { if (it % 192 < 100) 0.9f else 0.1f }
        val shape = CutoutRules.refine(FloatArray(16 * 16) { if (it % 16 < 8) 1f else if (it % 16 == 8) 0.4f else 0f }, 16, 16, guide, 192, 108)
        assertTrue(shape[54 * 192 + 94] > 0.8f && shape[54 * 192 + 106] < 0.2f, "${shape[54 * 192 + 94]} ${shape[54 * 192 + 106]}")
        assertEquals(1f, CutoutRules.cover(CutoutRules.sums(FloatArray(100) { 1f }, 10, 10), 10, 10, 0f, 0f, 1f, 1f), 0.001f)
        assertEquals(0.5f, CutoutRules.cover(CutoutRules.sums(FloatArray(100) { if (it % 10 < 5) 1f else 0f }, 10, 10), 10, 10, 0f, 0.2f, 1f, 0.7f), 0.001f)
    }

    @Test
    fun aScriptWrittenTheOtherWayKeepsTheOldLine() {
        assertTrue(FanartShowRules.canShow(song))
        assertFalse(FanartShowRules.canShow(listOf(LyricLine(0, "\u0645\u0631\u062D\u0628\u0627"))))
    }

    private fun whole(line: String) = FanartShowRules.whole(line.split(' ').mapIndexed { i, t -> FanartShowRules.Word(t, i * 100L, i * 100L + 100L) })

    @Test
    fun aWordInPiecesIsOneWord() {
        assertEquals(listOf("I", "can\u2019t", "help", "it"), whole("I can \u2019 t help it").map { it.text })
        val cannot = whole("I can \u2019 t help")[1]
        assertEquals(100L to 400L, cannot.fromMs to cannot.toMs)
        assertEquals(listOf("walkin\u2019", "out,", "babe!"), whole("walkin \u2019 out , babe !").map { it.text })
        assertEquals(listOf("get", "'em", "(oh", "no)"), whole("get ' em ( oh no )").map { it.text })
        assertEquals(listOf("don't", "we'll", "rock'n'", "roll"), whole("don 't we ' ll rock ' n ' roll").map { it.text })
        // What was whole stays as it was.
        assertEquals("'Til I can't - go on".split(' '), whole("'Til I can't - go on").map { it.text })
    }

    @Test
    fun aWhiteShirtIsDarkerAndAShineOnSkinIsNot() {
        val w = 280
        val h = 160
        val skin = CutoutRules.white(0.8f, 0.55f, 0.42f)
        assertEquals(0f, skin)
        assertEquals(1f, CutoutRules.white(0.96f, 0.96f, 0.94f))
        // A shirt on the left; on the right skin with a shine of 6 x 6 on it, as white as the shirt.
        val white = FloatArray(w * h) { i -> if (i % w < 140 || (i % w in 220..225 && i / w in 80..85)) 1f else skin }
        val dims = CutoutRules.dims(white, FloatArray(w * h) { 1f }, w, h, false)
        assertTrue(dims[80 * w + 60] < 0.72f)
        assertTrue(dims[82 * w + 222] > 0.98f)
        // Nowhere a step that can be seen: that is what made a hand grey in patches.
        for (y in 0 until h) for (x in 1 until w) assertTrue(kotlin.math.abs(dims[y * w + x] - dims[y * w + x - 1]) < 0.03f)
        assertTrue(CutoutRules.dims(white, FloatArray(w * h) { 1f }, w, h, true)[80 * w + 60] in 0.8f..0.9f)
        // Nobody there: nothing to darken, and no division by nothing.
        assertTrue(CutoutRules.dims(white, FloatArray(w * h), w, h, false).all { it == 1f })
    }

    @Test
    fun theTailOfALargeWordStaysOffTheNextRow() {
        val widths = listOf(2.4f, 2.0f, 1.0f, 0.9f)
        fun rows(tails: List<Boolean>) = FanartShowRules.poster(widths, tails = tails).groupBy { it.row }.toSortedMap().values.map { it.first() }
        val with = rows(listOf(true, false, false, false))
        assertTrue(with.size > 1)
        assertTrue(with[0].base + with[0].size * 0.2f < with[1].base - with[1].size * FanartShowRules.CAP)
        assertTrue(FanartShowRules.hasTail("Money") && !FanartShowRules.hasTail("Game"))
    }

    @Test
    fun aWordKeepsItsLastLetter() {
        // Somebody from 700 on, with a face well inside: a long word next to it could lose one letter and still be mostly there.
        val face = FanartShowRules.Box(900f, 200f, 1300f, 800f)
        fun behind(b: FanartShowRules.Box) = b.shared(FanartShowRules.Box(700f, 0f, 1920f, 1080f)) / b.area
        for (c in FanartShowRules.poster(listOf(3f, 2.8f, 2.2f), singer = FanartShowRules.Singer(listOf(face), ::behind))) if (!c.front) {
            val end = FanartShowRules.Box(c.x + c.width - c.size * 0.5f, c.base - c.size * FanartShowRules.CAP, c.x + c.width, c.base)
            assertTrue(behind(end) <= 0.55f)
        }
    }
}
