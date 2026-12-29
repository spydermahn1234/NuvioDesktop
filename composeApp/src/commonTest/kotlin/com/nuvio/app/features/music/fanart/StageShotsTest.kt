// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:shot-list, fork:song-rehearsal, fork:director-camera - which picture is there when, and that nothing changes under a line. */
class StageShotsTest {
    private fun line(i: Int, held: Boolean = false) = (4_000L * i + 300).let { t ->
        Scene(Kind.Line, t - 300, t + 3_700, listOf("we", "hold", "the").mapIndexed { n, w -> Word(w, t + n * 500, t + n * 500 + 500) } + Word("light", t + 1_500, t + if (held) 3_600 else 2_000, held))
    }
    private val scenes = List(40) { line(it) }
    private val shape = SongShape(
        listOf(SongSection(0, 32_000, SectionKind.Verse), SongSection(32_000, 52_000, SectionKind.Chorus), SongSection(52_000, 100_000, SectionKind.Verse), SongSection(100_000, 120_000, SectionKind.Chorus), SongSection(120_000, 160_000, SectionKind.Verse)),
    )
    private fun facts(person: Boolean, high: Float, light: Float) = PictureFacts(person, if (high > 0f) listOf(Box(0.4f, 0.2f, 0.4f + high * 0.4f, 0.2f + high)) else emptyList(), light, if (person) 0.3f else 0f, 1600, 900)
    private val arts = listOf("view", "dark", "band", "near", "bright", "stage")
    private val looks = mapOf("view" to facts(false, 0f, 0.5f), "dark" to facts(true, 0.1f, 0.05f), "band" to facts(true, 0.09f, 0.4f), "near" to facts(true, 0.45f, 0.5f), "bright" to facts(true, 0.12f, 0.9f), "stage" to facts(false, 0f, 0.3f))
    private fun plan(says: Map<Int, Act> = emptyMap(), of: List<String> = arts, s: SongShape = shape, first: String = "view") = assertNotNull(ShotRules.plan(scenes, s, of, first, looks, says))

    @Test
    fun aPictureChangesBetweenTwoLinesAndNeverInsideAChorus() {
        val shots = plan().shots
        assertEquals("view", shots.first().url)
        assertTrue(shots.size >= 5, "$shots")
        for (s in shots.drop(1)) assertTrue(scenes.any { it.inMs - s.fromMs in listOf(ShotRules.LEAD_MS, ShotRules.CHORUS_LEAD_MS) }, "$s")
        shots.zipWithNext().forEach { (a, b) -> assertTrue(a.url != b.url && b.fromMs - a.fromMs >= ShotRules.APART_MS, "$a $b") }
        assertTrue(shots.none { it.fromMs in 32_000..50_000L || it.fromMs in 100_000..118_000L }, "$shots")
        assertEquals(plan().shots, shots)
    }

    @Test
    fun theLastChorusHasTheCloseUpAndEachChorusSomebody() {
        val list = plan()
        assertEquals("near", list.at(105_000)!!.url)
        assertTrue(looks[list.at(40_000)!!.url]!!.person)
        assertTrue(list.shots.none { it.url == "near" && it.fromMs < 90_000 }, "${list.shots}")
    }

    @Test
    fun theWordsChooseDarkOrBright() {
        val part = { shots: ShotList -> looks[shots.at(56_000)!!.url]!!.light }
        val dark = part(plan(mapOf(14 to Act.Night, 16 to Act.Freeze)))
        // The brightest one may stand in the chorus beside it, and is not there twice in a row.
        val bright = part(plan(mapOf(14 to Act.Burn, 16 to Act.Jump)))
        assertTrue(dark <= 0.3f && bright > dark, "$dark $bright")
    }

    @Test
    fun aDropBringsAPictureOfItsOwn() {
        val shots = plan(s = SongShape(listOf(SongSection(0, 160_000, SectionKind.Verse)), drops = listOf(61_500L))).shots
        assertTrue(shots.any { it.fromMs == 61_500L - ShotRules.LEAD_MS && it.why == "drop" }, "$shots")
    }

    @Test
    fun oneOrTwoPicturesAreNoTrouble() {
        assertNull(ShotRules.plan(scenes, shape, listOf("view"), "view", looks))
        val two = plan(of = listOf("view", "band")).shots
        two.zipWithNext().forEach { (a, b) -> assertTrue(a.url != b.url) }
        // Nobody has looked at any of them yet: the gallery's own order.
        val blind = assertNotNull(ShotRules.plan(scenes, shape, arts, "dark", emptyMap()))
        assertTrue(blind.shots.map { it.url }.toSet().size >= 4, "${blind.shots}")
    }

