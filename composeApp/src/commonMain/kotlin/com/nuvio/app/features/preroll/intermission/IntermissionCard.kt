// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

/** fork:intermission - how long the picture (the HUD's black) and the card each take to fade. */
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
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
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.lights.filmhooks.FilmHookEvent
import com.nuvio.app.features.lights.filmhooks.FilmHookKind
import com.nuvio.app.features.lights.filmhooks.FilmHooks
import com.nuvio.app.features.premiere.PremiereArt
import com.nuvio.app.features.premiere.PremiereCanvas
import com.nuvio.app.features.premiere.PremiereRules
import com.nuvio.app.features.premiere.rememberCardClock
import com.nuvio.app.features.premiere.rises

internal const val INTERMISSION_FADE_MS = 600

/**
 * fork:intermission - the card over the paused film in the fan-art look: its art, dark, with what is left of the interval as tall
 * as the page, heavy minutes and thin seconds that roll (IntermissionController.check publishes it each second). Fades in on Covering and out on Reopening.
 * OK, Back and their pad buttons are Back now, so Back never leaves the player (as AuditoriumClosing's keys).
 * Draws nothing unless the controller is covering. One HALL_UP and one HALL_DIM.
 */
@Composable
fun IntermissionLayer(modifier: Modifier = Modifier) {
    val phase = IntermissionController.state
    if (phase != IntermissionPhase.Covering && phase != IntermissionPhase.Reopening) return
    val request by IntermissionController.request.collectAsState()
    val hooks = remember { IntermissionHallHooks(request?.metaId.orEmpty(), request?.title.orEmpty()) }
    DisposableEffect(Unit) { onDispose { hooks.on(FilmHookEvent.HALL_DIM) } } // played by hand, or ended: lights down
    val fade = remember { Animatable(0f) }
    LaunchedEffect(phase) {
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
    val (minutes, seconds) = PremiereRules.clock(request?.remainingMs ?: 0L)
    Box(keyed.graphicsLayer { alpha = fade.value }) {
        val clock = rememberCardClock(Unit)
        PremiereArt(request?.artUrl, dark = 0.6f, drift = { (clock.value % 120_000L / 60_000f).let { if (it > 1f) 2f - it else it } })
        PremiereCanvas {
            Row(Modifier.offset(60.dp, 56.dp).rises(clock, 200, dy = -40f), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                FanartText("Intermission", 48, FontWeight.Black, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
                request?.title?.takeIf { it.isNotBlank() }?.let {
                    FanartText("/", 40, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                    FanartText(it, 40, FontWeight.ExtraLight, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
                }
            }
            // The minutes stand and the seconds roll; each has its own half of the page.
            Row(Modifier.offset(y = 170.dp).width(1920.dp).rises(clock, 0, 900, dy = 90f)) {
                FanartText(minutes, 600, FontWeight.Black, FanartInk.Light, Modifier.width(930.dp), shadow = true, lineHeight = 1.1f, align = TextAlign.End)
                Box(Modifier.offset(x = 60.dp).width(930.dp)) {
                    AnimatedContent(
                        seconds, label = "seconds", contentAlignment = Alignment.CenterStart,
                        transitionSpec = {
                            (slideInVertically(tween(420, easing = FanartMotion.Ease)) { it / 4 } + fadeIn(tween(300)))
                                .togetherWith(slideOutVertically(tween(420, easing = FanartMotion.Ease)) { -it / 4 } + fadeOut(tween(240)))
                                .using(SizeTransform(clip = false))
                        },
                    ) { FanartText(it, 600, FontWeight.ExtraLight, FanartInk.Light, shadow = true, lineHeight = 1.1f) }
                }
            }
            FanartText(
                "OK brings the film back", 40, FontWeight.ExtraLight, FanartInk.Light,
                Modifier.offset(60.dp, 960.dp).width(1800.dp).rises(clock, 600, dy = 30f), shadow = true, align = TextAlign.End,
            )
        }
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
