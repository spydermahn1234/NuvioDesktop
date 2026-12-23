package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:auditorium screen-light - the pure maths: grid, colours, level smoothing, flashes, the hall's and room's numbers. */
class AuditoriumScreenLightTest {

    private fun argb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun near(expected: Float, actual: Float, eps: Float = 0.01f, what: String = "") =
        assertTrue(abs(expected - actual) <= eps, "$what expected $expected, was $actual")

    /** A [w] x [h] picture: red on the left half, blue on the right. */
    private fun splitPicture(w: Int, h: Int): IntArray = IntArray(w * h) { i -> if (i % w < w / 2) argb(255, 0, 0) else argb(0, 0, 255) }

    private fun flat(r: Float, g: Float, b: Float): ScreenSample {
        val c = Rgb(r, g, b)
        return ScreenSample(c, c, c, ScreenLightRules.luma(c))
    }

    @Test
    fun aPictureBoilsDownToItsGrid() {
        val cells = ScreenLightRules.cells(splitPicture(60, 30), 60, 30)
        assertEquals(ScreenLightRules.COLS * ScreenLightRules.ROWS * 3, cells.size)
        // Columns 0..2 are red, 3..5 blue, on every row.
        for (row in 0 until ScreenLightRules.ROWS) for (col in 0 until ScreenLightRules.COLS) {
            val i = (row * ScreenLightRules.COLS + col) * 3
            if (col < 3) {
                near(1f, cells[i]); near(0f, cells[i + 2])
            } else {
                near(0f, cells[i]); near(1f, cells[i + 2])
            }
        }
        val s = ScreenLightRules.sample(cells)
        near(1f, s.left.r); near(0f, s.left.b)
        near(0f, s.right.r); near(1f, s.right.b)
        near(0.5f, s.average.r); near(0.5f, s.average.b)
        near(ScreenLightRules.luma(0.5f, 0f, 0.5f), s.luma)
    }

    @Test
    fun cellsAreAveragesNotPoints() {
        // A 6x3 picture of alternating black and white columns, at twice the grid: every cell is mid grey.
        val w = 12
        val h = 3
        val pic = IntArray(w * h) { i -> if (i % 2 == 0) argb(255, 255, 255) else argb(0, 0, 0) }
        val cells = ScreenLightRules.cells(pic, w, h)
        for (v in cells) near(0.5f, v)
    }

    @Test
    fun aBrokenPictureGivesBlackNotACrash() {
        val cells = ScreenLightRules.cells(IntArray(3), 10, 10)
        assertTrue(cells.all { it == 0f })
        assertEquals(0f, ScreenLightRules.sample(FloatArray(2)).luma)
    }

    @Test
    fun normalisingKeepsTheHueAndDarkPicturesLeanNeutral() {
        val red = ScreenLightRules.normalise(Rgb(0.4f, 0.1f, 0.1f))
        near(1f, red.r); near(0.25f, red.g); near(0.25f, red.b)
        // Pitch black has no hue: the hall's own neutral.
        assertEquals(Rgb.Neutral, ScreenLightRules.normalise(Rgb.Black))
        val nearBlack = ScreenLightRules.normalise(Rgb(0.01f, 0f, 0f))
        near(Rgb.Neutral.g, nearBlack.g, 0.02f, "near-black leans to neutral")
    }

    @Test
    fun desaturatingSoftensButKeepsTheBrightestChannelAtOne() {
        val soft = ScreenLightRules.desaturate(Rgb(1f, 0f, 0f), 0.35f)
        near(1f, max(soft.r, max(soft.g, soft.b)))
        assertTrue(soft.g > 0.05f && soft.b > 0.05f, "some white mixed in: $soft")
        assertTrue(soft.r > soft.g, "still red: $soft")
        // Nothing to desaturate in grey.
        val grey = ScreenLightRules.desaturate(Rgb(0.5f, 0.5f, 0.5f), 0.5f)
        near(1f, grey.r); near(1f, grey.g); near(1f, grey.b)
    }

    @Test
    fun levelMapsLuminanceToTheHallsScale() {
        near(0f, ScreenLightRules.levelOf(0f))
        near(1f, ScreenLightRules.levelOf(1f))
        near(1f, ScreenLightRules.levelOf(ScreenLightRules.NORMAL_LUMA))
        val typical = ScreenLightRules.levelOf(0.25f)
        assertTrue(typical in 0.5f..0.7f, "a typical trailer frame reads near the old look: $typical")
        assertEquals(0f, ScreenLightRules.levelOf(Float.NaN))
    }

