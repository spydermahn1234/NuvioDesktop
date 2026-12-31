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
import kotlin.test.assertNotEquals
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image as SkiaImage

class StageArtworkBoundsRenderTest {
    private val background = 0xFFAB79FF.toInt()
    private val person = 0xFF282828.toInt()

    @Test
    fun widerFramingDoesNotRepeatATopOrSideEdge() {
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
        // Still and moving/focusing: the empty margins remain empty, and the artist remains visible inside.
        for ((camera, look) in listOf(StageCamera.STILL to PlaceLook(), StageCamera(.02f, 12f, -8f) to PlaceLook(focusAmount = .8f, focusDepth = 0f))) {
            val result = render(checkNotNull(place.people(subject, camera, 1080f, frame, look)))
            assertEquals(background, result.getColor(240, 6), "top edge extruded into the empty margin")
            assertEquals(background, result.getColor(6, 135), "side edge extruded into the empty margin")
            assertNotEquals(background, result.getColor(240, 65), "in-bounds subject was lost")
            assertNotEquals(background, result.getColor(90, 135), "in-bounds side was lost")
        }
        val widePhoto = render(place.picture(StageCamera.STILL, 1080f, frame, PlaceLook()))
        assertEquals(0xFF000000.toInt(), widePhoto.getColor(240, 6), "under-filled photograph was stretched")
        assertNotEquals(background, widePhoto.getColor(240, 135))
        val coverPhoto = render(place.picture(StageCamera.STILL, 1080f, PictureFrame.NONE, PlaceLook()))
        assertEquals(0xFF606060.toInt(), coverPhoto.getColor(240, 6), "full-cover shot lost its background")

        // A scale of 1 does NOT guarantee coverage: a face-matched frame may shift on both axes.
        val shifted = PictureFrame(1f, 350f, -160f)
        for ((camera, look) in listOf(StageCamera.STILL to PlaceLook(), StageCamera(.02f, 12f, -8f) to PlaceLook(focusAmount = .8f, focusDepth = 0f))) {
            val result = render(place.picture(camera, 1080f, shifted, look))
            assertEquals(0xFF000000.toInt(), result.getColor(6, 135), "cover shot stretched its left edge")
            assertEquals(0xFF000000.toInt(), result.getColor(240, 264), "cover shot stretched its bottom edge")
            assertNotEquals(0xFF000000.toInt(), result.getColor(240, 135), "cover shot lost its real pixels")
        }
        // Depth outside the photo cannot hide lyrics. Seen is white where nothing occludes.
        val mask = render(place.mask(StageCamera.STILL, 1080f, shifted, .1f, PlaceMask.Seen))
        assertEquals(0xFFFFFFFF.toInt(), mask.getColor(6, 135), "empty margin incorrectly occluded lyrics")
        assertEquals(background, mask.getColor(240, 135), "in-bounds occlusion was lost")
    }
}
