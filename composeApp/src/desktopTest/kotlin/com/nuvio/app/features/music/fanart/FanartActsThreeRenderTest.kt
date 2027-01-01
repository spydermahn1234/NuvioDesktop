// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.Density
import com.nuvio.app.core.ui.FirstDraws
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.parts.PARTS_FRAME_MS
import com.nuvio.app.features.music.parts.SongParts
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/** fork:third-act - every new page of the show, drawn by the show itself with somebody in the picture, on sheets (fanart_third_*.png). */
@OptIn(ExperimentalComposeUiApi::class)
class FanartActsThreeRenderTest {
    /** Somebody drawn: a head on shoulders with eyes and a mouth. */
    private val person = Bitmap().apply {
        allocN32Pixels(960, 540)
        fun inside(x: Int, y: Int) = hypot((x - 480f) / 0.8f, y - 180f) < 112f || hypot((x - 480f) / 1.7f, y - 560f) < 230f
        for (y in 0 until 540) for (x in 0 until 960) {
            val eye = hypot(x - 448f, y - 160f) < 9f || hypot(x - 512f, y - 160f) < 9f
            val lips = hypot((x - 480f) / 2.4f, y - 235f) < 9f
            erase(if (eye) 0xFF101010.toInt() else if (lips) 0xFFA03030.toInt() else if (inside(x, y)) (if (y < 300) 0xFFB98A66.toInt() else 0xFF3A4A66.toInt()) else 0, org.jetbrains.skia.IRect.makeXYWH(x, y, 1, 1))
        }
    }.asComposeImageBitmap()

    private fun somebody() = StageCutout(person, FloatArray(96 * 54) { i -> val x = i % 96 * 10 + 5; val y = i / 96 * 10 + 5; if (hypot((x - 480f) / 0.8f, y - 180f) < 112f || hypot((x - 480f) / 1.7f, y - 560f) < 230f) 1f else 0f }, 96, 54, listOf(FanartShowRules.Box(0.41f, 0.15f, 0.59f, 0.53f)), 960, 540)
        .also { it.mouth = Offset(0.5f, 235f / 540f) }

    private class Shot(val name: String, val lines: List<LyricLine>, val at: Long, val shape: SongShape = VERSE, val person: Boolean = true, val parts: SongParts? = null)

    private fun timed(at: Long, text: String, each: Long, who: String? = null) = LyricLine(at, text, text.split(' ').mapIndexed { i, w -> com.nuvio.app.features.music.TimedWord(at + i * each, at + (i + 1) * each, w) }, singer = who)

