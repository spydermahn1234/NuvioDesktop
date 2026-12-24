// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartPalette
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** fork:fanart-look - Live TV's list and guide at 1920x1080, into build/test-screenshots (fanart_tv_*.png). */
@OptIn(ExperimentalComposeUiApi::class, androidx.compose.ui.InternalComposeUiApi::class)
class FanartTvRenderTest {
    private val minute = 60_000L
    private val base = 1_000_000L * 30 * minute
    private val now = base + 12 * minute
    private val names = listOf("Drama", "Comedy", "Sky Sports Main Event", "Classic", "World News", "Film Two", "Film Four", "Travel", "Junior")

    private fun render(name: String, content: @Composable () -> Unit): Bitmap {
        val scene = ImageComposeScene(width = 1920, height = 1080, density = Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) { content() }
        }
        try {
            // The fonts load on the first frames.
            repeat(20) {
                scene.render(it * 50_000_000L)
                Thread.sleep(10)
            }
            val image = scene.render(3_000_000_000L)
            runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_tv_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        } finally {
            scene.close()
        }
    }

    private fun count(bitmap: Bitmap, x: IntRange, y: IntRange, wanted: (r: Int, g: Int, b: Int) -> Boolean): Int {
        var n = 0
        for (py in y step 2) for (px in x step 2) bitmap.getColor(px, py).let { if (wanted(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF)) n++ }
        return n
    }

    private fun pink(bitmap: Bitmap, x: IntRange, y: IntRange) = count(bitmap, x, y) { r, g, b -> r > 230 && g < 120 && b < 150 }

    @Test
    fun theChannelInFocusIsTheHeavyOneAndTheFootHasItsProgress() {
        val shot = render("channels") {
            Box(Modifier.fillMaxSize().background(FanartInk.Dark)) {
                FanartTvList(
                    names.size, mutableFloatStateOf(4f), { FanartTvLine(it, "${101 + it}", names[it], "The Crossing", "until 20:15") },
                    asideAlways = true, onLine = {}, onLineSecondary = {}, modifier = Modifier.fillMaxSize(),
                )
                FanartTvFoot("Same ship, new passengers, old mistakes.", "20:15  Low Water", 0.5f, Modifier.fillMaxSize())
            }
        }
        fun lit(y: IntRange) = count(shot, 250..860, y) { r, g, b -> r > 150 && g > 150 && b > 150 }
        assertTrue(lit(460..540) > lit(540..620) * 3 / 2, "the channel in focus is not the heavy one")
        assertTrue(pink(shot, 870..930, 460..540) > 20, "no slash before the programme in focus")
        assertTrue(pink(shot, 870..930, 540..620) == 0, "a slash before another programme")
        assertTrue(pink(shot, 140..950, 1000..1024) > 1_000 && pink(shot, 1010..1860, 1000..1024) == 0, "the progress is not half")
    }

    @Test
    fun theGuideFramesTheProgrammeInFocusOnBothPages() {
        val slots = FanartTvRules.slots(
            listOf(IptvEpgEntry("The Crossing", base - 15 * minute, base + 45 * minute), IptvEpgEntry("Low Water", base + 45 * minute, base + 90 * minute)), now,
        )
        for (palette in listOf(FanartPalette.Oled, FanartPalette.Day)) {
            val shot = render(if (palette.light) "guide_light" else "guide_oled") {
                Box(Modifier.fillMaxSize().background(palette.page)) {
                    FanartTvGuide(
                        names.size, mutableFloatStateOf(1f), { FanartTvGuideRow(it, "${101 + it}", names[it], slots) }, focused = 1, slot = slots[1],
                        art = null, now = now, windowStart = base, palette = palette, onSlot = { _, _ -> }, onChannel = {}, onSecondary = {}, modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            // 45 minutes in, 45 long, on the second row: its frame, and nothing pink inside it.
            val left = FanartTvRules.LEFT + 45 * FanartTvRules.PX
            val top = (FanartTvRules.ROWS_TOP + FanartTvRules.ROW).toInt()
            assertTrue(pink(shot, left..left + 6, top..top + 238) > 300, "no frame at the left")
            assertTrue(pink(shot, left + 540 - 7..left + 540 - 1, top..top + 238) > 300, "no frame at the right")
            assertTrue(pink(shot, left + 20..left + 520, top + 20..top + 220) == 0, "pink inside the frame")
            // Now is 12 minutes in.
            assertTrue(pink(shot, FanartTvRules.LEFT..FanartTvRules.LEFT + 12 * FanartTvRules.PX, 220..236) > 300, "no pink up to now")
            assertTrue(pink(shot, FanartTvRules.LEFT + 12 * FanartTvRules.PX + 4..1860, 220..236) == 0, "pink after now")
        }
    }

    @Test
    fun theThreeListsLieBesideEachOtherAndTheSlashGoesTheWayOfTheKey() {
        val channels = names.mapIndexed { i, name -> IptvMergedChannel(listOf(IptvChannel(uid = i, key = "k$i", num = 101 + i, name = name, categoryId = "c"))) }
        val groups = listOf(FanartTvGroup("g1", "Favourites", channels), FanartTvGroup("g2", "United Kingdom", channels.take(4)))
        val programmes = listOf(IptvEpgEntry("The Crossing", base - 15 * minute, base + 45 * minute), IptvEpgEntry("Low Water", base + 45 * minute, base + 90 * minute))
        val watched = ArrayList<String>()
        val waiting = java.util.concurrent.ConcurrentLinkedQueue<Runnable>()
        val thread = object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { waiting.add(block) }
        }
        val light = FanartSettingsRepository.state.value.light
        FanartSettingsRepository.setLight(true)
        val scene = ImageComposeScene(1920, 1080, Density(1f), coroutineContext = thread) {
            FanartTv(
                groups, channels, { programmes }, { "" }, { _, _, _ -> emptyList() }, onWatch = { ch, _ -> watched += ch.primary.name }, onDoor = {},
                logoOf = { null }, peek = { null to true }, find = { null }, clock = { now },
            )
        }
        var time = 0L
        fun frames(count: Int) = repeat(count) {
            while (true) (waiting.poll() ?: break).run()
            time += 40_000_000L
            scene.render(time).close()
            Thread.sleep(8)
        }
        fun press(key: Key) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
            frames(1)
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
            frames(1)
        }
        fun still(name: String): Bitmap {
            val image = scene.render(time)
            File(File("build/test-screenshots").apply { mkdirs() }, "fanart_tv_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }.also { image.close() }
        }
        fun white(of: Bitmap, x: IntRange) = count(of, x, 960..1060) { r, g, b -> r > 200 && g > 200 && b > 200 }
        fun middle() { Thread.sleep(80); frames(8) }
        try {
            frames(30)
            press(Key.DirectionRight)
            middle()
            // The white guide comes in from the right, and the list is still there at the left of the slash.
            val half = still("cut_guide")
            assertTrue(white(half, 1700..1900) > 4_000, "the guide's page is not there at the right")
            assertTrue(white(half, 0..100) < 200, "the guide's page is at the left already")
            frames(25)
            val guide = still("after_cut")
            assertTrue(white(guide, 0..100) > 2_000 && pink(guide, 0..60, 0..1079) == 0, "the slash is still on the screen")
            press(Key.DirectionLeft)
            middle()
            assertTrue(white(still("cut_back"), 0..100) < 200, "the list does not come in from the left")
            frames(25)
            press(Key.Enter)
            assertTrue(watched == listOf("Drama"), "OK after two cuts did not play the channel: $watched")
        } finally {
            scene.close()
            FanartSettingsRepository.setLight(light)
        }
    }
}
