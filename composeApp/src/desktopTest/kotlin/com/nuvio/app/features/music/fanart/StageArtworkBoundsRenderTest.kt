// FORK UI (Spyder): a real depth shader must not extend the edge of the artist's cutout.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image as SkiaImage

class StageArtworkBoundsRenderTest {
    private val background = 0xFFAB79FF.toInt()
    private val person = 0xFF282828.toInt()

    @Test
    fun cameraAndMatchingKeepThePhotographAndItsMaskInFrame() {
        val photo = Bitmap().apply { allocN32Pixels(256, 144); erase(0xFF606060.toInt()); setImmutable() }
        val cut = Bitmap().apply {
            allocN32Pixels(256, 144); erase(0)
            // Deliberately touch the original image's top and left edges.
            erase(person, IRect.makeXYWH(104, 0, 48, 48))
            erase(person, IRect.makeXYWH(0, 56, 48, 32))
            setImmutable()
        }
        val subject = StageCutout(cut.asComposeImageBitmap(), floatArrayOf(1f), 1, 1, emptyList(), 256, 144)
        val place = DesktopStagePlace("edge-test", SkiaImage.makeFromBitmap(photo), FloatArray(256 * 144) { .5f }, 256, 144)
        val frame = PictureFrame(.75f)
        fun render(brush: Brush): Bitmap {
            val out = Bitmap().apply { allocN32Pixels(480, 270); erase(background) }
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out.asComposeImageBitmap()), Size(480f, 270f)) {
                scale(.25f, Offset.Zero) { drawRect(brush, Offset.Zero, Size(1920f, 1080f)) }
            }
            return out
        }
        val shifted = PictureFrame(1f, 350f, -160f)
        val cameras = listOf(
            StageCamera.STILL to PlaceLook(),
            StageCamera(.02f, 120f, -80f, 910f, -500f) to PlaceLook(focusAmount = .8f, focusDepth = 0f),
            StageCamera(0f, -90f, 60f) to PlaceLook()
        )
        for (request in listOf(frame, shifted, PictureFrame.NONE)) for ((camera, look) in cameras) {
            val result = render(place.picture(camera, 1080f, request, look))
            for (x in listOf(0, 240, 479)) for (y in listOf(0, 135, 269)) {
                val pixel = result.getColor(x, y)
                assertEquals(255, pixel ushr 24)
                for (shift in listOf(0, 8, 16)) assertTrue(
                    ((pixel ushr shift) and 255) in 94..98, "lost photo at ($x,$y) for $request and $camera"
                )
            }
        }
        val result = render(checkNotNull(place.people(subject, StageCamera.STILL, 1080f, frame, PlaceLook())))
        assertEquals(background, result.getColor(20, 20))
        assertEquals(person, result.getColor(240, 6))
        assertEquals(person, result.getColor(6, 135))
        assertEquals(background, result.getColor(240, 135))
        val mask = render(place.mask(StageCamera.STILL, 1080f, shifted, .1f, PlaceMask.Seen))
        assertEquals(background, mask.getColor(6, 135))
        assertEquals(background, mask.getColor(240, 135))
    }
}
