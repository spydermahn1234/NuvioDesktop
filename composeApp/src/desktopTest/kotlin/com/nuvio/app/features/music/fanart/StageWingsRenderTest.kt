package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class StageWingsRenderTest {
    private fun render(signature: StagePersonality.Signature, time: Long, power: Float): List<Int> {
        val scene = ImageComposeScene(640, 360, Density(1f)) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Color.Black)
                stageWings(size, time, 0L, signature, Color(signature.ink), power, false)
            }
        }
        try {
            val image = scene.render(0L)
            try {
                val pixels = Bitmap()
                try {
                    pixels.allocN32Pixels(image.width, image.height)
                    image.readPixels(pixels)
                    return (0 until 360 step 10).flatMap { y ->
                        (0 until 640 step 10).map { x -> pixels.getColor(x, y) }
                    }
                } finally { pixels.close() }
            } finally { image.close() }
        } finally { scene.close() }
    }

    @Test fun fallbackIsVisibleDistinctAndSeekStable() {
        val artist = StagePersonality.Signature.Theatre
        val off = render(artist, 3000, 0f)
        val lit = render(artist, 3000, .38f)
        fun changed(other: List<Int>) = lit.indices.count { lit[it] != other[it] }
        assertTrue(changed(off) > lit.size / 6)
        assertTrue(changed(render(artist, 12000, .38f)) > lit.size / 6)
        assertTrue(changed(render(StagePersonality.Signature.Monument, 3000, .38f)) > lit.size / 6)
        assertEquals(lit, render(artist, 3000, .38f))
    }
}
