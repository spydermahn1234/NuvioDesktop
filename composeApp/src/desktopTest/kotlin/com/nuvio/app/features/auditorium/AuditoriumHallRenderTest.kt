package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
        frame: AuditoriumFrame,
        name: String,
        crowd: CrowdScene? = null,
        seat: SeatChoice? = null, // fork:auditorium seat
    ): Bitmap {
        val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            AuditoriumHall(frame = frame, title = "The Grand Budapest Hotel", artUrl = null, crowd = crowd, seat = seat)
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
    fun rendersTheHallAtItsMoments() {
        val moments = listOf(
            "back" to AuditoriumRules.backFrame(1200, AuditoriumLength.Normal),
            "doors" to AuditoriumRules.doorsFrame(550, AuditoriumLength.Normal),
            "lightsup" to AuditoriumRules.openingFrame(500, AuditoriumLength.Normal),
            "settled" to AuditoriumRules.openingFrame(6000, AuditoriumLength.Normal),
            "glide" to AuditoriumRules.glideFrame(800, AuditoriumLength.Normal),
        )
        for ((moment, frame) in moments) {
            val bitmap = render(frame, "auditorium_$moment.png")
            if (moment != "settled") continue
            // The settled hall must not be black: the title is on the screen and the screen lights the room.
            var lit = 0
            var total = 0
            var brightest = 0
            for (y in 0 until height step 8) for (x in 0 until width step 8) {
                val l = luma(bitmap.getColor(x, y))
                if (l > 10) lit++
                if (l > brightest) brightest = l
                total++
            }
            assertTrue(brightest > 60, "settled: brightest sample is only $brightest")
            assertTrue(lit > total / 20, "settled: only $lit of $total samples are above black")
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
                "auditorium_crowd_doors.png", doorsFrame,
                scene(CrowdSize.Busy, CrowdMoment(CrowdPhase.Doors, CrowdRules.DOORS_MS / 2, 7f, 1f, videoOnScreen = false)),
            ),
            Triple(
                "auditorium_crowd_blocked.png", settled,
                scene(CrowdSize.Packed, CrowdMoment(CrowdPhase.Opening, 1_000, 20f, settled.houseLights, videoOnScreen = false)),
            ),
            Triple(
                "auditorium_crowd_packed.png", doorsFrame,
                scene(CrowdSize.SoldOut, CrowdMoment(CrowdPhase.Doors, CrowdRules.DOORS_MS, 14f, 1f, videoOnScreen = false)),
            ),
            Triple(
                "auditorium_crowd_leaving.png", closing,
                scene(CrowdSize.Busy, CrowdMoment(CrowdPhase.Closing, 4300 + CrowdRules.CLOSING_LINGER_MS / 2, 40f, closing.houseLights, videoOnScreen = false)),
            ),
        )
        for ((name, hall, crowd) in cases) {
            val bitmap = render(hall, name, crowd)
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
        val empty = render(settled, "auditorium_crowd_empty.png")
        // Early in the opening: the tall one still sits up (they slouch down by the time it settles).
        val blocked = render(
            settled, "auditorium_crowd_tall.png",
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
        val empty = render(settled, "auditorium_crowd_preshow_empty.png")
        val people = render(
            settled, "auditorium_crowd_preshow.png",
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
        assertTrue(differ == 0, "$differ samples inside the screen changed with the crowd while the video plays")
    }

    // fork:auditorium walk - whatever they do, coming, going, clapping or letting someone by, nobody comes in front of the
    // screen (without the tall one, whose job that is).
    @Test
    fun nobodyComesInFrontOfTheScreen() {
        val w = 1280
        val h = 720
        val screen = AuditoriumRules.seatScreen(w.toFloat(), h.toFloat())
        var crowd by mutableStateOf<CrowdScene?>(null)
        val scene = ImageComposeScene(width = w, height = h, density = Density(1f)) {
            AuditoriumHall(frame = doorsFrame, title = "", artUrl = null, crowd = crowd)
        }
        var clock = 0L
        fun inside(): IntArray {
            clock += 16_000_000L
            scene.render(clock).close()
            val image = scene.render(clock + 1L)
            val bitmap = Bitmap().apply { allocN32Pixels(w, h); image.readPixels(this) }
            val x0 = screen.x.toInt() + 2
            val y0 = screen.y.toInt() + 2
            val across = screen.width.toInt() - 4
            return IntArray(across * (screen.height.toInt() - 4)) { bitmap.getColor(x0 + it % across, y0 + it / across) }.also { image.close(); bitmap.close() }
        }
        try {
            val empty = inside()
            val loved = facts.copy(voteAverage = 9.0)
            for (seed in 1..2) {
                val moments = (500L..12_000L step 600L).map { CrowdPhase.Doors to it } + (3_000L..11_400L step 600L).map { CrowdPhase.Closing to it } +
                    (5_000L..40_000L step 3_500L).map { CrowdPhase.Preshow to it }
                for ((phase, ms) in moments) {
                    val clapping = if (phase == CrowdPhase.Closing) CrowdReactions.applauseAt(loved, ms, AuditoriumLength.Normal) else null
                    crowd = CrowdScene(
                        CrowdSize.SoldOut, seed, loved, obstruct = false, length = AuditoriumLength.Normal,
                        moment = CrowdMoment(phase, ms, ms / 1000f, 1f, videoOnScreen = false, reaction = clapping),
                    )
                    val now = inside()
                    val over = now.indices.count { now[it] != empty[it] }
                    assertTrue(over == 0, "seed $seed $phase $ms: $over pixels of the screen are covered")
                }
            }
        } finally {
            scene.close()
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
        for ((name, seat) in seats) {
            val bitmap = render(doorsFrame, "auditorium_seat_$name.png", crowd, seat)
            var brightest = 0
            for (y in 0 until height step 16) for (x in 0 until width step 16) brightest = maxOf(brightest, luma(bitmap.getColor(x, y)))
            assertTrue(brightest > 40, "$name: brightest sample is only $brightest")
        }
    }
}