    @Test
    fun aBetterPlanWaitsForTheNextChange() {
        val old = assertNotNull(ShotRules.plan(scenes, shape, arts, "view", emptyMap()))
        val fresh = plan()
        val joined = assertNotNull(ShotRules.join(old, fresh, 60_000, arts))
        for (ms in 0L..62_000L step 500) assertEquals(old.at(ms)!!.url, joined.at(ms)!!.url)
        assertEquals("near", joined.at(105_000)!!.url)
        // A picture that is left out goes at once, whatever was planned.
        val gone = old.at(60_000)!!.url
        assertFalse(assertNotNull(ShotRules.join(old, plan(of = arts - gone, first = (arts - gone).first()), 60_000, arts - gone)).shots.any { it.url == gone })
    }

    @Test
    fun aLineForAFaceIsOnlyGivenToAPictureWithOne() {
        val list = plan()
        val extras = StageExtras(person = true, choruses = Growth.of(shape), shots = list, looks = looks)
        val acts = FanartDirector.plan(scenes, shape, extras = extras) { _, _ -> 0 }.acts
        val with = scenes.indices.filter { acts[it] in FanartDirector.PERSON }
        assertTrue(with.isNotEmpty())
        for (i in with) {
            val shot = list.at(scenes[i].inMs)!!
            assertTrue(looks[shot.url]!!.allows(acts[i]) && (shot.fromMs == 0L || scenes[i].inMs - shot.fromMs >= ShotRules.SETTLED_MS), "${acts[i]} on $shot")
        }
        val empty = mapOf("view" to looks["view"]!!, "stage" to looks["stage"]!!)
        val none = StageExtras(person = true, choruses = Growth.of(shape), shots = ShotRules.plan(scenes, shape, empty.keys.toList(), "view", empty), looks = empty)
        assertTrue(FanartDirector.plan(scenes, shape, extras = none) { _, _ -> 0 }.acts.none { it in FanartDirector.PERSON })
    }

    @Test
    fun theLinesYouReadStayAsTheyWerePlanned() {
        val old = FanartDirector.Show(List(40) { Act.Poster }, emptyList(), null)
        val fresh = FanartDirector.Show(List(40) { if (it in 12..15) Act.Rhyme else Act.Wave }, listOf(FanartDirector.Cut(20_000, 20_500, 5, true), FanartDirector.Cut(80_000, 80_500, 20, true)), null)
        // In the first verse; the chorus begins with line 8.
        val from = PlanRules.from(scenes, shape, 10_000)
        assertEquals(8, from)
        val show = PlanRules.join(old, fresh, scenes, from)
        assertTrue(show.acts.take(8).all { it == Act.Poster } && show.acts[8] == Act.Wave)
        assertEquals(listOf(20), show.cuts.map { it.scene })
        // A page of four lines is not cut in two.
        val rhyme = PlanRules.join(old, fresh, scenes, 14)
        assertTrue(rhyme.acts.take(16).all { it == Act.Poster } && rhyme.acts[16] == Act.Wave)
        assertEquals(0, PlanRules.from(listOf(Scene(Kind.Title, 0, 9_000, emptyList())) + scenes.drop(3), shape, 2_000))
    }

    @Test
    fun whatIsKeptOfAPictureComesBack() {
        for (f in looks.values) {
            val back = assertNotNull(PictureFacts.decode(f.encode()))
            assertEquals(f.person, back.person)
            assertEquals(f.faces.size, back.faces.size)
            assertTrue(abs(f.light - back.light) < 0.002f && abs(f.close - back.close) < 0.002f)
        }
        assertNull(PictureFacts.decode("nonsense"))
        assertTrue(looks["near"]!!.allows(Act.Mouth) && !looks["band"]!!.allows(Act.Mouth) && looks["band"]!!.allows(Act.Fill) && !looks["view"]!!.allows(Act.Fill))
    }

    @Test
    fun theCameraGoesInOnALongNoteAndIsThrownBackByADrop() {
        val song = SongShape(shape.parts, drops = listOf(80_000L), builds = listOf(74_000L..80_000L))
        val lines = List(40) { line(it, held = it == 4 || it == 5) }
        val moves = CameraRules.moves(lines, song)
        // Line 5 is too soon after line 4.
        assertEquals(2, moves.size)
        fun at(ms: Long) = CameraRules.at(StageCamera.at(song.parts, ms), moves, song.drops, ms, 100f, -50f)
        fun usual(ms: Long) = StageCamera.at(song.parts, ms).push
        assertEquals(usual(19_900) + CameraRules.NOTE_DEPTH, at(19_900).push, 0.005f)
        assertTrue(at(79_900).push > usual(79_900) + 0.14f && at(80_500).push < 0.03f, "${at(79_900)} ${at(80_500)}")
        assertEquals(usual(90_000), at(90_000).push, 0.001f)
        // Quick, but never a jump, and never out of the picture.
        (0L..159_000L step 16L).map(::at).zipWithNext().forEach { (a, b) -> assertTrue(abs(a.push - b.push) < 0.02f && b.push in 0f..0.3f, "$a $b") }
    }
}
