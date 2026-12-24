package com.nuvio.app.features.home.fanart

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.BroadcastFrameClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/** The numbers behind the look's movements (FanartGlide.kt, FanartCuts.kt). */
class FanartMotionTest {
    /** Runs [body] with a clock that [frame] moves on by one sixtieth of a second. */
    private fun clocked(body: suspend CoroutineScope.(frame: suspend () -> Unit) -> Unit) = runBlocking {
        val clock = BroadcastFrameClock()
        var now = 1_000_000_000L
        withContext(Dispatchers.Unconfined + clock) {
            body {
                now += 16_666_667L
                clock.sendFrame(now)
                yield()
            }
            coroutineContext.cancelChildren()
        }
    }

    @Test
    fun theSpringTakesTheSamePathAtAnyFrameRateAndNeverOvershoots() {
        fun after(seconds: Float, fps: Int): Float {
            var x = 0f
            var v = 0f
            repeat((seconds * fps).toInt()) {
                FanartSpring.step(x, v, 1f, FanartGlide.PULL, 1f / fps) { nx, nv -> x = nx; v = nv }
                assertTrue(x <= 1.0001f)
            }
            return x
        }
        assertEquals(after(0.2f, 60), after(0.2f, 240), 0.002f)
        assertTrue(after(0.5f, 60) > 0.995f)
    }

    @Test
    fun aHeldKeyIsOneMovement() = clocked { frame ->
        val glide = FanartGlide(0f)
        launch { glide.run() }
        var to = 0
        var slowest = Float.MAX_VALUE
        repeat(40) { i ->
            // A key repeat about every 33 ms.
            if (i % 2 == 0) glide.aim((++to).toFloat())
            val before = glide.value
            frame()
            if (i > 12) slowest = minOf(slowest, glide.value - before)
        }
        // It never slows down between two repeats: half a row a frame is the speed of the keys.
        assertTrue(slowest > 0.4f, "slowest step $slowest")
        repeat(60) { frame() }
        assertEquals(20f, glide.value)
        assertEquals(0f, glide.speed)
    }

    @Test
    fun rowsFurtherAwayFollowLater() = clocked { frame ->
        val glide = FanartGlide(0f)
        launch { glide.run() }
        assertEquals(0f, glide.ago(70f))
        glide.aim(1f)
        repeat(6) { frame() }
        assertTrue(glide.ago(70f) < glide.ago(20f) && glide.ago(20f) < glide.value)
        repeat(60) { frame() }
        assertEquals(1f, glide.ago(70f))
    }

    @Test
    fun theEndOfAListGivesAndComesBack() = clocked { frame ->
        val glide = FanartGlide(3f)
        launch { glide.run() }
        glide.kick(5f)
        repeat(4) { frame() }
        assertTrue(glide.value in 3.05f..3.4f, "gave ${glide.value}")
        repeat(60) { frame() }
        assertEquals(3f, glide.value)
    }

    @Test
    fun anAnimatableKeepsItsSpeedOnlyWhenTheOldMovementStillRuns() = clocked { frame ->
        val of = Animatable(0f)
        launch { of.animateTo(1f, fanartSpring()) }
        repeat(5) { frame() }
        val speed = of.velocity
        assertTrue(speed > 1f)
        launch { of.animateTo(2f, fanartSpring()) }
        val before = of.value
        frame()
        frame()
        assertTrue(of.value - before > speed / 60f * 0.8f)
    }

    @Test
    fun aCutBeginsAndEndsOffTheScreen() {
        for (dir in listOf(1, -1)) {
            val from = FanartCutRules.slashX(0f, dir, 1920f, 1080f)
            val to = FanartCutRules.slashX(1f, dir, 1920f, 1080f)
            assertEquals(if (dir > 0) 2220f else -300f, from, 0.5f)
            assertEquals(if (dir > 0) -300f else 2220f, to, 0.5f)
        }
        for (k in 0 until FanartCutRules.SLICES) {
            assertEquals(0f, FanartCutRules.slice(k, 0f, 1))
            assertEquals(1f, FanartCutRules.slice(k, 1f, -1))
        }
        assertEquals(0f, FanartCutRules.doors(0f, 1920f, 1080f))
        assertTrue(FanartCutRules.doors(1f, 1920f, 1080f) >= 1920f / 2f + 150f)
        for (kind in FanartCutKind.entries) {
            assertEquals(0f, FanartCutRules.shown(kind, 0f))
            assertEquals(1f, FanartCutRules.shown(kind, 1f))
        }
        assertEquals(0f, FanartCutRules.slashWidth(0f))
        assertEquals(0f, FanartCutRules.slashWidth(1f))
    }

    @Test
    fun theSlideshowTakesTurnsAndNeverUsesAKeysCut() {
        val turns = (0..5).map(FanartCutRules::gallery)
        assertEquals(turns.take(3), turns.drop(3))
        assertEquals(3, turns.toSet().size)
        assertTrue(FanartCutKind.Slash !in turns && FanartCutKind.Depth !in turns && FanartCutKind.Settle !in turns)
    }

    @Test
    fun aKeysCutIsForThePictureOnlyWhileItIsYoung() {
        val cutter = FanartCutter()
        cutter.plan(FanartCutKind.Depth, -1)
        val (run, own) = cutter.takePicture()
        assertEquals(FanartCutKind.Depth, run.kind)
        assertEquals(-1, run.dir)
        assertTrue(own)
        // The same title's next picture comes by itself, so it only fades.
        assertEquals(FanartCutKind.Settle, cutter.takePicture().first.kind)
    }

    @Test
    fun everyPartOfAPageHasTheSameSlashAndItWaitsOnlyForAPictureThatWasAskedFor() = clocked { frame ->
        val cutter = FanartCutter()
        assertEquals(null, cutter.takeWords())
        cutter.start(this, FanartCutKind.Slash, 1, quick = true)
        val run = cutter.takeWords()
        assertTrue(run != null && cutter.takeWords() === run)
        // No other picture: it goes on its way by itself, and words that come late are not part of it.
        kotlinx.coroutines.delay(90)
        repeat(20) { frame() }
        assertTrue(run!!.p > FanartCutRules.YOUNG, "still waiting at ${run.p}")
        assertEquals(null, cutter.takeWords())
        // A picture that comes only now has a cut of its own.
        val (late, own) = cutter.takePicture()
        assertEquals(FanartCutKind.Depth, late.kind)
        assertTrue(own)

        cutter.start(this, FanartCutKind.Slash, -1, quick = true)
        cutter.asked()
        kotlinx.coroutines.delay(70)
        repeat(3) { frame() }
        val (shared, alone) = cutter.takePicture()
        assertEquals(0f, shared.p)
        assertEquals(FanartCutKind.Slash, shared.kind)
        assertTrue(!alone)
        // A step through a list is no slash for the words.
        cutter.plan(FanartCutKind.Depth, 1)
        assertEquals(null, cutter.takeWords())
    }
}
