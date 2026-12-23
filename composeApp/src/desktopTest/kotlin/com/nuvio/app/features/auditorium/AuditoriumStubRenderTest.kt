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

    private fun stub(size: CrowdSize?, finished: Boolean, seat: Boolean) = TicketStub(
        number = 127,
        filmId = "tt2278388",
        title = "The Grand Budapest Hotel",
        year = 2014,
        atMs = 1_795_983_240_000L,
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
    fun rendersTheTicketWholeAndKept() {
        val whole = stub(size = CrowdSize.Busy, finished = false, seat = true)
        val bitmap = save("auditorium_ticket.png", 1000, 500, {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                TicketStubArt(stub = whole, modifier = Modifier.width(920.dp))
            }
        })
        assertTrue(shades(bitmap) > 20, "the ticket looks blank")
        // Without a seat, sold out, and only the part that is kept: the pink part is gone.
        val kept = stub(size = CrowdSize.SoldOut, finished = true, seat = false)
        val keptBitmap = save("auditorium_ticket_kept.png", 1000, 500, {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                TicketStubArt(stub = kept, modifier = Modifier.width(920.dp), kept = true)
            }
        })
        fun pink(b: Bitmap): Int = (0 until 500 step 5).sumOf { y -> (0 until 1000 step 5).count { x -> b.getColor(x, y).let { (it shr 16 and 0xFF) > 200 && (it shr 8 and 0xFF) in 60..110 } } }
        assertTrue(pink(bitmap) > 500, "no pink part on the whole ticket")
        assertTrue(pink(keptBitmap) < 60, "the kept ticket still has its pink part")
    }
}
