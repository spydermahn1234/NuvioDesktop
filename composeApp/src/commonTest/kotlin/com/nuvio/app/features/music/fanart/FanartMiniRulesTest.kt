// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartMiniRules.Word
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** fork:fanart-mini - the player outside Music. */
class FanartMiniRulesTest {
    @Test
    fun aWordThatDoesNothingIsNotThere() {
        assertEquals(listOf(Word.Play, Word.Next, Word.Previous, Word.Like, Word.Queue, Word.Stage), FanartMiniRules.words(signedIn = true, ahead = true))
        assertEquals(listOf(Word.Play, Word.Next, Word.Previous, Word.Stage), FanartMiniRules.words(signedIn = false, ahead = false))
    }

    @Test
    fun wordsSayWhatTheyDo() {
        assertEquals("Pause", FanartMiniRules.label(Word.Play, playing = true, liked = false))
        assertEquals("Play", FanartMiniRules.label(Word.Play, playing = false, liked = false))
        assertEquals("Liked", FanartMiniRules.label(Word.Like, playing = true, liked = true))
    }

    @Test
    fun theSongInFocusIsAlwaysSeen() {
        for (size in 1..20) for (at in 0 until size) {
            val top = FanartMiniRules.top(at, size)
            assertTrue(at in top until top + FanartMiniRules.ROWS)
            assertTrue(top == 0 || top + FanartMiniRules.ROWS <= size)
        }
    }
}
