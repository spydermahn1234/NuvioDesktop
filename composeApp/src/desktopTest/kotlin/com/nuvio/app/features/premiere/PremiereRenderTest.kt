package com.nuvio.app.features.premiere
// FORK (Spyder): Nick's premiere, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.auditorium.AuditoriumGateResult
import com.nuvio.app.features.auditorium.AuditoriumLength
import com.nuvio.app.features.auditorium.AuditoriumRules
import com.nuvio.app.features.auditorium.AuditoriumSettingsRepository
import com.nuvio.app.features.auditorium.TicketStub
import com.nuvio.app.features.auditorium.TicketsPage
import com.nuvio.app.features.auditorium.auditoriumGate
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.preroll.PreshowCard
import com.nuvio.app.features.preroll.PreshowCardModel
import com.nuvio.app.features.preroll.PreshowSlot
import com.nuvio.app.features.preroll.RatingRegion
import com.nuvio.app.features.preroll.ShuffledQuestion
import kotlinx.coroutines.delay
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** fork:premiere - every card at the moments that matter (premiere_*.png), and the whole way from the title to the film. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class PremiereRenderTest {
    @BeforeTest
    fun quiet() {
        AuditoriumSettingsRepository.persist = null
        AuditoriumSettingsRepository.load("""{"crowdSound":false}""")
    }

    @AfterTest
    fun tidy() {
        AuditoriumSettingsRepository.load("{}")
        Premiere.forget()
    }

    private fun shots(name: String, vararg at: Long, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(960, 540, Density(1f), content = content)
        try {
            var t = 0L
            scene.render(0L)
            for (ms in at) {
                while (t < ms) {
                    t = minOf(ms, t + 33)
                    scene.render(t * 1_000_000)
                }
                val image = scene.render(t * 1_000_000)
                val picture = org.jetbrains.skia.Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
                val lit = (0 until 540 step 6).sumOf { y -> (0 until 960 step 6).count { x -> (picture.getColor(x, y) shr 8 and 0xFF) > 60 } }
                assertTrue(lit > 12, "$name at $ms is black")
                runCatching { File("build/test-screenshots").apply { mkdirs() }.resolve("premiere_${name}_$ms.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun theCards() {
        shots("letters", 0, 1_000, 1_500) {
            val clock = rememberCardClock(Unit)
            PremiereLetters("The Last Ferry", null, at = { AuditoriumRules.lettersAt(clock.value, AuditoriumLength.Normal) })
        }
        shots("fact", 900, 2_500) { val c = rememberCardClock(Unit); PremiereCanvas { PremiereFact("The ferry crossed the strait 43 times during the shoot, and only twice in calm water.", c) } }
        shots("fact_after", 1_500) { val c = rememberCardClock(Unit); PremiereCanvas { PremiereFact("Watch the clock in the wheelhouse: it stops when the second passenger comes aboard, and never moves again.", c, heading = "Hidden detail", left = true, width = 1_060) } }
        val question = ShuffledQuestion("Which sea does the ferry cross?", listOf("The Baltic Sea", "The North Sea", "The Irish Sea"), 1, "The route is the old mail line from Bergen.")
        shots("quiz", 1_000) { val c = rememberCardClock(Unit); PremiereCanvas { PremiereQuiz(question, null, 0, c, {}, {}) } }
        shots("quiz_answered", 1_000) { val c = rememberCardClock(Unit); PremiereCanvas { PremiereQuiz(question, 0, 0, c, {}, {}) } }
        shots("rating", 500, 3_500) { PreshowCard(PreshowCardModel.Rating("15", RatingRegion.Bbfc, "The Last Ferry", "Contains strong violence, language and threat."), {}) }
        shots("rating_mpa", 3_500) { PreshowCard(PreshowCardModel.Rating("PG-13", RatingRegion.Mpaa, "The Last Ferry", "for sci-fi violence, and some strong language"), {}) }
        shots("feature", 900, 2_000) { PreshowCard(PreshowCardModel.FeaturePresentation("The Lord of the Rings: The Return of the King"), {}) }
        shots("waiting", 900) { PremiereWaiting("Starting your pre-show", "Escape skips straight to the film") }
        val stub = TicketStub(number = 12, filmId = "x", title = "The Last Ferry", year = 2021, atMs = 1_795_983_240_000L, seatRow = 2, seatCol = 0f, finished = true)
        shots("ticket", 1_000, 2_000, 3_400, 5_500) { val c = rememberCardClock(Unit); PremiereTicket(stub, c) }
        shots("tickets", 900) { TicketsPage(listOf(stub, stub.copy(number = 11, title = "The Pines", seatRow = null, seatCol = null)), 0, remember { FanartCutter() }, {}) }
        shots("tickets_none", 900) { TicketsPage(emptyList(), 0, remember { FanartCutter() }, {}) }
        val next = listOf("Signal Fire", "A Quiet Harbour", "The Pines").map { PremiereNextLine("movie", it, it, "2019", null) }
        shots("next", 1_500) { val c = rememberCardClock(Unit); PremiereWhatNext(next, 1, c, {}, Modifier.slashedIn(c)) }
    }

    /** No picture, so without the letters: one that loads would come in on the window's thread, and a scene in a test has none. */
    private fun launch() = PlayerLaunch(title = "The Last Ferry", sourceUrl = "x", parentMetaId = "tt1", parentMetaType = "movie", streamTitle = "", providerName = "")

    /** Every frame on the window's thread, as in the app: the gate's timers wake up there, and two threads in one scene lock up. */
    private fun <T> onWindowThread(block: () -> T): T {
        var out: Result<T>? = null
        javax.swing.SwingUtilities.invokeAndWait { out = runCatching(block) }
        return out!!.getOrThrow()
    }

    /** The gate from its first frame until it lets the film in; [key]: what is pressed before a frame, if anything. */
    private fun through(launchKey: String, premiere: Boolean, key: (Long) -> Key? = { null }): Pair<AuditoriumGateResult, Long> {
        if (premiere) Premiere.ask("tt1", "The Last Ferry") else Premiere.forget()
        var result: AuditoriumGateResult? = null
        val scene = onWindowThread { ImageComposeScene(480, 270, Density(1f)) {
            val asked = remember { Premiere.claims(launchKey, "tt1", "The Last Ferry") }
            val launch = remember { launch() }
            val r = auditoriumGate(launchKey, launch, asked, preshowEligible = true) { done ->
                LaunchedEffect(Unit) {
                    PremiereOrder.begin(listOf("Trailers", "Rating", "Film"))
                    delay(500)
                    PremiereOrder.reach(PreshowSlot.RatingCard)
                    PremiereOrder.drawn = true
                    delay(900)
                    PremiereOrder.end()
                    done()
                }
                Box(Modifier.fillMaxSize().background(Color(0xFF204060)))
            }
            SideEffect { result = r }
        } }
        try {
            var t = 0L
            onWindowThread { scene.render(0L) }
            while (result == null || result == AuditoriumGateResult.Holding) {
                t += 33
                onWindowThread {
                    key(t)?.let { scene.sendKeyEvent(KeyEvent(it, KeyEventType.KeyDown)) }
                    scene.render(t * 1_000_000)
                }
                check(t < 90_000) { "the gate never lets the film in" }
            }
            return result!! to t
        } finally {
            onWindowThread { scene.close() }
        }
    }

    @Test
    fun aPremiereGoesAllTheWayAndPlayGoesStraightThrough() {
        val (result, ms) = through("r1", premiere = true)
        assertEquals(AuditoriumGateResult.ClearedPreshowPlayed, result)
        val n = AuditoriumLength.Normal
        val drawn = AuditoriumRules.backMs(n) + com.nuvio.app.features.auditorium.CrowdRules.doorsMs(n) + AuditoriumRules.openingSettledMs(n, fromDoors = true) + AuditoriumRules.glideMs(n)
        // The pre-show's own waits run on the wall clock, so there is no upper edge to test.
        assertTrue(ms >= drawn, "$ms ms against $drawn")
        assertEquals(AuditoriumGateResult.Cleared, through("r2", premiere = false).first)
        assertTrue(through("r3", premiere = false).second < 100)
    }

    @Test
    fun keysNeverHoldTheFilm() {
        val keys = listOf(Key.Enter, Key.DirectionLeft, Key.DirectionUp, Key.DirectionDown, Key.DirectionRight)
        repeat(6) { i ->
            val random = Random(i)
            through("k$i", premiere = true, key = { if (random.nextInt(10) == 0) keys[random.nextInt(keys.size)] else null })
        }
        // Back leaves at once, whatever is on.
        for (at in listOf(300L, 2_500L, 6_000L, 19_000L)) assertTrue(through("b$at", premiere = true, key = { if (it >= at) Key.Escape else null }).second <= at + 200)
    }
}
