// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.music.visualiser.songShape
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.parts.PARTS_FRAME_MS
import com.nuvio.app.features.music.parts.SongParts
import java.io.File
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/** fork:lyric-show - the words as a show at 1920x1080, into build/test-screenshots (fanart_show_*.png). */
@OptIn(ExperimentalComposeUiApi::class)
class FanartShowRenderTest {
    /** Somebody green, as a head on shoulders, cut out of a grey picture. */
    private fun somebody(): StageCutout {
        val bitmap = Bitmap().apply { allocN32Pixels(960, 540) }
        fun inside(x: Int, y: Int) = hypot(x - 480f, y - 170f) < 90f || hypot((x - 480f) / 1.6f, y - 540f) < 230f
        for (y in 0 until 540) for (x in 0 until 960) bitmap.erase(if (inside(x, y)) 0xFF20A040.toInt() else 0, org.jetbrains.skia.IRect.makeXYWH(x, y, 1, 1))
        return StageCutout(bitmap.asComposeImageBitmap(), FloatArray(96 * 54) { if (inside(it % 96 * 10 + 5, it / 96 * 10 + 5)) 1f else 0f }, 96, 54, listOf(FanartShowRules.Box(0.43f, 0.2f, 0.57f, 0.46f)), 960, 540)
    }

