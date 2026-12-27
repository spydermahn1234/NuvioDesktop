package com.nuvio.app.features.preroll

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** fork:film-guide and fork:catch-up - the pages as they stand, the film's corner kept clear, and keys through Compose (guide_*.png). */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class GuideRenderTest {
    @AfterTest
    fun tidy() = PostShowController.reset()

    /** Runs on the window's thread, as the app does. */
    private fun scene(content: @Composable () -> Unit, block: Stage.() -> Unit) = javax.swing.SwingUtilities.invokeAndWait {
        val scene = ImageComposeScene(1920, 1080, Density(1f), content = content)
        try { Stage(scene).block() } finally { scene.close() }
    }

    private class Stage(private val scene: ImageComposeScene) {
        private var t = 0L
        fun run(ms: Long) { val to = t + ms; while (t < to) { t += 33; scene.render(t * 1_000_000) } }
        fun key(first: Key, second: Key? = null, third: Key? = null) = listOfNotNull(first, second, third).forEach { scene.sendKeyEvent(KeyEvent(it, KeyEventType.KeyDown)); scene.sendKeyEvent(KeyEvent(it, KeyEventType.KeyUp)); run(66) }
        /** How many light points stand in a box. */
        fun shot(name: String, box: java.awt.Rectangle? = null): Int {
            val image = scene.render(t * 1_000_000)
            File("build/test-screenshots").apply { mkdirs() }.resolve("guide_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            val picture = org.jetbrains.skia.Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
            val at = box ?: java.awt.Rectangle(0, 0, 1920, 1080)
            return (at.y until at.y + at.height step 3).sumOf { y -> (at.x until at.x + at.width step 3).count { x -> (picture.getColor(x, y) shr 8 and 0xFF) > 60 } }
        }
    }

    /** Where the player puts the film: 30 percent wide, 64 from the edges. */
    private val film = java.awt.Rectangle(1920 - 64 - 576, 1080 - 64 - 324, 576, 324)

    private val guide = FilmGuide(
        readings = listOf(
            FilmReading("choice", "What matters?", "One reading is that Cobb has decided what deserves his attention.", "Watch where he looks after setting the top spinning."),
            FilmReading("doubt", "Does the answer matter to anyone but us?", "Perhaps the cut is the point: the film stops before the top can tell, and so hands the doubt that followed Cobb for years over to the viewer.", "The last picture is the top on the table, a small wobble, and then black. His children are heard outside, and nobody in the room is looking at it."),
        ),
        craft = listOf(
            FilmCraft("tremor", CraftTopic.Camera, "The first tremor", "Rings run over the water in a plastic cup before anything is seen.", "We start to look for a foot that is not there yet.", "The cup on the dashboard"),
            FilmCraft("thud", CraftTopic.Sound, "Counting steps", "Dull thuds come closer while the rain goes on.", "We start measuring the distance by sound before we can see the threat."),
        ),
    )
    private val cards = listOf(
        PostShowCard(PostShowCardKind.Ending, "The top spins on as the picture cuts to black, which is often read as the film leaving the question with whoever is watching, rather than with Cobb, who has already walked away from the table."),
        PostShowCard(PostShowCardKind.BehindTheScenes, "The corridor was built to turn: 100 feet long, with the cameras fixed to its floor."),
    )

    @Test
    fun thePagesLeaveTheFilmItsCorner() {
        PostShowController.setFilm(PostShowController.Film("movie", "tt-none", "Inception", emptyList()))
        PostShowController.show(PostShowPack(cards, guide = guide))
        scene({ PostShowScreen(skipLabel = "Skip credits", skipKeyLabel = "S") }) {
            fun page(name: String) { run(1_600); assertTrue(shot(name) > 200, name); assertEquals(0, shot(name, film), "$name stands in the film") }
            page("card")
            key(Key.DirectionDown); page("card_door")
            key(Key.Enter); page("reading")
            key(Key.Enter); page("reading_long")
            key(Key.DirectionRight, Key.Enter); page("reading_clue")
            key(Key.DirectionRight, Key.Enter); page("notebook")
            key(Key.Enter); page("notebook_cue")
            key(Key.DirectionRight, Key.Enter); page("notebook_sound")
            assertEquals(PreShowStage.Slide(0), PostShowController.view.stage)
            key(Key.Escape); assertEquals("doubt", PostShowController.view.guide?.itemId)
            key(Key.Escape); assertEquals(null, PostShowController.view.guide)
            run(1_600); shot("card_again")
            key(Key.Escape); assertEquals(false, PostShowController.active.value)
        }
    }

    @Test
    fun aLongLanguageStaysInItsPlace() {
        val before = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.GERMANY)
        try {
            PostShowController.setFilm(PostShowController.Film("movie", "tt-none", "Die fabelhafte Welt der Amélie", emptyList()))
            PostShowController.show(PostShowPack(cards, guide = guide))
            scene({ PostShowScreen() }) {
                key(Key.DirectionDown, Key.Enter, Key.Enter)
                run(1_600)
                shot("german")
                assertEquals(0, shot("german", film))
            }
        } finally {
            java.util.Locale.setDefault(before)
        }
    }

    @Test
    fun theRecap() {
        val deck = CatchUpDeck(
            through = "S1 E11", playLabel = "S1 E12", resume = false,
            memories = listOf(
                CatchUpMemory(CatchUpKind.Event, "S1 E10", "Claire wakes in the night and says that somebody has been in her tent. The others think that she dreamt it."),
                CatchUpMemory(CatchUpKind.Thread, "S1 E11", "Locke and Boone find something made of steel under the floor of the jungle."),
                CatchUpMemory(null, "S1 E11", "Jack brings Charlie back."),
            ),
            characters = listOf(CatchUpCharacter("Locke", "S1 E11", "Locke and Boone find something made of steel under the floor of the jungle."), CatchUpCharacter("Claire", "S1 E10", "Claire wakes in the night and says that somebody has been in her tent."), CatchUpCharacter("Jack", "S1 E11", "Jack brings Charlie back.")),
        )
        var finished = 0
        scene({ CatchUpScreen(deck, "Lost", null, { finished++ }) }) {
            run(1_600); assertTrue(shot("catchup") > 200)
            key(Key.Enter); run(1_600); shot("catchup_thread")
            key(Key.DirectionRight, Key.Enter); run(1_600); shot("catchup_people")
            key(Key.Enter); run(1_600); shot("catchup_person")
            // Long over its time, but somebody is looking at the characters.
            run(20_000); assertEquals(0, finished)
            key(Key.Escape, Key.DirectionLeft, Key.Enter); run(1_600); shot("catchup_last")
            key(Key.Enter); run(200)
            key(Key.Enter, Key.Escape); run(200)
            assertEquals(1, finished)
        }
        // Nobody there: it ends by itself, once.
        finished = 0
        scene({ CatchUpScreen(deck, "Lost", null, { finished++ }) }) { run(deck.durationMs + 3_000); assertEquals(1, finished) }
    }
}
