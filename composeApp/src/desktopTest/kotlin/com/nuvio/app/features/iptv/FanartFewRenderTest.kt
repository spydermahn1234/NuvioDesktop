// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.home.fanart.FanartPalette
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** fork:fanart-look - Fewer channels driven with the keys, into build/test-screenshots (fanart_few_*.png). */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FanartFewRenderTest {
    private val countries = listOf(Triple("GB", "UK", 2140), Triple("IE", "IE", 186), Triple("US", "US", 3960), Triple("FR", "FR", 905), Triple("ES", "ES", 820), Triple("DE", "DE", 780), Triple("none", "VIP", 1609))
    private val kinds = listOf("Entertainment", "Sports", "Movies", "News", "Kids", "Radio", "Hindi")
    private val content: IptvPlaylistContent
    private val regions = HashMap<String, String>()

    init {
        val categories = ArrayList<IptvCategory>()
        val channels = ArrayList<IptvChannel>()
        for ((region, mark, n) in countries) for ((k, kind) in kinds.withIndex()) {
            val id = "$region-$kind"
            categories += IptvCategory(id, "$mark | $kind")
            if (region != "none") regions[id] = region
            repeat(n / kinds.size + if (k < n % kinds.size) 1 else 0) { channels += IptvChannel(uid = channels.size + 1, key = "$id-$it", num = channels.size + 1, name = "$mark: $kind ${"One Two Three Four Five".split(' ')[it % 5]} ${it / 5 + 1}", categoryId = id) }
        }
        content = IptvPlaylistContent(IptvPlaylist(id = "p", type = IptvPlaylistType.M3u, name = "Test"), categories, channels)
    }

    private inner class Page(light: Boolean = false, read: Boolean = true) : AutoCloseable {
        val book = if (read) FewBook.of(content, regions) else null
        var answers by mutableStateOf(FewAnswers(setOf("GB", "IE"), null, setOf("Entertainment", "Sport", "Films", "News")))
        var place by mutableStateOf(FewPlace.Countries)
        var chosen by mutableStateOf(listOf(1, 2, 3, 5))
        var deed: FewDeed? = null
        private var at = 0L
        val scene = ImageComposeScene(1920, 1080, Density(1f)) {
            FanartFew(
                book, content.channels.size, answers, { answers = it }, place, { place = it },
                (1..12).map { FewChannel(it, "Channel $it") }, chosen, { chosen = it }, saved = true, palette = if (light) FanartPalette.Day else FanartPalette.Oled, onDeed = { deed = it },
            )
        }

        init { run() }

        fun run(frames: Int = 40) = repeat(frames) { at += 40_000_000L; scene.render(at); Thread.sleep(3) }
        fun press(keys: List<Key>) = keys.forEach {
            scene.sendKeyEvent(KeyEvent(it, KeyEventType.KeyDown))
            run(2)
            scene.sendKeyEvent(KeyEvent(it, KeyEventType.KeyUp))
            run(6)
        }
        fun save(name: String) {
            run()
            File(File("build/test-screenshots").apply { mkdirs() }, "fanart_few_$name.png").writeBytes(scene.render(at + 1).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
        override fun close() = scene.close()
    }

    @Test
    fun theKeysAnswerTheQuestions() = Page().use { page ->
        page.save("countries")
        // Down to the United Kingdom's neighbour in size and OK: the biggest country is first.
        val order = page.book!!.options(FewPlace.Countries, page.answers).map { it.id }
        assertEquals("US", order.first())
        page.press(listOf(Key.Enter))
        assertEquals(setOf("GB", "IE", "US"), page.answers.regions)
        page.press(listOf(Key.Enter))
        assertEquals(setOf("GB", "IE"), page.answers.regions)
        page.press(listOf(Key.DirectionRight))
        assertEquals(FewPlace.Languages, page.place)
        page.press(listOf(Key.DirectionDown, Key.Enter))
        assertEquals(setOf("en", "sa"), page.answers.languages)
        page.save("languages")
        page.press(listOf(Key.Enter, Key.DirectionRight, Key.DirectionDown))
        page.save("kinds")
        page.press(listOf(Key.Enter))
        assertEquals(setOf("Entertainment", "Films", "News"), page.answers.kinds)
        page.press(listOf(Key.Enter, Key.DirectionRight))
        page.press(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.Enter))
        assertEquals(listOf(1, 2, 3, 5, 4), page.chosen)
        page.save("ten")
        page.press(listOf(Key.DirectionRight))
        page.save("done")
        assertNull(page.deed)
        page.press(listOf(Key.Enter))
        assertEquals(FewDeed.Save, page.deed)
    }

    @Test
    fun backGoesOnePlaceAndThenLeavesWithoutSaving() = Page(light = true).use { page ->
        page.press(listOf(Key.DirectionLeft))
        assertEquals(FewPlace.Countries, page.place)
        page.press(listOf(Key.DirectionRight, Key.Escape))
        assertEquals(FewPlace.Countries, page.place)
        page.save("light")
        page.press(listOf(Key.Escape))
        assertEquals(FewDeed.Leave, page.deed)
    }

    @Test
    fun thePageStandsWhileThePlaylistIsRead() = Page(read = false).use { page ->
        page.press(listOf(Key.Enter, Key.DirectionDown))
        page.save("reading")
        assertEquals(setOf("GB", "IE"), page.answers.regions)
    }
}
