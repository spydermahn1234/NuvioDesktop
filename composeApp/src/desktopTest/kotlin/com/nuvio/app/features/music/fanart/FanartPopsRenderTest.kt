// FORK UI (Spyder): Nick's pop-ups on the Stage, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/** fork:pop-ups - the bubbles at 1920x1080, into build/test-screenshots (fanart_pops_*.png). */
class FanartPopsRenderTest {
    @Test
    fun oneInEachCornerAndNoneBetween() {
        val texts = listOf(
            "The lamps are the years he lost. He counts them so that he does not have to count the bottles." to PopKind.Meaning, "The band wrote it on a ferry, in one night." to PopKind.Story,
            "Samples “Old Tide” by Kelp." to PopKind.Sample, "I counted them from my window. Forty-one. My mother said that I had made up at least six of them, honestly." to PopKind.Artist, "Written by Ada and Bo." to PopKind.Credit,
        )
        val pops = texts.mapIndexed { i, (t, k) -> TimedPop(StagePop(t, k), 10_000L * (i + 1), 10_000L * (i + 1) + 6_000L, i % PopRules.CORNERS) }
        val position = mutableStateOf(0L)
        val chrome = mutableFloatStateOf(0f)
        val scene = ImageComposeScene(1920, 1080, Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF274B56))) {
                    FanartPops(pops, position, playing = true, gain = 0f, chrome = { chrome.floatValue }, reduced = false, height = 1080.dp)
                    if (position.value > 90_000L) Bubble(PopKind.Meaning, "The lamps are the years he lost. ".repeat(14), Modifier.offset(140.dp, 660.dp), width = 1640, rows = 7)
                }
            }
        }
        fun shot(name: String, at: Long): Bitmap {
            position.value = at
            repeat(12) { scene.render(it * 50_000_000L).close(); Thread.sleep(5) }
            val image = scene.render(2_000_000_000L)
            File(File("build/test-screenshots").apply { mkdirs() }, "fanart_pops_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        }
        /** The light of a bubble, by quarter of the page: left high, right high, left low, right low. */
        fun light(b: Bitmap): List<Int> = List(4) { q ->
            var n = 0
            for (y in 0 until 540 step 4) for (x in 0 until 960 step 4) b.getColor(x + q % 2 * 960, y + q / 2 * 540).let { if ((it and 0xFF) > 225 && (it shr 16 and 0xFF) > 225) n++ }
            n
        }
        try {
            assertEquals(listOf(0, 0, 0, 0), light(shot("none", 5_000)))
            val where = listOf(2, 1, 3, 0, 2)
            pops.forEachIndexed { i, p ->
                val l = light(shot("$i", p.fromMs + 2_000))
                assertTrue(l[where[i]] > 1_000 && l.filterIndexed { q, _ -> q != where[i] }.all { it == 0 }, "bubble $i is not in its corner: $l")
            }
            assertTrue(light(shot("beads", 10_120)).sum() in 1..2_500)
            assertEquals(0, light(shot("gone", 16_500)).sum())
            chrome.floatValue = 1f
            val b = shot("chrome", 12_000)
            assertTrue((60 until 900 step 4).none { x -> b.getColor(x, 932).let { (it and 0xFF) > 225 } }, "it is over the time")
            shot("story", 100_000)
        } finally {
            scene.close()
        }
    }
    @Test
    fun smartPlacementKeepsTriviaOffTheFaceAndLyrics() {
        val occupied = StageQuality.Occupancy(
            faces = listOf(FanartShowRules.Box(990f, 0f, 1920f, 510f)),
            lyrics = listOf(FanartShowRules.Box(0f, 0f, 970f, 1080f)),
        )
        val quality = StageQualityMonitor().apply { bind { _, _ -> occupied } }
        val position = mutableStateOf(12_000L)
        val pop = TimedPop(StagePop("A studio anecdote, placed safely outside the words.", PopKind.Story), 10_000L, 16_000L, 1)
        val scene = ImageComposeScene(1920, 1080, Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF274B56))) {
                    FanartPops(listOf(pop), position, playing = false, gain = 0f, chrome = { 0f },
                        reduced = true, height = 1080.dp, quality = quality)
                }
            }
        }
        try {
            repeat(12) { scene.render(it * 50_000_000L).close(); Thread.sleep(5) }
            scene.render(2_000_000_000L).use { image ->
                val b = Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
                var clear = 0
                var overlap = 0
                for (y in 0 until 1080 step 4) for (x in 0 until 1920 step 4) {
                    val color = b.getColor(x, y)
                    if ((color and 0xFF) > 225 && (color shr 16 and 0xFF) > 225) {
                        if (x >= 970 && y >= 510) clear++ else overlap++
                    }
                }
                b.close()
                assertTrue(clear > 1_000, "trivia must still be visible")
                assertEquals(0, overlap, "trivia cannot cover protected areas")
                File(File("build/test-screenshots").apply { mkdirs() }, "fanart_pops_smart.png")
                    .writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun actualBubblesHugBottomRightAtDifferentLengthsAndReleaseChrome() {
        val texts = listOf("A brief story.", "The group rehearsed for weeks before deciding to record the arrangement in a single afternoon. The producer left the final take untouched.")
        val pops = texts.mapIndexed { i, t -> TimedPop(StagePop(t, PopKind.Story), 10_000L + i * 10_000L, 16_000L + i * 10_000L, 2) }
        val position = mutableStateOf(12_000L)
        val chrome = mutableFloatStateOf(0f)
        val quality = StageQualityMonitor().apply { bind { _, _ -> StageQuality.Occupancy() } }
        val scene = ImageComposeScene(1920, 1080, Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF274B56))) {
                    FanartPops(pops, position, playing = false, gain = 0f, chrome = { chrome.floatValue },
                        reduced = true, height = 1080.dp, quality = quality)
                }
            }
        }
        fun extent(): Pair<Int, Int> {
            repeat(12) { scene.render(it * 50_000_000L).close(); Thread.sleep(5) }
            return scene.render(2_000_000_000L).use { image ->
                Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }.use { b ->
                    var right = 0
                    var bottom = 0
                    for (y in 0 until 1080 step 2) for (x in 0 until 1920 step 2) {
                        val color = b.getColor(x, y)
                        if ((color and 0xFF) > 225 && (color shr 16 and 0xFF) > 225) {
                            right = maxOf(right, x)
                            bottom = maxOf(bottom, y)
                        }
                    }
                    right to bottom
                }
            }
        }
        try {
            for (pop in pops) {
                position.value = pop.fromMs + 2_000L
                chrome.floatValue = 0f
                val (right, bottom) = extent()
                assertTrue(right in 1820..1900, "Actual right edge: $right")
                assertTrue(bottom in 1008..1060, "Actual bottom edge: $bottom")
                chrome.floatValue = 1f
                val (_, insetBottom) = extent()
                assertTrue(insetBottom in 890..960, "Controls require clearance: $insetBottom")
                chrome.floatValue = 0f
                val (_, releasedBottom) = extent()
                assertEquals(bottom, releasedBottom)
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun tentativePopWaitsForBothPlansThenSurvivesReaderAndScheduleRefresh() {
        val pop = TimedPop(StagePop("A studio anecdote that has time to be read.", PopKind.Story), 5_000L, 10_000L, 2)
        val candidates = mutableStateOf(listOf(pop))
        val position = mutableStateOf(5_000L)
        val score = mutableStateOf(false)
        val quality = StageQualityMonitor()
        val reader: (Long, Long) -> StageQuality.Occupancy = { _, _ -> StageQuality.Occupancy() }
        val sounds = mutableListOf<TimedPop>()
        val admissions = mutableListOf<TimedPop?>()
        val scene = ImageComposeScene(1920, 1080, Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF274B56))) {
                    FanartPops(candidates.value, position, playing = true, gain = 0f, chrome = { 0f },
                        reduced = false, height = 1080.dp, quality = quality,
                        ready = { _, _ -> score.value }, readyRevision = score.value,
                        onAdmission = { admissions += it }, onSound = { _, p -> sounds += p })
                }
            }
        }
        var frame = 0L
        fun light(): Int {
            repeat(12) { scene.render(frame).close(); frame += 50_000_000L; Thread.sleep(5) }
            return scene.render(frame).use { image ->
                Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }.use { b ->
                    var n = 0
                    for (y in 0 until 1080 step 4) for (x in 0 until 1920 step 4) {
                        val color = b.getColor(x, y)
                        if ((color and 0xFF) > 225 && (color shr 16 and 0xFF) > 225) n++
                    }
                    n
                }
            }
        }
        try {
            assertEquals(0, light(), "No unmeasured beads or bubble at the tentative start")
            assertTrue(sounds.isEmpty())
            position.value = 5_400L
            score.value = true
            assertEquals(0, light(), "A score alone is not permission to draw")
            assertTrue(sounds.isEmpty())
            position.value = 5_800L
            quality.bind(reader)
            light()
            assertEquals(1, admissions.filterNotNull().size)
            assertEquals(5_800L, admissions.filterNotNull().single().fromMs)
            assertEquals(10_800L, admissions.filterNotNull().single().toMs)
            assertEquals(1, sounds.size)
            position.value = 6_500L
            assertTrue(light() > 1_000, "The admitted entrance is a whole readable bubble")
            // A score update and disappearing metadata must not abort or replay the accepted entrance.
            score.value = false
            quality.unbind(reader)
            candidates.value = emptyList()
            position.value = 6_800L
            assertTrue(light() > 1_000, "A committed bubble survives both temporary refreshes")
            assertEquals(1, sounds.size)
            position.value = 10_850L
            assertEquals(0, light())
            assertEquals(1, sounds.size)
        } finally {
            scene.close()
        }
    }
}
