// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.auditorium.AuditoriumIntermissionHall
import com.nuvio.app.features.auditorium.AuditoriumIntermissionRules
import com.nuvio.app.features.auditorium.AuditoriumSettingsRepository
import com.nuvio.app.features.lights.filmhooks.FilmHookEvent
import com.nuvio.app.features.lights.filmhooks.FilmHookKind
import com.nuvio.app.features.lights.filmhooks.FilmHooks

/** fork:intermission - how long the picture (the HUD's black) and the card each take to fade. */
internal const val INTERMISSION_FADE_MS = 600

/**
 * fork:intermission - the plain card over the paused film: black, "INTERMISSION", the film's title and the
 * countdown (IntermissionController.check publishes it each second). Fades in on Covering and out on Reopening.
 * OK, Back and their pad buttons are Back now, so Back never leaves the player (as AuditoriumClosing's keys).
 * Draws nothing unless the controller is covering. With The Auditorium on, for a film, the hall instead
 * (AuditoriumIntermissionHall: curtains close, lights up, and back). Either way one HALL_UP and one HALL_DIM.
 */
@Composable
fun IntermissionLayer(modifier: Modifier = Modifier) {
    val phase = IntermissionController.state
    if (phase != IntermissionPhase.Covering && phase != IntermissionPhase.Reopening) return
    val request by IntermissionController.request.collectAsState()
    val hall = remember {
        AuditoriumIntermissionRules.shows(AuditoriumSettingsRepository.state.value, request?.metaType.orEmpty())
    }
    val hooks = remember { IntermissionHallHooks(request?.metaId.orEmpty(), request?.title.orEmpty()) }
    DisposableEffect(Unit) { onDispose { hooks.on(FilmHookEvent.HALL_DIM) } } // played by hand, or ended: lights down
    val fade = remember { Animatable(0f) }
    LaunchedEffect(phase) {
        if (hall) return@LaunchedEffect
        hooks.on(if (phase == IntermissionPhase.Covering) FilmHookEvent.HALL_UP else FilmHookEvent.HALL_DIM)
        fade.animateTo(if (phase == IntermissionPhase.Covering) 1f else 0f, tween(INTERMISSION_FADE_MS))
        if (phase == IntermissionPhase.Covering) IntermissionController.lightsUp() // the interval tune
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val keyed = modifier
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Escape, Key.Back, Key.ButtonB,
                    Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter, Key.ButtonA -> {
                        IntermissionController.backNow()
                        true
                    }
                    else -> false
                }
            }
    if (hall) {
        AuditoriumIntermissionHall(
            reopening = phase == IntermissionPhase.Reopening,
            metaId = request?.metaId.orEmpty(),
            title = request?.title.orEmpty(),
            artUrl = request?.artUrl,
            countdown = IntermissionRules.countdownLabel(request?.remainingMs ?: 0L),
            onHallEdge = { edge ->
                hooks.on(edge)
                if (edge == FilmHookEvent.HALL_UP) IntermissionController.lightsUp() // the interval tune
            },
            modifier = keyed,
        )
        return
    }
    Column(
        modifier = keyed
            .graphicsLayer { alpha = fade.value }
            .padding(48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "INTERMISSION",
            color = Color.White,
            fontSize = 64.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 12.sp,
            textAlign = TextAlign.Center,
        )
        val title = request?.title.orEmpty()
        if (title.isNotBlank()) {
            Text(
                text = title,
                color = Color(0xFFC8C8D0),
                fontSize = 26.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 20.dp),
            )
        }
        Text(
            text = IntermissionRules.countdownLabel(request?.remainingMs ?: 0L),
            color = Color.White,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 36.dp),
        )
    }
}

/** fork:intermission - one interval's HALL_UP and then HALL_DIM for film hooks, each at most once (FilmHooks checks its switch). */
private class IntermissionHallHooks(private val metaId: String, private val title: String) {
    private var up = false
    private var dimmed = false

    fun on(event: FilmHookEvent) {
        if (event == FilmHookEvent.HALL_UP && !up) {
            up = true
        } else if (event == FilmHookEvent.HALL_DIM && up && !dimmed) {
            dimmed = true
        } else {
            return
        }
        FilmHooks.announce(event, FilmHookKind.Film, metaId, 0L, title)
    }
}
