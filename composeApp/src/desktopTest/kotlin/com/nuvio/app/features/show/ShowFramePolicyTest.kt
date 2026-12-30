// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShowFramePolicyTest {
    private val colour = ShowPage.Setup(ShowStep.Colour)

    @Test fun onlyTheSettledColourPickerCanSleep() {
        assertTrue(ShowFramePolicy.canIdle(colour, false, 0, 0))
        assertFalse(ShowFramePolicy.canIdle(colour, true, 0, 0))
        assertFalse(ShowFramePolicy.canIdle(colour, false, 1, 0))
        assertFalse(ShowFramePolicy.canIdle(colour, false, 0, null))
        for (page in listOf(ShowPage.Trailer, ShowPage.Reveal, ShowPage.Scene(ShowItem.Stage),
            ShowPage.Setup(ShowStep.Titles), ShowPage.Setup(ShowStep.Places), ShowPage.Setup(ShowStep.Links),
            ShowPage.Setup(ShowStep.Film), ShowPage.Setup(ShowStep.Evening), null)) {
            assertFalse(ShowFramePolicy.canIdle(page, false, 0, 0))
        }
    }

    @Test fun introAndEveryEaseMustFinishBeforeSleeping() {
        assertFalse(ShowFramePolicy.colourComplete(1179f, 7, 2, false))
        assertTrue(ShowFramePolicy.colourComplete(1180f, 7, 2, false))
        assertFalse(ShowFramePolicy.colourComplete(3000f, 7, 2, true))
        assertFalse(ShowFramePolicy.colourComplete(1500f, 25, 2, false))
        assertTrue(ShowFramePolicy.colourComplete(1920f, 25, 2, false))
    }

    @Test fun aSettledPickerMakesNoMoreScheduledFrames() {
        var frames = 0
        var painted: Int? = null
        for (ms in 0..60_000 step 16) {
            if (ShowFramePolicy.canIdle(colour, false, 0, painted)) continue
            frames++
            if (ShowFramePolicy.colourComplete(ms.toFloat(), 7, 2, false)) painted = 0
        }
        assertEquals(75, frames)
        assertTrue(ShowFramePolicy.canIdle(colour, false, 0, painted))
        assertFalse(ShowFramePolicy.canIdle(colour, false, 1, painted))
    }
}
