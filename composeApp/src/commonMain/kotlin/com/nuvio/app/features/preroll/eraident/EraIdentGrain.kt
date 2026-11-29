// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import com.nuvio.app.features.auditorium.auditoriumGrainBrush
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * fork:era-ident - Grain on the whole pre-show (Settings > Pre-show > Era ident). True while a pre-show for a film made
 * before 1980 runs with that switch on: PrerollGate sets it once the year is known and clears it when the gate ends, and
 * each pre-show trailer or clip reads it at attach (EraGrainMpv). False the rest of the time, so the home hero and the
 * next film never inherit it.
 */
object EraIdentGrain {
    val active = MutableStateFlow(false)
}

/**
 * fork:era-ident - the grain over the pre-show's drawn parts (cards, trivia, idents). A new pattern 24 times a second,
 * as auditoriumGrainBrush draws it, so the clock only ticks at that rate; it stops when this leaves composition.
 */
@Composable
internal fun EraGrainOverlay(modifier: Modifier = Modifier) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var start = -1L
        while (true) {
            withFrameMillis { now ->
                if (start < 0L) start = now
                time = ((now - start) / GRAIN_FRAME_MS) * GRAIN_FRAME_MS / 1000f
            }
            delay(GRAIN_FRAME_MS)
        }
    }
    Canvas(modifier) {
        drawRect(auditoriumGrainBrush(time, 0.06f, 0.22f, size.height / 1080f))
    }
}

private const val GRAIN_FRAME_MS = 1_000L / 24L