    private fun sheet(name: String, shots: List<Shot>, columns: Int = 3) {
        val out = BufferedImage(640 * columns, 360 * ((shots.size + columns - 1) / columns), BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics().apply { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC) }
        shots.forEachIndexed { i, s ->
            val position = mutableStateOf(s.at)
            val held = ShowCutout().also { if (s.person) it.cut = somebody() }
            val scene = ImageComposeScene(1280, 720, Density(1f)) {
                CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                    LaunchedEffect(Unit) { held.alpha.snapTo(1f) }
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF1B2A30))) {
                        FanartShow("", "", s.lines, 140_000, position, null, s.parts, s.shape, SongMemory.NEW, null, null, held, if (s.person) "art" else null, ShownPlace(), { 0.3f }, { 0f }, reduced = false)
                    }
                }
            }
            try {
                repeat(6) { scene.render(it * 50_000_000L).close(); Thread.sleep(8) }
                val image = ImageIO.read(scene.render(1_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes.inputStream())
                g.drawImage(image, i % columns * 640, i / columns * 360, 640, 360, null)
            } finally {
                scene.close()
            }
        }
        ImageIO.write(out, "png", File(File("build/test-screenshots").apply { mkdirs() }, "fanart_third_$name.png"))
    }

    private fun one(text: String, after: Long, person: Boolean = true) = Shot(text, listOf(LyricLine(4_000L, text), LyricLine(8_500L, "la")), 4_000L + after, person = person)

    @Test
    fun whatTheWordsSay() {
        sheet("meaning", listOf(
            one("Standing in the rain again", 3_000), one("So cold in the winter", 3_000), one("Lost in the dark tonight", 2_000),
            one("I remember yesterday so well", 2_600), one("Only you and me tonight", 1_200), one("Only you and me tonight", 4_000),
            one("One two three four go", 2_000), one("Stop it right there now", 700), one("Standing in the rain again", 3_000, person = false),
        ))
        val drawn = FirstDraws.lately(Long.MAX_VALUE / 2)
        // Night was intentionally retired with the moving light/shadow choreography.
        // Keep asserting every remaining word-driven treatment is actually drawn.
        for (a in listOf("Wet", "Freeze", "Old", "Mirror", "Count", "Stop")) assertTrue(a in drawn, "$a was not drawn: $drawn")
    }

    @Test
    fun withWhoeverIsThere() {
        // The verse has a line for them after a few others.
        val verse = List(24) { LyricLine(4_000L + it * 4_000L, "Every boat is coming home") }
        val scenes = FanartShowRules.scenes("", verse, 140_000)
        val acts = FanartDirector.plan(scenes, VERSE, extras = StageExtras(person = true)) { _, _ -> 0 }.acts
        fun first(a: FanartDirector.Act) = scenes[acts.indexOf(a).also { assertTrue(it >= 0, "$a is nowhere") }].words.first().fromMs
        val choruses = SongShape(listOf(SongSection(0, 20_000, SectionKind.Chorus), SongSection(20_000, 40_000, SectionKind.Verse), SongSection(40_000, 120_000, SectionKind.Chorus)))
        val end = FanartDirector.plan(scenes, choruses, extras = StageExtras(person = true, choruses = Growth.of(choruses))) { _, _ -> 0 }.acts
        assertTrue(FanartDirector.Act.Orbit !in acts && FanartDirector.Act.Orbit !in end)
        val fill = scenes[end.indexOf(FanartDirector.Act.Fill)].words.first().fromMs
        val poster = scenes[acts.indices.first { acts[it] == FanartDirector.Act.Poster && scenes[it].kind == FanartShowRules.Kind.Line }].words.first().fromMs
        sheet("person", listOf(
            Shot("poster", verse, poster + 600), Shot("poster", verse, poster + 2_000), Shot("poster", verse, poster + 3_200),
            Shot("mouth", verse, first(FanartDirector.Act.Mouth) + 120), Shot("mouth", verse, first(FanartDirector.Act.Mouth) + 1_000), Shot("mouth", verse, first(FanartDirector.Act.Mouth) + 3_000),
            Shot("fill", verse, fill + 900, choruses), Shot("fill", verse, fill + 3_300, choruses), Shot("grows", verse, 5_500, choruses),
        ))
    }

    @Test
    fun rapAndTheVoice() {
        val rap = listOf("Every little boat is coming home tonight", "Every man aboard is looking for a light", "Nobody is waiting when they reach the shore", "Nobody is singing like they did before").mapIndexed { i, t -> timed(4_000L + i * 1_700L, t, 200L) }
        val fast = listOf(timed(4_000, "Everybody gather over by the water", 230), LyricLine(9_000, "la"))
        // The second voice comes in once: no fight, but letters and a side of its own.
        val once = listOf(timed(4_000, "I told you once before", 500, "v1"), timed(11_000, "I heard it in the walls", 500, "v2"), timed(18_000, "All of it", 500, "v2"))
        val frames = 60_000 / PARTS_FRAME_MS
        fun part(level: (Long) -> Int) = ByteArray(frames) { level(it * PARTS_FRAME_MS.toLong()).toByte() }
        val parts = SongParts(frames, listOf(part { t -> if ((t - 4_000L).mod(1_600L) < 800) 90 else 230 }, part { 0 }, part { 0 }, part { 0 }), part { 0 }, complete = true)
        val verse = List(12) { timed(4_000L + it * 4_000L, "hold the light again", 800L) }
        val scenes = FanartShowRules.scenes("", verse, 140_000)
        val acts = FanartDirector.plan(scenes, VERSE, bandFrom = 0L, extras = StageExtras()) { _, _ -> 0 }.acts
        val force = scenes[acts.indexOf(FanartDirector.Act.Force).also { assertTrue(it >= 0) }].words.first().fromMs
        sheet("rap", listOf(
            Shot("rhyme", rap, 7_300), Shot("rhyme", rap, 10_700), Shot("rhyme alone", rap, 10_700, person = false),
            Shot("fast", fast, 4_120, person = false), Shot("fast", fast, 4_760), Shot("fast", fast, 5_500),
            Shot("talk", once, 7_300), Shot("talk", once, 13_200), Shot("force", verse, force + 3_100, person = false, parts = parts),
        ))
        val drawn = FirstDraws.lately(Long.MAX_VALUE / 2)
        for (a in listOf("Rapid", "Force")) assertTrue(a in drawn, "$a was not drawn: $drawn")
    }

    @Test
    fun theWordsPileUpAndBurst() {
        val lines = List(12) { timed(4_000L + it * 2_000L, listOf("Hold the light until the morning", "Nobody told the sea", "Every lamp along the wall")[it % 3], 250L) } + LyricLine(32_000, "One more boat")
        val shape = SongShape(VERSE.parts, drops = listOf(29_000L))
        sheet("pile", listOf(Shot("pile", lines, 12_300, shape), Shot("pile", lines, 28_300, shape), Shot("pile", lines, 28_800, shape, person = false), Shot("burst", lines, 29_150, shape), Shot("burst", lines, 29_500, shape), Shot("burst", lines, 30_000, shape)))
    }

    private companion object { val VERSE = SongShape(listOf(SongSection(0, 140_000, SectionKind.Verse))) }
}
