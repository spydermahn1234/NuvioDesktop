package com.nuvio.app.features.music.year
// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.

import java.util.TimeZone

/** fork:your-year - the desktop side of Your Year in Nuvio. Started in Main.kt. */
object YearDesktop {
    fun start() {
        // The year is read in this PC's time zone (summer time included).
        YearClocks.local = YearClock { TimeZone.getDefault().getOffset(it).toLong() }
    }
}
