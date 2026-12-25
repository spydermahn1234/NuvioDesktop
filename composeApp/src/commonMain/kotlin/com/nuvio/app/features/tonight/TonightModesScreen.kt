package com.nuvio.app.features.tonight

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip

/*
 * fork:tonight - phase 2 of design-notes/tonight-picker.md: Coin Toss and Knockout. Fixed boxes
 * throughout (design rules): a missing poster, a long title or an empty veto panel never moves
 * anything else.
 */

/** "2016 · 1h 56m · ends 23:06" for a film, "Next: S2 E4 · 30 min eps · 3 before bed" for a show. */
internal fun TonightTitle.tonightMetaLine(clock: TonightClock, minutesUntilBed: Int): String {
    val parts = mutableListOf<String>()
    when (kind) {
        TonightKind.Film -> {
            year?.let { parts += it.toString() }
            minutesTonight()?.let { minutes ->
                parts += if (resumeMinutesLeft != null) "${lengthLabel(minutes)} left" else lengthLabel(minutes)
            }
            endsAtLabel(clock.minuteOfDay)?.let { parts += "ends $it" }
        }
        TonightKind.Show -> {
            parts += nextEpisodeLabel?.let { "Next: $it" } ?: "Series"
            runtimeMinutes?.let { minutes ->
                parts += "$minutes min eps"
                if (minutesUntilBed > 0) parts += "${tonightEpisodesBeforeBed(minutes, minutesUntilBed)} before bed"
            }
        }
    }
    return parts.joinToString(" · ")
}

// ---- Coin Toss ---------------------------------------------------------------------------------

// ---- Knockout ----------------------------------------------------------------------------------
