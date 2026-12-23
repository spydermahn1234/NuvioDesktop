package com.nuvio.app.features.auditorium

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ShaderBrush
import org.jetbrains.skia.RuntimeEffect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The one shader left of the old halls: the era idents' grain. */
class AuditoriumShadersTest {
    @Test
    fun theGrainCompilesAndBuilds() {
        assertNotNull(RuntimeEffect.makeForShader(AUDITORIUM_GRAIN_SKSL))
        val brush = auditoriumGrainBrush(3.5f, 0.045f, 0.42f, 1f)
        assertTrue(brush is ShaderBrush)
        assertNotNull((brush as ShaderBrush).createShader(Size(1920f, 1080f)))
        // Value equality, so an unchanged frame is not a new brush.
        assertEquals(auditoriumGrainBrush(1f, 0.1f, 0.2f, 1f), auditoriumGrainBrush(1f, 0.1f, 0.2f, 1f))
    }
}
