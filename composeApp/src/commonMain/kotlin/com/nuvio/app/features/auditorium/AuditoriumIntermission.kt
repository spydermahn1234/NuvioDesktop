package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's intermission in the Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.lights.filmhooks.FilmHookEvent
import com.nuvio.app.features.lights.filmhooks.FilmHookRules

/**
 * fork:intermission - the interval in the hall. [closeFrame] is the closing without its fade to black: the camera
 * pulls back out of the screen, the curtains close over the film's art and the house lights come up, and the hall
 * holds there, lit and shut, for the countdown. [reopenFrame] starts on that frame: the lights go down and the
 * curtains part (the opening's ramps, from the lit hall), then the glide back into the screen, ending on black.
 */
object AuditoriumIntermissionRules {
    /** The close's length: the closing up to where its fade would start. */
    fun closeMs(length: AuditoriumLength): Long = (AuditoriumRules.CLOSE_FADE_START * length.scale).toLong()

    /** The reopen's length: the opening from the lit hall to settled, then the glide. */
    fun reopenMs(length: AuditoriumLength): Long =
        AuditoriumRules.openingSettledMs(length, fromDoors = true) + AuditoriumRules.glideMs(length)

    fun closeFrame(elapsedMs: Long, length: AuditoriumLength): AuditoriumFrame =
        AuditoriumRules.closingFrame(elapsedMs.coerceIn(0L, closeMs(length)), length)

    fun reopenFrame(elapsedMs: Long, length: AuditoriumLength): AuditoriumFrame {
        val settled = AuditoriumRules.openingSettledMs(length, fromDoors = true)
        val at = elapsedMs.coerceAtLeast(0L)
        return if (at < settled) {
            AuditoriumRules.openingFrame(at, length, fromDoors = true)
        } else {
            AuditoriumRules.glideFrame(at - settled, length)
        }
    }

    /** The hall instead of the plain card: The Auditorium on, and a film. */
    fun shows(settings: AuditoriumSettings, metaType: String): Boolean =
        settings.enabled && AuditoriumRules.isFilm(metaType)
}

/** fork:intermission - how long the film waits under the hall's reopen; 0 when the plain card is shown instead. */
fun auditoriumIntermissionReopenMs(metaType: String): Long {
    val settings = AuditoriumSettingsRepository.state.value
    return if (AuditoriumIntermissionRules.shows(settings, metaType)) AuditoriumIntermissionRules.reopenMs(settings.length) else 0L
}

/**
 * fork:intermission - IntermissionLayer's hall: [AuditoriumIntermissionRules.closeFrame] until [reopening], then
 * [AuditoriumIntermissionRules.reopenFrame], in the film's hall (themeFor), from the usual seat, with the film's art
 * and [countdown] under the screen. No crowd. [onHallEdge] gets FilmHookRules.hallEdge of the house lights, as
 * AuditoriumClosing does.
 */
@Composable
fun AuditoriumIntermissionHall(
    reopening: Boolean,
    metaId: String,
    title: String,
    artUrl: String?,
    countdown: String,
    onHallEdge: (FilmHookEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = remember { AuditoriumSettingsRepository.state.value }
    val theme = remember(metaId) { AuditoriumRules.themeFor(settings.theme, metaId) }
    val seat = remember { settings.usualSeat() }
    var closeAt by remember { mutableLongStateOf(0L) }
    var reopenAt by remember { mutableLongStateOf(-1L) } // -1 until the reopen's first frame
    LaunchedEffect(reopening) {
        val total = if (reopening) {
            AuditoriumIntermissionRules.reopenMs(settings.length)
        } else {
            AuditoriumIntermissionRules.closeMs(settings.length)
        }
        var start = -1L
        var elapsed = 0L
        while (elapsed < total) {
            withFrameNanos { now ->
                if (start < 0L) start = now
                elapsed = (now - start) / 1_000_000L
            }
            if (reopening) reopenAt = elapsed else closeAt = elapsed
        }
    }
    LaunchedEffect(Unit) {
        var previous: Float? = null
        snapshotFlow { intermissionFrame(closeAt, reopenAt, settings.length).houseLights }.collect { lights ->
            val edge = previous?.let { FilmHookRules.hallEdge(it, lights) }
            previous = lights
            if (edge != null) onHallEdge(edge)
        }
    }
    Box(modifier = modifier) {
        AuditoriumHall(
            frame = intermissionFrame(closeAt, reopenAt, settings.length),
            theme = theme,
            title = title,
            artUrl = artUrl,
            modifier = Modifier.fillMaxSize(),
            seat = seat,
        )
        if (reopenAt < 0L) {
            Text(
                text = countdown,
                color = Color.White,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 12f)),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp),
            )
        }
    }
}

private fun intermissionFrame(closeAt: Long, reopenAt: Long, length: AuditoriumLength): AuditoriumFrame =
    if (reopenAt >= 0L) {
        AuditoriumIntermissionRules.reopenFrame(reopenAt, length)
    } else {
        AuditoriumIntermissionRules.closeFrame(closeAt, length)
    }
