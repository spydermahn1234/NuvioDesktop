// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

/**
 * fork:intermission - loops the interval tune ([IntervalTuneSynth]) while the interval is covering, faded in and out.
 * [start] while it plays does nothing; [stop] when it is not playing does nothing. Never throws.
 */
internal expect object IntervalTune {
    fun start()
    fun stop()
}
