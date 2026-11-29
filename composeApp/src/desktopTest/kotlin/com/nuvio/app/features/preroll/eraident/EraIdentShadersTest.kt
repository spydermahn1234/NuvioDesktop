// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.RuntimeEffect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** SkSL only fails at runtime, so every era shader is compiled and built here, and the VHS effect is rendered. */
@OptIn(ExperimentalComposeUiApi::class)
class EraIdentShadersTest {

    @Test
    fun everyShaderCompilesAndEveryBrushBuilds() {
        assertEquals(setOf("vhs", "film", "leak", "sweep"), ERA_IDENT_SKSL_SOURCES.keys)
        for ((name, source) in ERA_IDENT_SKSL_SOURCES) {
            val effect = runCatching { RuntimeEffect.makeForShader(source) }
                .onFailure { throw AssertionError("SkSL '$name' does not compile: ${it.message}", it) }
                .getOrThrow()
            assertNotNull(effect, "SkSL '$name' gave no effect")
        }
        val brushes = mapOf(
            "film" to eraFilmBrush(3.5f, 0.6f, 0.5f, 0.5f, 1f),
            "leak" to eraLeakBrush(3.5f, 0.5f, Color(1f, 0.62f, 0.28f), 1f),
            "sweep" to eraSweepBrush(0.5f, 1f),
        )
        for ((name, brush) in brushes) {
            assertTrue(brush is ShaderBrush, "$name should be a shader brush")
            assertNotNull((brush as ShaderBrush).createShader(Size(1920f, 1080f)), "$name built no shader")
        }
        assertEquals(eraFilmBrush(1f, 0.6f, 0.5f, 0.5f, 1f), eraFilmBrush(1f, 0.6f, 0.5f, 0.5f, 1f))
        assertEquals(eraLeakBrush(1f, 0.5f, Color.Red, 1f), eraLeakBrush(1f, 0.5f, Color.Red, 1f))
        assertEquals(eraSweepBrush(0.5f, 1f), eraSweepBrush(0.5f, 1f))
    }

    private fun renderVhs(wobble: Float): Bitmap {
        val scene = ImageComposeScene(width = 960, height = 540, density = Density(1f)) {
            Box(Modifier.fillMaxSize().eraVhs(time = 1f, wobble = wobble, px = 1f).background(Color(0xFF606060))) {
                Box(Modifier.align(Alignment.Center).size(400.dp, 200.dp).background(Color.White))
            }
        }
        val image = scene.render()
        return Bitmap().apply {
            allocN32Pixels(image.width, image.height)
            image.readPixels(this)
        }.also { scene.close() }
    }
    private fun luma(argb: Int): Int =
        ((argb shr 16 and 0xFF) * 299 + (argb shr 8 and 0xFF) * 587 + (argb and 0xFF) * 114) / 1000

    @Test
    fun vhsChangesTheContentOnlyWhenItWobbles() {
        val wobbled = renderVhs(1f)
        val still = renderVhs(0f)
        var brightest = 0
        var differing = 0
        val total = 270 * 480
        for (y in 0 until 540 step 2) for (x in 0 until 960 step 2) {
            val a = wobbled.getColor(x, y)
            brightest = maxOf(brightest, luma(a))
            if (a != still.getColor(x, y)) differing++
        }
        assertTrue(brightest > 60, "the VHS render is black (brightest sample $brightest)")
        assertTrue(differing > total / 50, "wobble 1 changed only $differing of $total samples")
        // Wobble 0 is the plain content: a white box on grey.
        assertTrue(luma(still.getColor(480, 270)) > 240, "the still box is not white")
        assertTrue(luma(still.getColor(10, 10)) in 0x50..0x70, "the still background is not grey")
    }
}
