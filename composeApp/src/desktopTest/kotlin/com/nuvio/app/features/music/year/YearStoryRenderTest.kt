// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** fork:your-year - four story slides at 1920x1080, density 1, into build/test-screenshots. No network art. */
@OptIn(ExperimentalComposeUiApi::class)
class YearStoryRenderTest {
    private val songs = listOf("Midnight City" to "M83", "Holocene" to "Bon Iver", "Dreams" to "Fleetwood Mac",
        "Archangel" to "Burial", "Teardrop" to "Massive Attack").map { (t, a) -> YearLine(t, a, "42 PLAYS") }
    private val shows = listOf("Severance", "The Bear", "Slow Horses", "Andor", "Shogun").map { YearLine(it, detail = "24 EPISODES") }
    private val steps = buildList {
        add(YearStep(YearSlide.MusicMinutes(YearFigure("4,210", "MINUTES", "1,032 PLAYS"), YearTimeline.IMPORTED_SOURCE), 0, YearTimeline.SLIDE_MS))
        val top = YearSlide.TopSongs(songs)
        songs.indices.forEach { add(YearStep(top, it, YearTimeline.CLIP_MS)) }
        add(YearStep(YearSlide.TopShows(shows), 0, YearTimeline.LIST_MS))
        add(YearStep(YearSlide.Summary(2026, YearFigure("4,210", "MINUTES"), YearFigure("38", "FILMS"), YearFigure("212", "EPISODES")), 0, 0L))
    }

    private fun render(index: Int, name: String): Bitmap {
        val state = YearStoryState(steps, index = index, elapsedMs = 2_000L)
        val scene = ImageComposeScene(width = 1920, height = 1080, density = Density(1f)) {
            YearStoryScreen(state, artFor = { null })
        }
        try {
            val image = scene.render(0L)
            runCatching { File(File("build/test-screenshots").apply { mkdirs() }, name).writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        } finally {
            scene.close()
        }
    }

    private fun luma(argb: Int) = ((argb shr 16 and 0xFF) * 299 + (argb shr 8 and 0xFF) * 587 + (argb and 0xFF) * 114) / 1000

    /** Dark ground, so: some type drawn (bright samples) and more than a flat fill of colours. */
    private fun assertNotBlank(bitmap: Bitmap, what: String) {
        var bright = 0
        val colours = HashSet<Int>()
        for (y in 0 until 1080 step 4) for (x in 0 until 1920 step 4) {
            val argb = bitmap.getColor(x, y)
            if (luma(argb) > 128) bright++
            colours += argb
        }
        assertTrue(bright > 400, "$what: only $bright bright samples, no type drawn")
        assertTrue(colours.size > 8, "$what: only ${colours.size} colours drawn")
    }

    @Test
    fun drawsTheSlides() {
        assertNotBlank(render(0, "year_minutes.png"), "minutes")
        assertNotBlank(render(1 + 4, "year_top_songs.png"), "top songs")
        assertNotBlank(render(6, "year_top_shows.png"), "top shows")
        assertNotBlank(render(7, "year_summary.png"), "summary")
    }
}
