// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

// fork:your-year: how a slide moves in. Each slide slides in from the right as it fades up, and its figures count up
// from zero; both restart on every step (YearStoryScreen keys them on the story's index).

object YearMotionRules {
    /** The slide's entrance: fade up and slide in over this long... */
    const val ENTER_MS = 400

    /** ...from this far to the right. */
    const val ENTER_DP = 48

    /** A figure counts up from zero over this long. */
    const val COUNT_MS = 900

    /**
     * [number] ("4,210", "38") counted up to [share] (0..1) of its value, grouped as the story groups it: "4,210" at 0.5
     * is "2,105". A number with no digits comes back unchanged, as does any number at a share of 1 or more.
     */
    fun countUp(number: String, share: Float): String {
        if (share >= 1f) return number
        val digits = number.filter { it in '0'..'9' }
        val value = digits.toLongOrNull() ?: return number
        return YearTimeline.grouped((value * share.coerceAtLeast(0f).toDouble()).toLong())
    }
}
