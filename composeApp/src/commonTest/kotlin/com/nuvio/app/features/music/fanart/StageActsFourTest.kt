// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:fourth-act - the rules of the seven ideas. */
class StageActsFourTest {
    private fun facts(x: Float, y: Float, high: Float, light: Float = 0.5f) = PictureFacts(true, listOf(Box(x - high * 0.3f, y - high / 2, x + high * 0.3f, y + high / 2)), light, 0.3f, 1920, 1080)
    private val shape = SongShape(
        listOf(SongSection(0, 30_000, SectionKind.Verse), SongSection(30_000, 50_000, SectionKind.Chorus), SongSection(50_000, 80_000, SectionKind.Verse), SongSection(80_000, 100_000, SectionKind.Chorus), SongSection(100_000, 130_000, SectionKind.Verse), SongSection(130_000, 160_000, SectionKind.Chorus)),
        drops = listOf(30_500L, 130_400L),
    )
    private val lines = List(38) { LyricLine(4_000L + it * 4_000L, "Every boat is coming home") }
    private val scenes = FanartShowRules.scenes("", lines, 170_000)

    @Test
    fun facesComeToOnePlaceAndNoEdgeIsSeen() {
        val looks = mapOf("a" to facts(0.5f, 0.4f, 0.36f), "b" to facts(0.42f, 0.44f, 0.3f), "c" to facts(0.58f, 0.36f, 0.34f), "tiny" to facts(0.3f, 0.3f, 0.08f), "nobody" to PictureFacts(false, emptyList(), 0.4f, 0f, 1920, 1080))
        val frames = MatchRules.frames(looks)
        assertNull(frames["nobody"])
        for ((_, f) in frames) {
            assertTrue(f.scale in 1f..MatchRules.MOST + 0.001f, "$f")
            val (l, t) = f.of(0f, 0f, 1080f)
            val (r, b) = f.of(1920f, 1080f, 1080f)
            assertTrue(l <= 0.5f && t <= 0.5f && r >= 1919.5f && b >= 1079.5f, "the edge of the picture is seen: $f")
        }
        fun face(k: String) = looks[k]!!.face!!.let { frames[k]!!.of((it.left + it.right) / 2f, (it.top + it.bottom) / 2f, 1080f) }
        for (k in listOf("b", "c")) assertTrue(abs(face(k).first - face("a").first) < 30f && abs(face(k).second - face("a").second) < 30f, "$k ${face(k)} ${face("a")}")
        val (x, y) = frames["b"]!!.of(700f, 300f, 1080f)
        val back = frames["b"]!!.from(x, y, 1080f)
        assertEquals(700f, back.first, 0.1f)
        assertEquals(300f, back.second, 0.1f)
        assertTrue(MatchRules.frames(mapOf("a" to facts(0.5f, 0.4f, 0.3f))).isEmpty())
    }

    @Test
    fun theMomentIsTheDropOfTheLastChorus() {
        val m = assertNotNull(MomentRules.of(shape, 170_000))
        assertEquals(130_400L, m.atMs)
        assertEquals(122_400L, m.calmFrom)
        assertEquals(0f, m.calm(120_000))
        assertTrue(m.calm(130_000) > 0.99f)
        assertEquals(0f, m.calm(130_400))
        assertEquals(1f, m.burst(130_400))
        assertNull(MomentRules.of(SongShape(listOf(SongSection(0, 170_000, SectionKind.Verse))), 170_000))
        // The words before it are small, and none of them is cut by it.
        val acts = FanartDirector.plan(scenes, shape, extras = StageExtras(person = true, choruses = Growth.of(shape), moment = m)) { _, _ -> 0 }.acts
        val calm = scenes.indices.filter { scenes[it].kind == Kind.Line && scenes[it].inMs > m.calmFrom && scenes[it].words.last().toMs < m.atMs }
        assertTrue(calm.isNotEmpty() && calm.all { acts[it] == Act.Whisper }, "${calm.map { acts[it] }}")
    }

    @Test
    fun facesGoByOnTheBeatsAndTheRightOneStays() {
        val m = MomentRules.of(shape, 170_000)!!
        val looks = ('a'..'g').associate { it.toString() to facts(0.5f, 0.4f, 0.3f + 0.02f * (it - 'a'), 0.1f * (it - 'a')) }
        val beats = List(400) { it * 500.0 + 400 }
        val shots = MomentRules.faces(m, beats, looks.keys.toList(), looks, "c")
        assertEquals(5, shots.size)
        assertEquals(m.atMs, shots.first().fromMs)
        assertTrue(shots.none { it.url == "c" })
        assertEquals("", shots.last().url)
        assertTrue(shots.zipWithNext().all { (a, b) -> b.fromMs - a.fromMs in 340L..620L })
        assertTrue(MomentRules.faces(m, beats, listOf("a", "b"), looks, "a").isEmpty())
        // Without a beat they come all the same.
        assertEquals(5, MomentRules.faces(m, emptyList(), looks.keys.toList(), looks, null).size)
    }

