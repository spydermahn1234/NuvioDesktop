// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

/** The colour picker has no clock or drifting artwork; every other page stays live. */
internal object ShowFramePolicy {
    fun isColour(page: ShowPage?): Boolean = page is ShowPage.Setup && page.step == ShowStep.Colour

    fun colourComplete(ms: Float, colours: Int, words: Int, easing: Boolean): Boolean =
        !easing && ms >= maxOf(600f + (colours - 1).coerceAtLeast(0) * 55f,
            500f + 420f, 700f + (words - 1).coerceAtLeast(0) * 60f + 420f)

    fun canIdle(page: ShowPage?, transitioning: Boolean, accent: Int, paintedAccent: Int?): Boolean =
        isColour(page) && !transitioning && paintedAccent == accent
}
