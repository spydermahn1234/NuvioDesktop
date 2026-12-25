package com.nuvio.app.features.tonight

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TonightTileArtTest {
    private fun title(id: String, backdrop: Boolean = true, library: Boolean = false, added: Long? = null, runtime: Int? = 100) =
        TonightTitle(
            type = "movie", id = id, name = id, kind = TonightKind.Film,
            backdrop = if (backdrop) "https://img/$id.jpg" else null,
            runtimeMinutes = runtime,
            origins = if (library) setOf(TonightOrigin.Library) else setOf(TonightOrigin.Trending),
            addedAtEpochMs = added,
        )

    @Test
    fun aDarkGreenBackdropStillGlowsBrightGreen() {
        val glow = glowColourOf(androidx.compose.ui.graphics.Color(0.05f, 0.22f, 0.08f))
        assertTrue(glow.green > 0.8f, "lifted to a bright green, got $glow")
        assertTrue(glow.green > glow.red && glow.green > glow.blue)
    }

}