    @Test
    fun theWordsAreRoundTheSingerAndTheChorusIsPink() {
        val hook = { at: Long -> listOf(LyricLine(at, "Hold the light"), LyricLine(at + 2_500, "until the harbour sings")) }
        val lines = listOf(LyricLine(4_000, "Morning came in on a borrowed tide"), LyricLine(8_000, "and nobody told the sea"), LyricLine(13_000, "Counting all the lamps along the wall")) +
            hook(20_000) + hook(25_000) + hook(30_000) + LyricLine(50_000, "One more boat")
        val position = mutableStateOf(0L)
        val cut = somebody()
        val held = ShowCutout().also { it.cut = cut }
        val scene = ImageComposeScene(1920, 1080, Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                LaunchedEffect(Unit) { held.alpha.snapTo(1f) }
                Box(Modifier.fillMaxSize().background(FanartInk.Dark)) { FanartShow("Last Boat Home", "", lines, 80_000, position, null, null, songShape(null, lines, 80_000), SongMemory.NEW, null, null, held, null, ShownPlace(), { 0.3f }, { 0f }, reduced = false) }
            }
        }
        fun shot(name: String, at: Long): Bitmap {
            position.value = at
            repeat(20) {
                scene.render(it * 50_000_000L).close()
                Thread.sleep(5)
            }
            val image = scene.render(3_000_000_000L)
            runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_show_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        }
        fun count(b: Bitmap, wanted: (r: Int, g: Int, b: Int) -> Boolean): Int {
            var n = 0
            for (y in 0 until 1080 step 4) for (x in 0 until 1920 step 4) b.getColor(x, y).let { if (wanted(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF)) n++ }
            return n
        }
        val pink = { r: Int, g: Int, b: Int -> r > 240 && g in 70..95 && b in 100..130 }
        // Beside the words, at the edge of the page.
        fun page(b: Bitmap) = b.getColor(12, 540).let { pink(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) }
        val light = { r: Int, g: Int, _: Int -> r > 225 && g > 225 }
        try {
            shot("title", 2_000)
            val early = shot("line_early", 4_200)
            val late = shot("line_late", 7_300)
            // The slash leaves its colour on the letters, and never on the page.
            assertTrue(count(late, pink) > count(early, pink) * 2, "the letters do not take the colour of the slash")
            assertTrue(!page(late), "a verse is pink")
            // Sample inside a word, even when estimated timings leave a gap between words.
            val came = FanartShowRules.scenes("Last Boat Home", lines, 80_000)
                .first { it.kind == FanartShowRules.Kind.Line }.words.single { it.text == "came" }
            val within = shot("line_within", came.fromMs + (came.toMs - came.fromMs) / 2)
            assertTrue(count(within, pink) > 0 && count(within, light) > 0, "the letter under the slash is not light")
            assertTrue(late.getColor(960, 330).let { (it shr 8 and 0xFF) > (it shr 16 and 0xFF) }, "nobody stands in the middle")
            assertTrue(shot("chorus", 27_000).let { page(it) && count(it, pink) > 30_000 }, "the chorus is not pink")
            assertTrue(FanartStageMemory.pink, "the gallery does not wait")
            // The next picture has nobody who can be cut out: it stays, also when somebody is found halfway.
            held.cut = null
            assertTrue(!page(shot("chorus_nobody", 27_000)), "an empty pink page")
            assertTrue(!FanartStageMemory.pink)
            held.cut = cut
            assertTrue(!page(shot("chorus_late", 27_100)), "it turned pink halfway")
            shot("rest", 40_000)
        } finally {
            scene.close()
        }
    }

    /** fork:the-band - the same line with a quiet voice and with a loud one, and the bass under it. */
    @Test
    fun theWordIsAsHeavyAsTheVoice() {
        val lines = listOf(LyricLine(4_000, "Hold on to me"), LyricLine(8_000, "all the way down"), LyricLine(13_000, "Counting all the lamps along the wall"))
        val frames = 20_000 / PARTS_FRAME_MS
        fun part(level: (Long) -> Int) = ByteArray(frames) { level(it * PARTS_FRAME_MS.toLong()).toByte() }
        // The voice is loud in every second word.
        val voice = part { if (it < 4_000) 0 else if (it / 600 % 2 == 0L) 60 else 220 }
        val parts = SongParts(frames, listOf(voice, part { 150 }, part { 180 }, part { 140 }), part { ((33 + it / 500 % 4 * 3) * 4).toInt() }, complete = true)
        val position = mutableStateOf(0L)
        val scene = ImageComposeScene(1920, 1080, Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                Box(Modifier.fillMaxSize().background(FanartInk.Dark)) { FanartShow("Last Boat Home", "", lines, 20_000, position, null, parts, songShape(null, lines, 20_000), SongMemory.NEW, null, null, ShowCutout(), null, ShownPlace(), { 0.3f }, { 0f }, reduced = false) }
            }
        }
        fun lightAt(name: String, at: Long): Int {
            position.value = at
            repeat(20) { scene.render(it * 50_000_000L).close(); Thread.sleep(5) }
            val image = scene.render(3_000_000_000L)
            runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_band_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            val b = Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
            var n = 0
            for (y in 150 until 640 step 4) for (x in 200 until 1700 step 4) b.getColor(x, y).let { if ((it shr 16 and 0xFF) > 225 && (it shr 8 and 0xFF) > 225) n++ }
            return n
        }
        try {
            val quiet = lightAt("quiet", 5_200)
            val loud = lightAt("loud", 5_650)
            assertTrue(quiet > 300, "no word: $quiet")
            assertTrue(loud > quiet * 1.5f, "the word is not heavier: $quiet and $loud")
            lightAt("rest", 1_000)
        } finally {
            scene.close()
        }
    }

    /** fork:two-voices, fork:it-remembers, fork:album-film - the pages that are no poster, one of each. */
    @Test
    fun theOtherPages() {
        fun say(at: Long, text: String, who: String) = LyricLine(at, text, singer = who)
        val lines = listOf(
            say(4_000, "I told you once", "v1"), say(7_000, "You never did", "v2"), say(10_000, "I kept the key", "v1"), say(13_000, "I changed the lock", "v2"), say(16_000, "Whose mouth is this", "v1000"),
            say(24_000, "Stay a while", "v1"), say(32_000, "Stay a while", "v1"), say(40_000, "Stay a while", "v1"), say(48_000, "Leave it at the door", "v1"),
        )
        val film = AlbumFilm(4, 10, follows = true, songs = List(10) { "x$it" to 150 + it * 20 })
        val shown = mutableStateOf(film)
        val ends = 55_400L
        val position = mutableStateOf(0L)
        val scene = ImageComposeScene(1920, 1080, Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                Box(Modifier.fillMaxSize().background(FanartInk.Dark)) { FanartShow("The door", "", lines, 60_000, position, null, null, songShape(null, lines, 60_000), SongMemory(41, emptyList()), shown.value, ends, ShowCutout(), null, ShownPlace(), { 0.3f }, { 0f }, reduced = false) }
            }
        }
        fun shot(name: String, at: Long): Bitmap {
            position.value = at
            repeat(20) { scene.render(it * 50_000_000L).close(); Thread.sleep(5) }
            val image = scene.render(3_000_000_000L)
            runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_pages_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        }
        fun pink(b: Bitmap, x: Int, y: Int) = b.getColor(x, y).let { (it shr 16 and 0xFF) > 240 && (it shr 8 and 0xFF) in 70..95 }
        try {
            shot("marks", 1_500)
            shot("first", 5_500).let { assertTrue(pink(it, 1_300, 60) && !pink(it, 1_800, 60), "the first voice has not the page") }
            shot("second", 8_500).let { assertTrue(pink(it, 100, 60) && !pink(it, 1_300, 60), "the second voice has not the page") }
            shot("both", 17_500)
            assertTrue(!pink(shot("over", 23_000), 5, 1_070), "the fight does not end")
            shot("loved", 41_800).let { assertTrue(pink(it, 20, 20) && pink(it, 1_900, 1_060), "the line has not its page") }
            shot("door", 57_000)
            shot("through", 59_500)
            shown.value = film.copy(number = 10, follows = false)
            shot("album", 58_800)
        } finally {
            scene.close()
        }
    }

    /** The actual Stage Canvas: the same position never reconstructs an old full-screen flash, and reduced motion stays dark. */
    @Test
    fun cinematicChorusAndReducedMotionAtTheSamePosition() {
        val lines = listOf(LyricLine(4_000, "A quiet shape"), LyricLine(8_000, "In the light"), LyricLine(12_000, "A second shape"), LyricLine(18_000, "One more light"))
        val shape = com.nuvio.app.features.music.visualiser.SongShape(listOf(
            com.nuvio.app.features.music.visualiser.SongSection(0, 12_000, com.nuvio.app.features.music.visualiser.SectionKind.Verse),
            com.nuvio.app.features.music.visualiser.SongSection(12_000, 24_000, com.nuvio.app.features.music.visualiser.SectionKind.Chorus),
            com.nuvio.app.features.music.visualiser.SongSection(24_000, 32_000, com.nuvio.app.features.music.visualiser.SectionKind.Outro),
        ), drops = listOf(12_000L))
        val position = mutableStateOf(0L)
        val reduced = mutableStateOf(false)
        val held = ShowCutout().also { it.cut = somebody() }
        val scene = ImageComposeScene(1920, 1080, Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                LaunchedEffect(Unit) { held.alpha.snapTo(1f) }
                Box(Modifier.fillMaxSize().background(FanartInk.Dark)) {
                    FanartShow("Cinema demo", "", lines, 32_000, position, null, null, shape, SongMemory.NEW,
                        null, null, held, null, ShownPlace(), { 0.3f }, { 0f }, reduced.value)
                }
            }
        }
        fun shot(label: String, at: Long): Boolean {
            position.value = at
            repeat(12) { scene.render(it * 50_000_000L).close(); Thread.sleep(5) }
            val image = scene.render(1_000_000_000L)
            return try {
                runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "stage_cinema_$label.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
                val bitmap = Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
                try { bitmap.getColor(12,540).let { (it shr 16 and 0xFF)>240 && (it shr 8 and 0xFF) in 70..95 } } finally { bitmap.close() }
            } finally { image.close() }
        }
        try {
            assertTrue(!shot("verse",8_000))
            assertTrue(shot("chorus",16_000))
            assertTrue(!shot("seek_verse",8_000))
            reduced.value = true
            assertTrue(!shot("reduced_chorus",16_000), "reduced motion must not animate the full-screen accent page")
        } finally { scene.close() }
    }

}