    @Test
    fun theIdeaGrowsWithEachChorusAndGoesBetween() {
        val c = Growth.of(shape)
        val levels = listOf(45_000L, 95_000L, 155_000L).map { IdeaRules.level(c, it) }
        assertTrue(levels[0] < levels[1] && levels[1] < levels[2] && levels[2] == 1f, "$levels")
        assertEquals(0f, IdeaRules.level(c, 20_000))
        assertEquals(0f, IdeaRules.level(c, 70_000))
        (0L..170_000L step 40L).map { IdeaRules.level(c, it) }.zipWithNext().forEach { (a, b) -> assertTrue(abs(a - b) < 0.05f) }
        assertEquals(SongIdea.Water, SongIdea.plain(listOf("The river and the sea", "the river again", "down in the water")))
        assertNull(SongIdea.plain(listOf("The river", "is long")))
    }

    @Test
    fun theAiMaySayWhatTheSongIsAbout() {
        val reply = """{"acts": [{"line": 2, "act": "burn"}], "signs": [], "second": [], "idea": "water"}"""
        val d = assertNotNull(WordActRules.parse(reply, 5))
        assertEquals(SongIdea.Water, d.idea)
        assertEquals(d, WordActRules.decode(WordActRules.encode(d)))
        assertNull(WordActRules.parse(reply.replace("water", "none"), 5)!!.idea)
        val signed = d.copy(signs = mapOf(1 to ("empire" to Sign.entries.first())))
        assertEquals(signed, WordActRules.decode(WordActRules.encode(signed)))
        assertNull(WordActRules.decode("none/").idea)
    }

    @Test
    fun theLightAndTheRingsComeFromTheSongAlone() {
        (0L..160_000L step 20L).map { LightRules.at(it, shape.parts, 0f, 1f) }.zipWithNext().forEach { (a, b) -> assertTrue(abs(a.x - b.x) < 12f && abs(a.y - b.y) < 6f && b.z > 1.2f) }
        assertTrue(LightRules.at(40_000, shape.parts, 1f, 1f).hit > LightRules.at(20_000, shape.parts, 1f, 1f).hit)
        val kicks = List(100) { it * 400L }
        val rings = SoloRules.rings(10_100) { at -> kicks.lastOrNull { it <= at }?.let { at - it }?.takeIf { it <= SoloRules.RING_MS } }
        assertEquals(3, rings.size)
        assertTrue(rings.zipWithNext().all { (a, b) -> a < b } && rings.last() < SoloRules.REACH)
        val rest = FanartShowRules.scenes("", listOf(LyricLine(1_000, "One more boat"), LyricLine(40_000, "One more boat")), 60_000).first { it.kind == Kind.Rest }
        assertTrue(SoloRules.there(rest, 25_000) == 1f && SoloRules.there(rest, rest.inMs) == 0f && SoloRules.there(rest, rest.outMs) < 0.01f)
        assertNull(SoloRules.counted(rest, 20_000))
        assertEquals(1f, SoloRules.counted(rest, rest.outMs))
    }

    @Test
    fun wordsStandBehindTheGuitarOrBesideThem() {
        val face = Box(800f, 150f, 1_100f, 500f)
        val held = assertNotNull(InsideRules.of(face, listOf(face), 1_080f, { if (it.top > 400f) 0.5f else 0.6f }, { _, _ -> 0.2f }))
        assertTrue(held.depth in 0.6f..0.7f && held.box.top > face.bottom)
        val beside = assertNotNull(InsideRules.of(face, listOf(face), 1_080f, { if (it == face) 0.6f else 0.05f }, { _, _ -> 0f }))
        assertTrue(beside.depth < 0.6f && (beside.box.right < face.left + 60f || beside.box.left > face.right - 60f || beside.box.top >= face.bottom))
        // A wall as near as they are has no room between.
        assertNull(InsideRules.of(face, listOf(face), 1_080f, { 0.6f }, { _, _ -> 0f }))
    }

    @Test
    fun theDirectorLearns() {
        val c = Growth.of(shape)
        fun acts(taste: StageTaste) = FanartDirector.plan(scenes, SongShape(listOf(SongSection(0, 170_000, SectionKind.Verse))), extras = StageExtras(person = true, taste = taste)) { _, _ -> 4 }.acts
        val usual = acts(StageTaste())
        assertTrue(Act.Inside in usual && Act.Mouth in usual && Act.Orbit !in usual)
        val less = acts(StageTaste(mapOf("Inside" to -3, "Weight" to -3)))
        assertTrue(Act.Inside !in less && Act.Weight !in less && Act.Mouth in less)
        val more = acts(StageTaste(mapOf("Mouth" to 3)))
        assertTrue(more.count { it == Act.Mouth } > usual.count { it == Act.Mouth })
        assertEquals(usual, acts(StageTaste(mapOf("Orbit" to 3))))
        assertEquals(usual, acts(StageTaste(mapOf("Orbit" to -3))))
        assertTrue(!StageTaste(mapOf("Orbit" to 3)).takes(Act.Orbit, 0))
        assertTrue(c.size == 3)
        assertEquals(mapOf("Orbit" to 3), StageTaste.changed(mapOf("Orbit" to 3), "Orbit", 1))
        assertTrue(StageTaste.changed(mapOf("Orbit" to 1), "Orbit", -1).isEmpty())
        assertEquals(0f, StageTaste(mapOf(StageTaste.LIGHT to -3)).share(StageTaste.LIGHT))
        for (a in Act.entries) assertTrue(StageTaste.label(a.name).isNotBlank())
    }
}
