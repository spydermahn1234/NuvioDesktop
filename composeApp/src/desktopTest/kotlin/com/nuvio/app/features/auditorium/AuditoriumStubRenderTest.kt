package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium ticket stubs, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * fork:auditorium stubs - the three ticket designs, whole and as kept in the box (sold out and finished), and the
 * moment over the hall mid-tear, saved to build/test-screenshots (the screen gallery CI collects). No network in tests,
 * so the posters are the drawn placeholders (posterUrl = null).
 */
@OptIn(ExperimentalComposeUiApi::class)
class AuditoriumStubRenderTest {

    @BeforeTest
    fun reset() {
        TicketStubsRepository.persist = null
        TicketStubsRepository.resetForTest()
    }

    @AfterTest
    fun tidy() = reset()

    private fun stub(theme: AuditoriumTheme, size: CrowdSize?, finished: Boolean, seat: Boolean) = TicketStub(
        number = 127,
        filmId = "tt2278388",
        title = "The Grand Budapest Hotel",
        year = 2014,
        atMs = 1_795_983_240_000L,
        theme = theme,
        size = size,
        seatRow = if (seat) 5 else null,
        seatCol = if (seat) 2f else null,
        finished = finished,
    )

    private fun save(name: String, w: Int, h: Int, content: @androidx.compose.runtime.Composable () -> Unit, nanos: List<Long> = listOf(0L)): Bitmap {
        val scene = ImageComposeScene(width = w, height = h, density = Density(1f), content = content)
        try {
            var image = scene.render(nanos.first())
            for (t in nanos.drop(1)) image = scene.render(t)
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

    private fun luma(argb: Int): Int = ((argb shr 16 and 0xFF) * 299 + (argb shr 8 and 0xFF) * 587 + (argb and 0xFF) * 114) / 1000

    /** How many distinct-ish shades the image has: a drawn ticket has many, a blank one a handful. */
    private fun shades(bitmap: Bitmap): Int {
        val seen = HashSet<Int>()
        for (y in 0 until bitmap.height step 3) for (x in 0 until bitmap.width step 3) seen += luma(bitmap.getColor(x, y)) / 4
        return seen.size
    }

    @Test
    fun rendersTheThreeTicketDesigns() {
        for (theme in AuditoriumTheme.entries) {
            val whole = stub(theme, size = CrowdSize.Busy, finished = false, seat = true)
            val bitmap = save("auditorium_stub_${theme.name.lowercase()}.png", 1000, 500, {
                Box(Modifier.fillMaxSize().background(Color(0xFF241014)), contentAlignment = Alignment.Center) {
                    TicketStubArt(stub = whole, modifier = Modifier.width(920.dp))
                }
            })
            assertTrue(shades(bitmap) > 20, "$theme: the ticket looks blank")

            val kept = stub(theme, size = CrowdSize.SoldOut, finished = true, seat = false)
            val keptBitmap = save("auditorium_stub_${theme.name.lowercase()}_kept.png", 800, 500, {
                Box(Modifier.fillMaxSize().background(Color(0xFF241014)).padding(40.dp), contentAlignment = Alignment.Center) {
                    TicketStubArt(stub = kept, modifier = Modifier.width(700.dp), kept = true)
                }
            })
            assertTrue(shades(keptBitmap) > 20, "$theme kept: the ticket looks blank")
        }
    }

    @Test
    fun rendersTheMomentMidTearClearOfTheScreen() {
        val launchKey = "render-1"
        TicketStubsRepository.record(launchKey, "tt2278388", "The Grand Budapest Hotel", 2014, null, null, 1_795_983_240_000L, AuditoriumTheme.Palace)
        TicketStubsRepository.setSize(launchKey, CrowdSize.SoldOut)
        val w = 1920
        val h = 1080
        val frame = AuditoriumFrame(fade = 1f, houseLights = 1f, curtain = 0f, beam = 0f, camera = 0f, picture = 0f)
        val tearMs = TicketStubMomentRules.DELAY_MS + TicketStubMomentRules.RISE_MS + TicketStubMomentRules.HOLD_MS + TicketStubMomentRules.TEAR_MS / 3
        val bitmap = save("auditorium_stub_moment.png", w, h, {
            Box(Modifier.fillMaxSize()) {
                AuditoriumHall(frame = frame, theme = AuditoriumTheme.Palace, title = "The Grand Budapest Hotel", artUrl = null, modifier = Modifier.fillMaxSize())
                TicketStubMoment(launchKey, beforePreshow = true, camera = 0f)
            }
        }, nanos = listOf(0L, 16_000_000L, 16_000_000L + tearMs * 1_000_000L))
        val screen = AuditoriumRules.screenAt(0f, w.toFloat(), h.toFloat())
        val rect = TicketStubMomentRules.placement(w.toFloat(), h.toFloat(), screen)
        // The ticket is up in its corner: the Palace's cream card, brighter on average than any hall behind it.
        var sum = 0L
        var n = 0
        for (y in (rect.y + rect.height * 0.1f).toInt() until (rect.y + rect.height * 0.9f).toInt() step 3) {
            for (x in (rect.x + rect.width * 0.3f).toInt() until (rect.x + rect.width * 0.7f).toInt() step 3) {
                sum += luma(bitmap.getColor(x, y))
                n++
            }
        }
        val average = if (n == 0) 0L else sum / n
        assertTrue(average > 120, "the stub is not up in its corner (average luma $average)")
    }
}
