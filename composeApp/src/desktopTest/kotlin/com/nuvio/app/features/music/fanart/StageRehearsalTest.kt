// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import com.nuvio.app.core.ui.FirstDraws
import com.nuvio.app.core.ui.LongStopRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap

/** fork:stage-rehearsal */
@OptIn(ExperimentalComposeUiApi::class)
class StageRehearsalTest {
    @Test
    fun nothingOfItIsSeenAndEverythingIsDrawn() {
        val film = assertNotNull(rehearsalFilm())
        val place = assertNotNull(rehearsalPlace())
        for (part in StageRehearsalPart.entries) {
            val scene = ImageComposeScene(960, 540, Density(1f)) {
                Box(Modifier.fillMaxSize().background(Color(0xFF336699))) { StageRehearsalPage(part, film, place) }
            }
            try {
                repeat(4) { scene.render(it * 50_000_000L).close(); Thread.sleep(5) }
                val image = scene.render(1_000_000_000L)
                val b = Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
                for (y in 0 until 540 step 9) for (x in 0 until 960 step 9) assertEquals(0xFF336699.toInt(), b.getColor(x, y), "$part is seen at $x, $y")
            } finally {
                scene.close()
            }
        }
        val drawn = FirstDraws.lately(Long.MAX_VALUE / 2)
        for (what in listOf("the video", "the people in the video", "the slash through the video", "the picture with its depth", "Poster")) assertTrue(what in drawn, "$what was not drawn: $drawn")
        film.close()
    }

    @Test
    fun itWaitsForHandsToBeStill() {
        assertEquals(1_200L, StageRehearsalRules.waits(10_000, 10_000))
        assertEquals(200L, StageRehearsalRules.waits(11_000, 10_000))
        assertEquals(0L, StageRehearsalRules.waits(11_200, 10_000))
        assertEquals(0L, StageRehearsalRules.waits(9_000, 10_000))
        assertEquals(0L, StageRehearsalRules.waits(9_000, 0))
    }

    @Test
    fun aStopNamesWhatWasNew() {
        assertTrue(LongStopRules.said(448, emptyList(), emptyList(), "", listOf("Weight", "the video")).endsWith("| graphics card: no model | drawn for the first time: Weight, the video"))
        assertTrue(LongStopRules.said(448, emptyList(), emptyList(), "").endsWith("no model"))
    }
}
