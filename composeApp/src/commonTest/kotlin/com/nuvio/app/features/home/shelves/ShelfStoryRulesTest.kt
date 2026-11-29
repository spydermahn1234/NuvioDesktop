// fork:shelf-details legibility
package com.nuvio.app.features.home.shelves

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShelfStoryRulesTest {
    @Test
    fun unknownOrCalmArtGetsNoBoost() {
        assertEquals(0f, ShelfStoryRules.boost(null, null))
        assertEquals(0f, ShelfStoryRules.boost(0.05f, 0.03f))
    }

    @Test
    fun brightArtGetsTheFullBoost() {
        assertEquals(ShelfStoryRules.MAX_BOOST, ShelfStoryRules.boost(0.4f, 0.35f))
    }

    @Test
    fun busyArtGetsMoreThanCalmArtOfTheSameBrightness() {
        // A dark frame with bright points (fairy lights): the spread asks for more scrim than the level alone.
        val busy = ShelfStoryRules.boost(0.12f, 0.0f)
        val calm = ShelfStoryRules.boost(0.12f, 0.11f)
        assertTrue(busy > calm)
        assertTrue(busy <= ShelfStoryRules.MAX_BOOST)
    }

    @Test
    fun boostGrowsWithBrightness() {
        val low = ShelfStoryRules.boost(0.1f, 0.1f)
        val high = ShelfStoryRules.boost(0.2f, 0.2f)
        assertTrue(high > low)
        assertTrue(low > 0f)
    }
}
