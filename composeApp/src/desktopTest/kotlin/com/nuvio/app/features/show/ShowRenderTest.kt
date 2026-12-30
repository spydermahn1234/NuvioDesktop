// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.tonight.TonightKey
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat

/** fork:the-show - every page and every way between them, drawn. Look at build/test-screenshots/show_*.png after a change. */
@OptIn(ExperimentalComposeUiApi::class)
class ShowRenderTest {
    private val pictures = runBlocking { BUNDLED.mapNotNull { n -> bundled(n)?.let { n to it } }.toMap() }
    private val films = listOf("The Ferry" to "ferry", "Harbour Town" to "harbour", "Northbound" to "north", "Cold Signal" to "signal", "The House in the Pines" to "pines").map { (n, p) -> ShowTitle(n, "show/$p-back", false) }

    private inner class Page(val s: ShowFixture, val full: Boolean, val calm: Boolean = false, w: Int = 1920, high: Int = 1080) {
        var beat = 0f
        private val see = if (full) ShowSee(pictures, films, films.reversed().map { ShowTitle(it.name, it.art, true) }, 4_210, 23 * 60 + 30, true, 21 * 60 + 14, 100) else ShowSee(pictures, nowMinute = 21 * 60 + 14)
        private val scene = ImageComposeScene(w, high, Density(w / 1920f)) { ShowScreen(s.desk, s.hands, { see }, { beat }, { s.now }, calm, covered = false) }
        private var nanos = 0L
        fun shot(name: String) {
            var image = scene.render(nanos)
            repeat(3) { nanos += 16_000_000; s.now += 1; image = scene.render(nanos) }
            File("build/test-screenshots").apply { mkdirs() }.resolve("show_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
        /** Long enough for what moves to its place. */
        fun run(ms: Long) { repeat((ms / 50).toInt()) { s.now += 50; nanos += 50_000_000; scene.render(nanos) } }
        fun close() = scene.close()
    }

    @Test
    fun theTrailer() {
        assertTrue(pictures.size == BUNDLED.size, "missing: ${BUNDLED - pictures.keys}")
        val s = ShowFixture(ShowFixture.PRO)
        s.desk.openNews()
        val p = Page(s, true)
        s.now += 350; p.shot("00_open")
        s.now += 800; p.run(100)
        val c = ShowCuts(ShowItem.entries.size)
        listOf(1f, 2.3f, 3.2f, 6.2f, 7.6f, 8.9f, 10.25f, 11.2f, 12.3f, 15f, 17f, 21f, c.build + 0.4f, c.build + 2.6f, c.rest + 1.2f, c.drop + 0.5f, c.drop + 3f, c.drop + 5f).forEachIndexed { i, b -> p.beat = b; p.shot("trailer_%02d".format(i)) }
        p.close()
    }

    @Test
    fun theScenes() {
        val s = ShowFixture(ShowFixture.PRO)
        s.desk.openNews(all = true)
        val p = Page(s, true)
        p.run(900)
        s.desk.key(TonightKey.Ok)
        var i = 0
        while (true) {
            val scene = s.desk.pages[s.desk.at] as? ShowPage.Scene ?: break
            val n = "scene_${i}_${scene.item.name.lowercase()}"
            if (i < 3) for (ms in listOf(420L, 600L, 500L)) { p.run(ms); p.shot("${n}_way${s.now % 100_000}") }
            p.run(5_000); p.shot("${n}_a")
            if (!scene.item.ready) { s.desk.key(TonightKey.Ok); p.run(400); p.shot("${n}_b"); p.run(2_800); p.shot("${n}_c") }
            s.desk.next(ShowWayKind.Letters)
            i++
        }
        p.run(1_300); p.shot("reveal_way")
        p.run(4_500); p.shot("reveal")
        s.desk.key(TonightKey.Ok); p.run(500); p.shot("doors")
        p.close()
    }

    @Test
    fun theSetup() {
        val s = ShowFixture(ShowFacts(fresh = true, playlists = 1))
        s.desk.openSetup()
        val p = Page(s, true)
        p.run(2_000); p.shot("setup_0_list")
        for (v in listOf("low", "strip", "grid", "billboard")) { s.desk.key(TonightKey.Right); p.run(900); p.shot("setup_0_$v") }
        s.desk.key(TonightKey.Ok); p.run(3_000); p.shot("setup_1_colour")
        s.desk.key(TonightKey.Right); s.desk.key(TonightKey.Right); p.run(900); p.shot("setup_1_colour2")
        s.desk.key(TonightKey.Ok); p.run(3_000); p.shot("setup_2_places")
        repeat(3) { s.desk.key(TonightKey.Right) }; p.run(900); p.shot("setup_2_youtube")
        s.desk.key(TonightKey.Down); s.desk.key(TonightKey.Ok); p.run(3_000); p.shot("setup_3_links")
        s.desk.key(TonightKey.Down); p.run(700); p.shot("setup_3_links2")
        while (s.desk.word < 0) s.desk.key(TonightKey.Down)
        p.run(500); p.shot("setup_3_foot")
        s.desk.key(TonightKey.Ok); p.run(3_000); p.shot("setup_4_film")
        p.close()
        // Somebody with nothing yet: no pictures of their own.
        val e = ShowFixture(ShowFacts(fresh = true))
        e.desk.openSetup()
        val q = Page(e, false)
        q.run(2_000); q.shot("setup_empty")
        q.close()
    }

    @Test
    fun colourPickerSleepsAndWakesWhenSelectionChanges() {
        val fixture = ShowFixture(ShowFacts(fresh = true))
        fixture.desk.openSetup()
        fixture.pass(800)
        fixture.key(TonightKey.Ok)
        var clockReads = 0
        val scene = ImageComposeScene(1280, 720, Density(1f)) {
            ShowScreen(fixture.desk, fixture.hands, { ShowSee(emptyMap()) }, { 0f },
                { clockReads++; fixture.now }, calm = false, covered = false)
        }
        var nanos = 0L
        fun run(frames: Int) {
            repeat(frames) {
                fixture.now += 16
                nanos += 16_000_000
                scene.render(nanos).close()
            }
        }
        try {
            run(160)
            val settled = clockReads
            run(120)
            kotlin.test.assertEquals(settled, clockReads, "the settled page is not polling")
            fixture.desk.key(TonightKey.Right)
            run(12)
            assertTrue(clockReads > settled, "selecting another colour wakes the clock")
            run(180)
            val settledAgain = clockReads
            run(120)
            kotlin.test.assertEquals(settledAgain, clockReads)
            fixture.desk.key(TonightKey.Ok)
            run(160)
            assertTrue(clockReads > settledAgain, "going to the next page wakes the clock")
        } finally {
            scene.close()
        }
    }

    @Test
    fun otherScreens() {
        for ((name, w, h) in listOf(Triple("wide", 2560, 1080), Triple("tall", 1280, 960))) {
            val s = ShowFixture(ShowFixture.PRO)
            s.desk.openNews(); s.pass(800); s.desk.key(TonightKey.Ok); s.pass(3_000); s.desk.key(TonightKey.Ok)
            val p = Page(s, true, w = w, high = h)
            p.run(3_000); p.shot("screen_$name")
            p.close()
        }
        val s = ShowFixture(ShowFixture.PRO)
        s.desk.openNews()
        val p = Page(s, true, calm = true)
        p.run(200); p.shot("calm")
        p.close()
    }
}
