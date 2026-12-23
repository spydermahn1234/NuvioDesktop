package com.nuvio.app.features.home.fanart

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.touchlab.kermit.Logger
import com.nuvio.app.features.home.components.HomeHeroTrailerGate
import com.nuvio.app.features.home.components.HomeHeroTrailerSurface
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.ShelfTrailerRules
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.details.HeroTrailerAudioState
import com.nuvio.app.features.trailer.HeroTrailerMetadataService
import com.nuvio.app.features.trailer.TrailerPlaybackSource
import com.nuvio.app.features.trailer.resolveNextTrailerSourceAfterError
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * fork:fanart-look - stay on a title and its trailer plays over the whole screen.
 *
 * The picture is a native window: Compose can neither fade it nor draw over it. So it covers everything or nothing: it is
 * found and opened while the art and the words stand as they are, then the words go and the art goes black
 * ([FanartTrailerRules.LIGHTS_OUT_MS]), and only then the window shows, black at first, and its picture lifts out of the
 * black. Any key, or a move of the mouse, takes it away.
 */

internal object FanartTrailerRules {
    /** Still on one title this long before its trailer is looked up: time to read the story first. */
    const val WAIT_MS = 6_000L
    /** The words go and the art goes black in this time. */
    const val LIGHTS_OUT_MS = 500
    /** Then the trailer's picture lifts from black. */
    const val LIFT_MS = 700
    /** Frames for the lights to go out before the window may show (60 a second, and a few more). */
    const val LIGHTS_OUT_FRAMES = 34

    /** [spent]: the title whose trailer has ended, or that has none; it is not asked for again while it stays in focus. */
    fun mayStart(on: Boolean, still: Boolean, key: String?, spent: String?): Boolean = on && still && key != null && key != spent
}

/** What Home reads: [showing] is true from the moment the lights go out. */
@Stable
internal class FanartTrailerState {
    var showing by mutableStateOf(false)
        internal set
}

private val fanartTrailerLog = Logger.withTag("FanartTrailer")

/**
 * [still]: a place where a trailer may play, with nothing over it. [input]: Home's count of keys and moves; each one
 * stops the trailer and starts the wait again. [sound]: heard, at the trailers' own volume.
 */
@Composable
internal fun FanartTrailer(
    state: FanartTrailerState,
    card: ShelfCard?,
    on: Boolean,
    still: Boolean,
    sound: Boolean,
    input: Int,
    onEnded: () -> Unit,
    onPointer: () -> Unit,
    onGone: () -> Unit,
) {
    val awake by HomeHeroTrailerGate.homeActive.collectAsStateWithLifecycle()
    val volume by HeroTrailerAudioState.volume.collectAsStateWithLifecycle()
    val subject = remember(card) { ShelfTrailerRules.subject(card) }
    val key = subject?.key
    val may = still && awake
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf<Pair<String, TrailerPlaybackSource>?>(null) }
    var ready by remember { mutableStateOf(false) }
    // Decided once per trailer: your music goes on playing, so the trailer over it is silent.
    var heard by remember { mutableStateOf(false) }
    var spent by remember { mutableStateOf<String?>(null) }
    var freshSessionTried by remember { mutableStateOf(false) }
    val ended by rememberUpdatedState(onEnded)

    LaunchedEffect(key, on, may, input) {
        found = null
        ready = false
        freshSessionTried = false
        if (!FanartTrailerRules.mayStart(on, may, key, spent)) return@LaunchedEffect
        val asked = subject ?: return@LaunchedEffect
        delay(maxOf(FanartTrailerRules.WAIT_MS, HomeHeroTrailerGate.startupGraceRemainingMillis()))
        val source = HeroTrailerMetadataService.resolve(asked.type, asked.id)
        if (source == null) {
            fanartTrailerLog.i { "no trailer for ${asked.key}" }
            spent = asked.key
        } else {
            heard = sound && !MusicPlayback.player.state.value.isPlaying
            found = asked.key to source
        }
    }

    // The same frame the title, the place or a key says stop, the window leaves and its player is released.
    val playing = found?.takeIf { it.first == key && on && may }?.second
    SideEffect { state.showing = playing != null && ready }
    if (playing == null) return
    HomeHeroTrailerSurface(
        sourceUrl = playing.videoUrl,
        // Silent: the sound is not even fetched.
        sourceAudioUrl = if (heard) playing.audioUrl else null,
        sourceHeaders = playing.headers,
        playWhenReady = true,
        muted = !heard,
        volume = if (heard) volume else 0,
        backgroundColor = FanartInk.Dark,
        logoUrl = null,
        title = "",
        meta = "",
        description = "",
        modifier = Modifier.fillMaxSize(),
        navDismissEdge = "all",
        onReady = { ready = true },
        onEnded = {
            spent = key
            found = null
            ended()
        },
        onError = {
            val failed = found
            val s = subject
            if (!ready && failed != null && s != null) {
                // YouTube refused it: a fresh session once, then the other streams of the same trailer. The lights stay up.
                scope.launch {
                    val next = resolveNextTrailerSourceAfterError(failed.second, freshSessionTried) { refused ->
                        HeroTrailerMetadataService.replaceRefused(s.type, s.id, refused)
                    }
                    // A key or another title came first: nothing to start any more.
                    if (found !== failed) return@launch
                    if (next != null) {
                        freshSessionTried = next.triedFreshSession
                        found = failed.first to next.nextSource
                    } else {
                        fanartTrailerLog.i { "no stream left for ${failed.first}" }
                        spent = failed.first
                        found = null
                        HeroTrailerMetadataService.invalidate(s.type, s.id)
                    }
                }
                return@HomeHeroTrailerSurface
            }
            fanartTrailerLog.i { "trailer failed for $key" }
            spent = key
            found = null
            // The kept addresses may be what is dead: look again next time.
            subject?.let { s -> scope.launch { HeroTrailerMetadataService.invalidate(s.type, s.id) } }
        },
        onNavChromeDismiss = onPointer,
        onSurfaceDisposed = onGone,
        normalizeAudio = heard,
        chromeless = true,
        revealFadeMs = FanartTrailerRules.LIFT_MS,
        revealDelayFrames = FanartTrailerRules.LIGHTS_OUT_FRAMES,
    )
}
