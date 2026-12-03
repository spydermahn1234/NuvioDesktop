package com.spydermahn.nuvioremote
// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.

/**
 * fork:your-year - the slide Your Year in Nuvio shows on the TV, from its `YEAR 1` line: the step (from 1) of how
 * many, whether the story is paused, and the slide's heading, big words and the line under them ("" for none).
 */
data class YearInfo(val slide: Int, val slides: Int, val paused: Boolean, val kicker: String, val big: String, val small: String)

object YearLines {
    /**
     * `YEAR 0`, or `YEAR 1 <slide> <slides> <paused> <kicker> <big> <small>`; mirrors `yearLine` in the PC's
     * PhoneRemoteLibraryLines.kt (its PhoneRemoteYearTest): change both together.
     */
    fun parse(line: String): ServerLine? {
        val parts = line.trim().split(' ')
        if (parts.size < 2 || parts[0] != "YEAR") return null
        if (parts[1] != "1") return ServerLine.Year(null)
        if (parts.size < 8) return null
        val slide = parts[2].toIntOrNull()?.takeIf { it >= 1 } ?: return null
        val slides = parts[3].toIntOrNull()?.takeIf { it >= slide } ?: return null
        val paused = when (parts[4]) { "1" -> true; "0" -> false; else -> return null }
        fun text(i: Int) = parts[i].takeUnless { it == "-" || it.isBlank() }?.let(RemoteProtocol::decode).orEmpty()
        return ServerLine.Year(YearInfo(slide, slides, paused, text(5), text(6), text(7)))
    }
}
