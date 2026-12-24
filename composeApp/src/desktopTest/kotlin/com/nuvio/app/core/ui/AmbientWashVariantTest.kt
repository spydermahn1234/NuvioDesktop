package com.nuvio.app.core.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.jetbrains.skia.Bitmap

/**
 * The wash variants exist to price each component of the ambient background against the frame
 * budget. Two things have to hold or the measurements they produce are worse than useless:
 *
 * 1. A variant that silently draws the same thing would be read as "that component is free", which
 *    is the exact opposite of the truth.
 * 2. Nothing may change what an ordinary user sees. A stray Ctrl+Shift+W must do nothing at all
 *    unless diagnostics are on.
 */
@OptIn(ExperimentalComposeUiApi::class)
class AmbientWashVariantTest {

    @AfterTest
    fun tearDown() {
        FrameBenchMode.debugSetProbesEnabled(true)
        // Cycle back to Full so ordering between tests cannot leak.
        while (AmbientWashProbe.variant != AmbientWashVariant.Full) AmbientWashProbe.cycle()
        FrameBenchMode.debugSetProbesEnabled(false)
        FrameBudget.debugReset()
    }

    @Test
    fun `diagnostics off means the shipped rendering, and an inert shortcut`() {
        FrameBenchMode.debugSetProbesEnabled(false)
        assertNull(AmbientWashProbe.cycle(), "cycling must do nothing while diagnostics are off")
        assertEquals(AmbientWashVariant.Full, AmbientWashProbe.effective())
    }

    @Test
    fun `cycling visits every variant and returns to full`() {
        FrameBenchMode.debugSetProbesEnabled(true)
        val seen = mutableListOf<AmbientWashVariant>()
        repeat(AmbientWashVariant.entries.size) { seen += AmbientWashProbe.cycle()!! }
        assertEquals(AmbientWashVariant.entries.toSet(), seen.toSet())
        assertEquals(
            AmbientWashVariant.Full,
            AmbientWashProbe.variant,
            "a full cycle must land back on the shipped rendering",
        )
    }

    private fun differs(a: Bitmap, b: Bitmap): Boolean {
        for (y in 0 until a.height) {
            for (x in 0 until a.width) {
                if (a.getColor(x, y) != b.getColor(x, y)) return true
            }
        }
        return false
    }
}
