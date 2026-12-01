// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** fork:side-a-side-b - the 280 dp turntable at density 2 (560x560) per phase, into build/test-screenshots. No cover. */
@OptIn(ExperimentalComposeUiApi::class)
class RecordTurntableRenderTest {
    private fun render(phase: RecordTurntablePhase, reduced: Boolean, name: String): Bitmap {
        val scene = ImageComposeScene(width = 560, height = 560, density = Density(2f)) {
            RecordTurntable(null, "SIDE A · 1. The Long Night Train", phase, spinning = false, reduced = reduced)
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

    private fun assertNotBlank(bitmap: Bitmap, what: String) {
        var lit = 0
        val colours = HashSet<Int>()
        for (y in 0 until 560 step 8) for (x in 0 until 560 step 8) {
            val argb = bitmap.getColor(x, y)
            if (luma(argb) > 25) lit++
            colours += argb
        }
        assertTrue(lit > 70 * 70 / 20, "$what: only $lit samples are above black")
        assertTrue(colours.size > 8, "$what: only ${colours.size} colours drawn")
    }

    @Test
    fun drawsEveryPhase() {
        for (phase in RecordTurntablePhase.entries) {
            val bitmap = render(phase, reduced = true, name = "record_turntable_${phase.name.lowercase()}.png")
            assertNotBlank(bitmap, "$phase")
            // On the platter: black vinyl left of the spindle (0.42, 0.53), the red label below its words.
            assertTrue(luma(bitmap.getColor(235 - 150, 297)) < 80, "$phase: no record left of the spindle")
            val label = bitmap.getColor(235, 297 + 58)
            assertTrue((label shr 16 and 0xFF) > (label shr 8 and 0xFF) + 40, "$phase: the label is not red")
        }
        assertNotBlank(render(RecordTurntablePhase.Dropping, reduced = false, name = "record_turntable_drop_start.png"), "drop start")
    }
}
