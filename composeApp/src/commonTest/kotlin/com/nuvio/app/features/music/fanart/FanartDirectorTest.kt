// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:stage-director - which line does what, and that nothing is left behind by a seek. */
class FanartDirectorTest {
    private fun line(from: Long, held: Boolean = false) =
        Scene(Kind.Line, from - 300, from + 3_700, listOf(Word("hold", from, from + 500), Word("light", from + 500, if (held) from + 3_000 else from + 1_000, held)))

    private val verse = SongShape(listOf(SongSection(0, 90_000, SectionKind.Verse)))
    private fun song(n: Int, held: Set<Int> = emptySet()) = (0 until n).map { line(4_000L * it + 300, it in held) }

    @Test
    fun mostLinesStayThePoster() {
        val show = FanartDirector.plan(song(20), verse) { _, _ -> 4 }
        assertEquals(5, show.acts.count { it == Act.Weight })
        assertEquals(15, show.acts.count { it == Act.Poster })
        assertTrue(FanartDirector.plan(song(20), verse) { _, _ -> 0 }.acts.all { it == Act.Poster })
    }

    @Test
    fun onlyLongNotesOpenAWindowAndNotOneAfterAnother() {
        val show = FanartDirector.plan(song(20, held = setOf(1, 2, 3, 15)), verse) { _, _ -> 0 }
        assertEquals(listOf(1, 15), show.acts.indices.filter { show.acts[it] == Act.Window })
    }

    @Test
    fun aQuietPartKeepsTheReadablePoster() {
        val shape = SongShape(verse.parts, quiet = listOf(20_000L..33_000L))
        val show = FanartDirector.plan(song(20), shape) { _, _ -> 0 }
        assertTrue(show.acts.all { it == Act.Poster })
        assertFalse(show.describe().contains("fly"))
    }

    @Test
    fun stillSongsAndLegacyDirectionsCannotRestoreTheFlyThrough() {
        val shape = SongShape(listOf(SongSection(0, 20_000, SectionKind.Verse), SongSection(20_000, 80_000, SectionKind.Verse)), still = true)
        val show = FanartDirector.plan(song(20), shape, wishes = mapOf(6 to Act.Fly), extras = StageExtras(taste = StageTaste(mapOf("Fly" to 3)))) { _, _ -> 0 }
        assertFalse(show.acts.contains(Act.Fly))
        val legacy = FanartDirector.plan(song(20), shape, wishes = mapOf(6 to Act.Fly)) { _, _ -> 0 }
        assertTrue(legacy.acts.all { it == Act.Poster })
    }

    @Test
    fun aDropCutsOnlyWhatHasBeenSung() {
        val scenes = song(5)
        val sung = FanartDirector.plan(scenes, SongShape(verse.parts, drops = listOf(11_000L))) { _, _ -> 0 }.cuts.single()
        assertTrue(sung.whole)
        assertEquals(2, sung.scene)
        assertTrue(sung.endMs > sung.atMs)
        assertFalse(FanartDirector.plan(scenes, SongShape(verse.parts, drops = listOf(8_500L))) { _, _ -> 0 }.cuts.single().whole)
    }

    @Test
    fun aLongEndIsThePortrait() {
        val scenes = song(3) + Scene(Kind.Title, 12_000, 24_000, listOf(Word("x", 12_000, 12_000)))
        assertEquals(3, FanartDirector.plan(scenes, verse) { _, _ -> 0 }.portrait)
        assertNull(FanartDirector.plan(scenes.dropLast(1), verse) { _, _ -> 0 }.portrait)
        assertEquals(0f, FanartDirector.written(0f, 12_000), 0.01f)
        assertEquals(12_000f, FanartDirector.written(0.7f, 12_000), 1f)
        assertEquals(1f, FanartDirector.photo(1f))
    }

    @Test
    fun aWindowIsThereOnlyWhileItsNoteIs() {
        val w = Word("light", 1_000, 3_500, true)
        assertNull(FanartDirector.window(w, 4_000, 999))
        assertNull(FanartDirector.window(w, 4_000, 4_000))
        assertEquals(1f, assertNotNull(FanartDirector.window(w, 4_000, 2_000)).black)
        assertEquals(0f, FanartDirector.windowLight(w, 4_000, 1_050))
        assertEquals(1f, FanartDirector.windowLight(w, 4_000, 3_000))
        assertEquals(0f, FanartDirector.windowLight(w, 4_000, 5_000))
        assertEquals(0, FanartDirector.wayThrough("home"))
        assertNull(FanartDirector.wayThrough("so"))
    }

    @Test
    fun aLineDoesWhatItSaysButNotEveryLine() {
        val show = FanartDirector.plan(song(20), verse, mapOf(1 to Act.Burn, 2 to Act.Fall, 9 to Act.Whisper)) { _, _ -> 0 }
        assertEquals(mapOf(1 to Act.Burn, 9 to Act.Whisper), show.acts.withIndex().filter { it.value != Act.Poster }.associate { it.index to it.value })
    }

    @Test
    fun theAnswerIsReadAndKept() {
        val acts = WordActRules.parse("Here you are: {\"acts\": [{\"line\": 2, \"act\": \"burn\"}, {\"line\": 99, \"act\": \"fall\"}, {\"line\": 4, \"act\": \"explode\"}], \"second\": [3, \"4\", 77]}", 10)
        assertEquals(SongDirections(mapOf(1 to Act.Burn), setOf(2, 3)), acts)
        assertEquals(acts, WordActRules.decode(WordActRules.encode(acts!!)))
        assertEquals(SongDirections(), WordActRules.parse("{\"acts\": []}", 10))
        assertEquals(SongDirections(), WordActRules.decode(WordActRules.encode(SongDirections())))
        assertNull(WordActRules.parse("I cannot do that", 10))
        assertEquals(SongDirections(), WordActRules.decode(""))
        assertEquals(mapOf(1 to Act.Wet, 2 to Act.Rainbow), WordActRules.plain(listOf("low water", "Rain on the harbour", "rainbow", "brainwave")))
    }

    @Test
    fun aWhisperStaysOnThePage() {
        val cells = whisperCells(List(14) { 1.5f + it % 3 })
        assertTrue(cells.all { it.x >= 0f && it.x + it.width <= 1_920f })
        cells.groupBy { it.row }.values.forEach { row -> row.zipWithNext().forEach { (a, b) -> assertTrue(a.x + a.width < b.x) } }
    }

    @Test
    fun aDarkPictureIsSpreadOut() {
        val l = FanartDirector.levels(FloatArray(100) { 0.05f + it * 0.001f })
        assertTrue(l.first() < 0.06f && l.last() > 0.98f)
        assertTrue((0..500).all { FanartDirector.chance(it) in 0f..1f })
    }
}