    @Test
    fun theLevelRisesFastAndFallsSlowly() {
        val up = ScreenLightSmoother()
        up.feed(flat(0f, 0f, 0f), 0)
        up.feed(flat(0.3f, 0.3f, 0.3f), 1)
        val target = ScreenLightRules.levelOf(0.3f)
        val after150 = assertNotNull(up.at(151)).level
        // One time constant: ~63% of the way.
        near(0.63f * target, after150, 0.04f, "rise after 150 ms")

        val down = ScreenLightSmoother()
        down.feed(flat(0.3f, 0.3f, 0.3f), 0)
        down.feed(flat(0f, 0f, 0f), 1)
        val fell = target - assertNotNull(down.at(151)).level
        assertTrue(fell < 0.63f * target - 0.1f, "falls slower than it rises: fell $fell of $target")
        near(0f, assertNotNull(down.at(5_000)).level, 0.01f, "settles at black")
    }

    @Test
    fun aSuddenBrighteningFlashesAndDecays() {
        val s = ScreenLightSmoother()
        s.feed(flat(0.02f, 0.02f, 0.02f), 0)
        assertEquals(0f, assertNotNull(s.at(500)).flash, "a steady picture never flashes")
        s.feed(flat(1f, 0.9f, 0.8f), 500)
        val hit = assertNotNull(s.at(500)).flash
        assertTrue(hit > 0.5f, "a cut to white flashes: $hit")
        val later = assertNotNull(s.at(800)).flash
        near(hit * 0.37f, later, 0.04f, "decays over ~300 ms")
        assertEquals(0f, assertNotNull(s.at(3_000)).flash)
    }

    @Test
    fun theFirstPictureAndSlowChangesDoNotFlash() {
        val s = ScreenLightSmoother()
        assertNull(s.at(0), "nothing until the first picture")
        s.feed(flat(1f, 1f, 1f), 0)
        assertEquals(0f, assertNotNull(s.at(0)).flash, "the hall's first light is not a flash")
        val slow = ScreenLightSmoother()
        var t = 0L
        for (i in 0..20) {
            slow.feed(flat(i / 20f * 0.5f, i / 20f * 0.5f, i / 20f * 0.5f), t)
            t += 250
        }
        assertEquals(0f, assertNotNull(slow.at(t)).flash, "a slow fade up is not a flash")
    }

    @Test
    fun coloursFollowACutSmoothly() {
        val s = ScreenLightSmoother()
        s.feed(flat(0.5f, 0f, 0f), 0)
        s.feed(flat(0f, 0f, 0.5f), 1)
        val mid = assertNotNull(s.at(60)).average
        assertTrue(mid.r > 0.3f && mid.b > 0.1f, "half way, not a hard step: $mid")
        val done = assertNotNull(s.at(3_000)).average
        near(0f, done.r, 0.02f); near(1f, done.b, 0.02f)
    }

    @Test
    fun theHallsGainIsClampedAndMatchesTheOldLookAtTheDefault() {
        near(1f, ScreenGlowRules.of(ScreenLight.Default).gain, 0.02f, "default light = the old hall")
        assertEquals(ScreenGlowRules.MIN_GAIN, ScreenGlowRules.gainOf(0f, 0f), "never fully dark")
        assertEquals(ScreenGlowRules.MAX_GAIN, ScreenGlowRules.gainOf(1f, 1f), "never blown out")
        assertTrue(ScreenGlowRules.gainOf(0.4f, 0.8f) > ScreenGlowRules.gainOf(0.4f, 0f), "a flash lifts the hall")
        val dark = ScreenGlowRules.of(ScreenLight(Rgb.Neutral, Rgb.Neutral, Rgb.Neutral, 0.05f, 0f))
        assertTrue(dark.gain < 0.5f && dark.beamGain >= 0.6f, "a dark scene dims the hall: $dark")
    }

