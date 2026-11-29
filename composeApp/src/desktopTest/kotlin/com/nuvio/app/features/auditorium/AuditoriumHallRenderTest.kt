package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * fork:auditorium - the hall at 1920x1080 for every theme at three moments, saved to build/test-screenshots (the
 * screen gallery CI collects) for review: lights up with the curtains closed, settled, and mid-glide. No network in
 * tests, so the screen shows the title card (artUrl = null).
 *
 * fork:auditorium crowd - and the hall with people in it ([crowdMoments]): the doors filling with the lights up, the
 * tall one blocking the screen's bottom once settled, a packed Palace, people leaving after the closing, and the rule
 * that nobody is ever drawn over the screen while the pre-show's video plays.
 */
@OptIn(ExperimentalComposeUiApi::class)
class AuditoriumHallRenderTest {

    private val width = 1920
    private val height = 1080

    private fun render(
        theme: AuditoriumTheme,
        frame: AuditoriumFrame,
        name: String,
        crowd: CrowdScene? = null,
        seat: SeatChoice? = null, // fork:auditorium seat
    ): Bitmap {
        val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            AuditoriumHall(frame = frame, theme = theme, title = "The Grand Budapest Hotel", artUrl = null, crowd = crowd, seat = seat)
        }
        try {
            scene.render(0L)
            // A second frame so the hall's clock has ticked (dust, grain and stars have moved on).
            val image = scene.render(1_500_000_000L)
            runCatching {
                val dir = File("build/test-screenshots").apply { mkdirs() }
                val data = image.encodeToData(EncodedImageFormat.PNG) ?: error("encode failed")
                File(dir, name).writeBytes(data.bytes)
            }
            return Bitmap().apply {
                allocN32Pixels(image.width, image.height)
                image.readPixels(this)
            }
        } finally {
            scene.close()
        }
    }

    private fun luma(argb: Int): Int {
        val r = argb shr 16 and 0xFF
        val g = argb shr 8 and 0xFF
        val b = argb and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }

    @Test
    fun rendersEveryThemeAtThreeMoments() {
        val moments = listOf(
            "lightsup" to AuditoriumRules.openingFrame(500, AuditoriumLength.Normal),
            "settled" to AuditoriumRules.openingFrame(6000, AuditoriumLength.Normal),
            "glide" to AuditoriumRules.glideFrame(800, AuditoriumLength.Normal),
        )
        for (theme in AuditoriumTheme.entries) {
            for ((moment, frame) in moments) {
                val bitmap = render(theme, frame, "auditorium_${theme.name.lowercase()}_$moment.png")
                if (moment != "settled") continue
                // The settled hall must not be black: the title card is on the screen and the screen lights the room.
                var lit = 0
                var total = 0
                var brightest = 0
                for (y in 0 until height step 8) for (x in 0 until width step 8) {
                    val l = luma(bitmap.getColor(x, y))
                    if (l > 10) lit++
                    if (l > brightest) brightest = l
                    total++
                }
                assertTrue(brightest > 60, "$theme settled: brightest sample is only $brightest")
                assertTrue(lit > total / 20, "$theme settled: only $lit of $total samples are above black")
                // The screen's centre shows the card, not black.
                val screen = AuditoriumRules.seatScreen(width.toFloat(), height.toFloat())
                val cx = screen.centerX.toInt()
                val cy = screen.centerY.toInt()
                val centre = (-40..40 step 4).sumOf { dx -> (-20..20 step 4).sumOf { dy -> luma(bitmap.getColor(cx + dx, cy + dy)) } }
                assertTrue(centre > 0, "$theme settled: the screen's centre is black")
            }
        }
    }

    // ---- fork:auditorium crowd ----

    private val facts = CrowdFacts(popularity = 85.0, voteCount = 12_000, releaseYear = 2014, afterCredits = false)

    private fun scene(size: CrowdSize, moment: CrowdMoment, obstruct: Boolean = true): CrowdScene =
        CrowdScene(size = size, seed = 1984, facts = facts, obstruct = obstruct, length = AuditoriumLength.Normal, moment = moment)

    /** The doors phase as the gate holds it: the hall fully shown, lights up, curtains closed, no picture. */
    private val doorsFrame = AuditoriumFrame(fade = 1f, houseLights = 1f, curtain = 0f, beam = 0f, camera = 0f, picture = 0f)

    @Test
    fun rendersTheCrowd() {
        val settled = AuditoriumRules.openingFrame(6000, AuditoriumLength.Normal)
        val closing = AuditoriumRules.closingFrame(4300, AuditoriumLength.Normal)
        val cases = listOf(
            Triple(
                "auditorium_crowd_modern_doors.png", AuditoriumTheme.Modern to doorsFrame,
                scene(CrowdSize.Busy, CrowdMoment(CrowdPhase.Doors, CrowdRules.DOORS_MS / 2, 7f, 1f, videoOnScreen = false)),
            ),
            Triple(
                "auditorium_crowd_modern_blocked.png", AuditoriumTheme.Modern to settled,
                scene(CrowdSize.Packed, CrowdMoment(CrowdPhase.Opening, 1_000, 20f, settled.houseLights, videoOnScreen = false)),
            ),
            Triple(
                "auditorium_crowd_palace_packed.png", AuditoriumTheme.Palace to doorsFrame,
                scene(CrowdSize.SoldOut, CrowdMoment(CrowdPhase.Doors, CrowdRules.DOORS_MS, 14f, 1f, videoOnScreen = false)),
            ),
            Triple(
                "auditorium_crowd_modern_leaving.png", AuditoriumTheme.Modern to closing,
                scene(CrowdSize.Busy, CrowdMoment(CrowdPhase.Closing, 4300 + CrowdRules.CLOSING_LINGER_MS / 2, 40f, closing.houseLights, videoOnScreen = false)),
            ),
        )
        for ((name, hall, crowd) in cases) {
            val (theme, frame) = hall
            val bitmap = render(theme, frame, name, crowd)
            // Still a lit hall, not a black or blown-out frame.
            var brightest = 0
            for (y in 0 until height step 16) for (x in 0 until width step 16) brightest = maxOf(brightest, luma(bitmap.getColor(x, y)))
            assertTrue(brightest > 40, "$name: brightest sample is only $brightest")
        }
    }

    @Test
    fun theTallOneBlocksTheScreenUntilTheVideoStarts() {
        val settled = AuditoriumRules.openingFrame(6000, AuditoriumLength.Normal)
        val screen = AuditoriumRules.seatScreen(width.toFloat(), height.toFloat())
        val empty = render(AuditoriumTheme.Modern, settled, "auditorium_crowd_modern_empty.png")
        // Early in the opening: the tall one still sits up (they slouch down by the time it settles).
        val blocked = render(
            AuditoriumTheme.Modern, settled, "auditorium_crowd_modern_tall.png",
            scene(CrowdSize.Packed, CrowdMoment(CrowdPhase.Opening, 1_000, 20f, settled.houseLights, videoOnScreen = false)),
        )
        // Someone's head covers part of the screen's bottom band (its lowest 5%, across the middle half).
        var changed = 0
        val y0 = (screen.y + screen.height * 0.95f).toInt()
        val y1 = (screen.y + screen.height - 3f).toInt()
        val x0 = (screen.x + screen.width * 0.25f).toInt()
        val x1 = (screen.x + screen.width * 0.75f).toInt()
        for (y in y0..y1 step 2) for (x in x0..x1 step 2) {
            // Exact compare: grain, haze and the clock are identical in both renders, so any change is the crowd.
            if (empty.getColor(x, y) != blocked.getColor(x, y)) changed++
        }
        assertTrue(changed > 20, "the tall one should cover the bottom of the screen, changed only $changed samples")
    }

    @Test
    fun nobodyIsDrawnOverTheScreenWhileTheVideoPlays() {
        val settled = AuditoriumRules.openingFrame(6000, AuditoriumLength.Normal)
        val screen = AuditoriumRules.seatScreen(width.toFloat(), height.toFloat())
        for (theme in listOf(AuditoriumTheme.Modern, AuditoriumTheme.Palace)) {
            val empty = render(theme, settled, "auditorium_crowd_${theme.name.lowercase()}_preshow_empty.png")
            val people = render(
                theme, settled, "auditorium_crowd_${theme.name.lowercase()}_preshow.png",
                scene(CrowdSize.SoldOut, CrowdMoment(CrowdPhase.Preshow, 25_000, 30f, 0f, videoOnScreen = true)),
            )
            // Inside the screen (2 px in from its edge for antialiasing) the two frames are identical.
            var differ = 0
            val y0 = screen.y.toInt() + 2
            val y1 = (screen.y + screen.height).toInt() - 3
            val x0 = screen.x.toInt() + 2
            val x1 = (screen.x + screen.width).toInt() - 3
            for (y in y0..y1 step 3) for (x in x0..x1 step 3) {
                if (empty.getColor(x, y) != people.getColor(x, y)) differ++
            }
            assertTrue(differ == 0, "$theme: $differ samples inside the screen changed with the crowd while the video plays")
        }
    }

    // fork:auditorium seat - the hall from three seats, with a crowd and the lights up: the front row (the screen
    // towering, running past the top), the middle on the left (the screen off to the right) and the back row's right.
    @Test
    fun rendersTheHallFromThreeSeats() {
        val crowd = scene(CrowdSize.Busy, CrowdMoment(CrowdPhase.Doors, CrowdRules.DOORS_MS, 12f, 1f, videoOnScreen = false))
        val seats = listOf(
            "front" to SeatChoice(0, 0f),
            "middle_left" to SeatChoice(2, -4f),
            "back_right" to SeatChoice(4, 2f),
        )
        for (theme in listOf(AuditoriumTheme.Palace, AuditoriumTheme.Modern)) for ((name, seat) in seats) {
            val bitmap = render(theme, doorsFrame, "auditorium_seat_${theme.name.lowercase()}_$name.png", crowd, seat)
            var brightest = 0
            for (y in 0 until height step 16) for (x in 0 until width step 16) brightest = maxOf(brightest, luma(bitmap.getColor(x, y)))
            assertTrue(brightest > 40, "$theme $name: brightest sample is only $brightest")
        }
    }
}
