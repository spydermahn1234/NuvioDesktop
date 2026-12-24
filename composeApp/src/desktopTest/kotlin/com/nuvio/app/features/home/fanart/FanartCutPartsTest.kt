// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.skia.Bitmap

/** fork:fanart-look motion - a page made of parts that come and go, with the slash going over it. */
@OptIn(ExperimentalComposeUiApi::class)
class FanartCutPartsTest {
    private class OnThisThread : CoroutineDispatcher() {
        private val waiting = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { waiting.add(block) }
        fun run() { while (true) (waiting.poll() ?: return).run() }
    }

    private val thread = OnThisThread()
    private var clock = 0L
    private var place by mutableIntStateOf(0)
    private val cutter = FanartCutter()
    private lateinit var scope: CoroutineScope
    private val colours = listOf(Color.Red, Color.Green, Color.Blue)

    private fun ImageComposeScene.frames(count: Int, ms: Long = 40) = repeat(count) {
        thread.run()
        clock += ms * 1_000_000L
        render(clock).close()
        Thread.sleep(5)
    }

    /** The colour a third from the top at [x]: "r", "g", "b" or "." for the slash and what lies between. */
    private fun ImageComposeScene.at(vararg xs: Int): String {
        thread.run()
        val image = render(clock)
        val map = Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        image.close()
        return xs.joinToString("") { x ->
            when (map.getColor(x, 540) and 0xFFFFFF) { 0xFF0000 -> "r"; 0x00FF00 -> "g"; 0x0000FF -> "b"; else -> "." }
        }
    }

    private fun page() = ImageComposeScene(1920, 1080, Density(1f), coroutineContext = thread) {
        scope = rememberCoroutineScope()
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            colours.forEachIndexed { i, colour ->
                val on = place == i
                val fade = fanartAlpha(animateFloatAsState(if (on) 1f else 0f, tween(FanartMotion.FADE_MS), label = "part")).withCut(on, cutter)
                if (fade > 0f) Box(Modifier.fillMaxSize().alpha(fade).background(colour))
            }
            FanartCutLines(cutter)
        }
    }

    private fun ImageComposeScene.go(to: Int, dir: Int) {
        cutter.start(scope, FanartCutKind.Slash, dir, quick = true)
        place = to
        frames(2, ms = 1)
        Thread.sleep(80)
        frames(1, ms = 1)
    }

    @Test
    fun theSlashUncoversOnePartAndCoversTheOther() {
        val scene = page()
        try {
            scene.frames(5)
            assertEquals("rrr", scene.at(100, 960, 1800))
            scene.go(1, 1)
            scene.frames(9)
            // From the right, whole on both sides: nothing is half faded.
            assertEquals("r", scene.at(60))
            assertEquals("g", scene.at(1890))
            scene.frames(30)
            assertEquals("ggg", scene.at(100, 960, 1800))
        } finally {
            scene.close()
        }
    }

    @Test
    fun anotherSlashGoesOnFromWhatTheFirstHasUncovered() {
        val scene = page()
        try {
            scene.frames(5)
            scene.go(1, 1)
            scene.frames(9)
            // Back at once: from the left, over a page that is still red at the left and green at the right.
            scene.go(0, -1)
            assertEquals("r", scene.at(30))
            assertEquals("g", scene.at(1890))
            scene.frames(40)
            assertEquals("rrr", scene.at(100, 960, 1800))
        } finally {
            scene.close()
        }
    }

    @Test
    fun withoutASlashItFades() {
        val scene = page()
        try {
            scene.frames(5)
            place = 2
            scene.frames(3)
            assertEquals("...", scene.at(100, 960, 1800))
            scene.frames(20)
            assertTrue(scene.at(100, 960, 1800) == "bbb")
        } finally {
            scene.close()
        }
    }
}