    @Test
    fun bouncedLightIsSoftAndASaturatedTintIsLifted() {
        val red = ScreenGlowRules.bounce(Rgb(1f, 0f, 0f), 0f)
        assertTrue(red.g > 0.05f, "never neon: $red")
        near(1f, max(red.r, max(red.g, red.b)))
        assertTrue(ScreenGlowRules.energyOf(red) > 1.2f, "a red spill is lifted")
        near(1f, ScreenGlowRules.energyOf(Rgb(1f, 1f, 1f)), 0.001f, "white is not")
        assertTrue(ScreenGlowRules.energyOf(Rgb.Black) <= ScreenGlowRules.MAX_LIFT)
        val flashed = ScreenGlowRules.bounce(Rgb(1f, 0f, 0f), 1f)
        assertTrue(flashed.g > red.g, "a flash turns the light whiter")
    }

    @Test
    fun theFollowerEasesButTakesAFlashAtOnce() {
        val f = ScreenGlowFollower()
        val dim = ScreenLight(Rgb.Neutral, Rgb.Neutral, Rgb.Neutral, 0.2f, 0f)
        f.follow(dim, 0f)
        val bright = ScreenLight(Rgb.Neutral, Rgb.Neutral, Rgb.Neutral, 0.9f, 0.8f)
        val next = f.follow(bright, 0.016f)
        assertTrue(next.level in 0.2f..0.5f, "one frame eases: ${next.level}")
        assertEquals(0.8f, next.flash, "a flash is not eased in")
        val later = f.follow(bright.copy(flash = 0f), 1f)
        assertTrue(later.level > 0.85f && later.flash < 0.05f, "caught up: $later")
    }

    @Test
    fun publishingSkipsInvisibleChanges() {
        val a = ScreenLight(Rgb(1f, 0.5f, 0.2f), Rgb.Neutral, Rgb.Neutral, 0.5f, 0f)
        assertTrue(a.sameAs(a.copy(level = 0.502f)))
        assertTrue(!a.sameAs(a.copy(level = 0.52f)))
        assertTrue(!a.sameAs(a.copy(average = Rgb(1f, 0.6f, 0.2f))))
    }

    @Test
    fun theRoomIsSlowNeverOffAndSoftened() {
        near(ScreenRoomRules.MIN_BRIGHTNESS, ScreenRoomRules.brightnessScale(0f))
        near(1f, ScreenRoomRules.brightnessScale(1f))
        val bulb = ScreenRoomRules.bulbColour(Rgb(0f, 0.6f, 0f))
        near(1f, bulb.g); assertTrue(bulb.r > 0.05f, "a little desaturated: $bulb")
        val room = ScreenRoomSmoother()
        val red = ScreenLight(Rgb(1f, 0f, 0f), Rgb.Neutral, Rgb.Neutral, 0.6f, 0f)
        val blue = ScreenLight(Rgb(0f, 0f, 1f), Rgb.Neutral, Rgb.Neutral, 0.6f, 0f)
        room.step(red, 0)
        val (afterCut, _) = room.step(blue, 500)
        assertTrue(afterCut.r > afterCut.b, "a cut barely moves the bulbs in half a second: $afterCut")
        val (settled, _) = room.step(blue, 20_000)
        assertTrue(settled.b > settled.r, "but they get there: $settled")
    }

    @Test
    fun aCardLightsTheHallWithItsPicture() {
        val art = ScreenSample(Rgb(0.6f, 0.3f, 0.1f), Rgb(0.8f, 0.2f, 0.1f), Rgb(0.1f, 0.2f, 0.7f), 0.4f)
        val open = ScreenLightRules.card(art, dark = 0f, shown = 1f)
        val dark = ScreenLightRules.card(art, dark = 0.62f, shown = 1f)
        val words = ScreenLightRules.card(art, dark = 0f, shown = 0f)
        // The colours are the picture's own; only the brightness follows the darkening.
        assertEquals(art.left, dark.left)
        assertEquals(art.right, dark.right)
        assertTrue(open.luma > dark.luma && dark.luma > words.luma && words.luma > 0f)
        assertEquals(1f, ScreenLightRules.card(art.copy(luma = 1f), 0f, 1f).luma)
    }

    @Test
    fun aCardNeverFlashes() {
        val s = ScreenLightSmoother()
        s.feed(ScreenSample(Rgb.Black, Rgb.Black, Rgb.Black, 0.02f), 0L)
        s.feed(ScreenSample(Rgb.Neutral, Rgb.Neutral, Rgb.Neutral, 0.9f), 1_000L, flashes = false)
        assertEquals(0f, s.at(1_010L)?.flash)
        assertTrue(s.at(3_000L)!!.level > 0.9f)
    }
}
