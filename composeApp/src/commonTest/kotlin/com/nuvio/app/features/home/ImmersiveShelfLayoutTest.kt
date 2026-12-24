package com.nuvio.app.features.home

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImmersiveShelfLayoutTest {

    @Test
    fun `landscape TV shelf leaves more room for the hero`() {
        val portraitHeight = immersiveShelfHeightDp(
            viewportHeightDp = 1080f,
            landscapeMode = false,
        )
        val landscapeHeight = immersiveShelfHeightDp(
            viewportHeightDp = 1080f,
            landscapeMode = true,
        )

        assertEquals(440f, portraitHeight)
        assertEquals(340f, landscapeHeight)
        assertTrue(landscapeHeight < portraitHeight)
    }
}
