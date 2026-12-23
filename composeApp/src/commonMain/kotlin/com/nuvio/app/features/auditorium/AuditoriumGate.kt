package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf // fork:auditorium crowd
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.lights.filmhooks.FilmHookEvent // fork:film-hooks
import com.nuvio.app.features.lights.filmhooks.FilmHookRules // fork:film-hooks
import com.nuvio.app.features.lights.filmhooks.FilmHooks // fork:film-hooks
import com.nuvio.app.features.player.PlayerAutoPlayMode
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.premiere.PremiereCanvas
import com.nuvio.app.features.premiere.PremiereLetters
import com.nuvio.app.features.premiere.PremiereOrder
import com.nuvio.app.features.premiere.PremiereOrderLine
import kotlinx.coroutines.async // fork:auditorium crowd
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull // fork:auditorium crowd

/** What the hall gate tells its caller (PrerollGateHook's prerollGateCleared). */
enum class AuditoriumGateResult {
    /** The hall owns the screen: the caller shows nothing else and holds the film back. */
    Holding,
    /** Done, or never needed: what comes next is the caller's (the full-screen pre-show, if eligible). */
    Cleared,
    /** Done, and the pre-show already played (or was skipped) on the hall's screen: do not play it again. */
    ClearedPreshowPlayed,
}

/**
 * [Letters]: through the title into the film's art (fork:premiere). [Back]: out of it again, and there is the hall. [Doors]:
 * house lights full, the curtain closes, the hall fills.
 */
private enum class HallStage { Letters, Back, Doors, Opening, Preshow, Glide, Done }

/** fork:auditorium crowd - how full the hall is and what TMDB said, chosen once per launch. */
private class CrowdChoice(val size: CrowdSize, val facts: CrowdFacts?)

/** fork:auditorium crowd - the crowd's own clocks, written by frame loops and read only by [HallWithCrowd]. */
private class CrowdClock {
    /** Seconds since the hall started; never stops (idle motion). */
    var timeSec by mutableFloatStateOf(0f)
    /** Ms into the pre-show (the gate's own clock stops there). */
    var preshowMs by mutableLongStateOf(0L)
    /** fork:auditorium reactions - the reaction the audience last heard, on [timeSec]'s clock, or null. */
    var heard: CrowdHeardAt? by mutableStateOf(null)
}

/** fork:auditorium crowd - the crowd's update interval while the pre-show plays (30 a second). */
private const val PRESHOW_CROWD_FRAME_NANOS = 33_000_000L

/** How long the gate waits for the film's TMDB facts before sizing the crowd without them. */
private const val CROWD_FACTS_WAIT_MS = 1_200L

/** fork:premiere - how far the camera goes in for a drawn card. */
private const val NEAR = 0.42f

/** One launch's hall: decided once, then driven by the clock and the keys. Never rebuilt for the same launch. */
private class HallState(
    val opens: Boolean,
    val preshowInHall: Boolean,
    val length: AuditoriumLength,
    val title: String,
    val artUrl: String?,
    /** fork:auditorium crowd - an audience for this launch (the setting on, the hall opens, not the drive-in). */
    val crowd: Boolean = false,
    val crowdSound: Boolean = false,
    val obstruct: Boolean = false,
    val seed: Int = 0,
    val reactions: Boolean = false, // fork:auditorium reactions
    /** fork:auditorium seat - choosing your seat in this hall (the setting on, a hall with seats), or null. */
    val seats: HallSeats? = null,
) {
    var stage by mutableStateOf(
        when {
            !opens -> HallStage.Done
            // No picture to go through the title into: the camera starts at the screen.
            artUrl == null -> HallStage.Back
            else -> HallStage.Letters
        },
    )
    /** fork:auditorium crowd - null until chosen ([chooseCrowd]); then fixed for the launch. */
    var crowdChoice: CrowdChoice? by mutableStateOf(null)
    /** Elapsed time in the current stage (Doors, Opening, Glide); 0 in the others. */
    var elapsedMs by mutableLongStateOf(0L)
    var preshowPlayed by mutableStateOf(false)
    /** fork:premiere - how far the camera has gone in for a drawn card, and where the glide starts from. */
    var near by mutableFloatStateOf(0f)
    private var glideFrom = 0f
    /** The frame time the current stage started at; -1 = take the next frame's. Clock-only, not drawn. */
    var stageStartNanos: Long = -1L

    private fun enter(next: HallStage) {
        stage = next
        elapsedMs = 0L
        stageStartNanos = -1L
    }

    /** fork:auditorium crowd - sizes the crowd from [facts] (null: unknown). Acts once: the size never changes mid-hall. */
    fun chooseCrowd(facts: CrowdFacts?) {
        if (crowdChoice != null) return
        val choice = CrowdChoice(CrowdRules.sizeFor(facts, AuditoriumCrowdFacts.nowYear()), facts)
        crowdChoice = choice
        // fork:auditorium seat - the same plan the hall draws, so the phone shows who sits where.
        seats?.let { it.planned(CrowdRules.plan(it.layout, choice.size, seed, AuditoriumRules.HALL, facts, obstruct)) }
    }

    /** fork:auditorium seat - a seat can be chosen in the doors and the opening, never once the pre-show starts. */
    fun seatOpen(): Boolean = seats != null && (stage == HallStage.Doors || stage == HallStage.Opening)

    /** The current stage's length on the clock (Doors, Opening, Glide). */
    fun stageEndMs(stage: HallStage): Long = when (stage) {
        HallStage.Letters -> AuditoriumRules.lettersMs(length)
        HallStage.Back -> AuditoriumRules.backMs(length)
        // Nobody to wait for: only the curtain closes.
        HallStage.Doors -> if (crowd) CrowdRules.doorsMs(length) else (AuditoriumRules.DOORS_CURTAIN_MS * 1.4f * length.scale).toLong()
        // After the doors the hall is already lit, so the opening skips its fade-in.
        HallStage.Opening -> AuditoriumRules.openingSettledMs(length, fromDoors = true)
        HallStage.Glide -> AuditoriumRules.glideMs(length)
        HallStage.Preshow, HallStage.Done -> Long.MAX_VALUE
    }

    /** The next stage: Doors -> Opening -> Preshow (hall mode) or Glide -> Done. */
    fun next() {
        when (stage) {
            HallStage.Letters -> enter(HallStage.Back)
            HallStage.Back -> enter(HallStage.Doors)
            HallStage.Doors -> enter(HallStage.Opening)
            HallStage.Opening -> enter(if (preshowInHall) HallStage.Preshow else HallStage.Glide)
            HallStage.Preshow -> { preshowPlayed = true; glideFrom = near; enter(HallStage.Glide) }
            HallStage.Glide -> enter(HallStage.Done)
            HallStage.Done -> Unit
        }
    }

    /** The pre-show on the hall's screen ended (played out or skipped inside it). Called repeatedly; acts once. */
    fun preshowFinished() {
        if (stage == HallStage.Preshow) next()
    }

    /** Escape / Back: the whole hall goes at once, straight to what comes next. */
    fun skipAll() {
        if (stage == HallStage.Done) return
        // Skipped during the pre-show counts as the pre-show done: Escape there skips that too, as it does full screen.
        if (stage == HallStage.Preshow) preshowPlayed = true
        enter(HallStage.Done)
    }

    fun frame(): AuditoriumFrame = when (stage) {
        HallStage.Letters -> AuditoriumRules.backFrame(0L, length)
        HallStage.Back -> AuditoriumRules.backFrame(elapsedMs, length)
        HallStage.Doors -> AuditoriumRules.doorsFrame(elapsedMs, length)
        HallStage.Opening -> AuditoriumRules.openingFrame(elapsedMs, length, fromDoors = true)
        // The settled hall, held while the pre-show plays on the screen. The camera and curtains are pinned so the
        // hall lays the pre-show out (it only does at camera 0 with the curtains fully open).
        HallStage.Preshow -> AuditoriumRules.openingFrame(AuditoriumRules.openingSettledMs(length), length)
            .copy(camera = near, curtain = 1f)
        HallStage.Glide -> AuditoriumRules.glideFrame(elapsedMs, length).let { it.copy(camera = glideFrom + (1f - glideFrom) * it.camera) }
        HallStage.Done -> AuditoriumRules.glideFrame(AuditoriumRules.glideMs(length), length)
    }

    /** fork:auditorium crowd - where the hall is, for the crowd; null once it is done. */
    fun crowdMoment(clock: CrowdClock, frame: AuditoriumFrame, videoOnScreen: Boolean): CrowdMoment? {
        val phase = when (stage) {
            HallStage.Letters, HallStage.Back, HallStage.Doors -> CrowdPhase.Doors
            HallStage.Opening -> CrowdPhase.Opening
            HallStage.Preshow -> CrowdPhase.Preshow
            HallStage.Glide -> CrowdPhase.Glide
            HallStage.Done -> return null
        }
        return CrowdMoment(
            phase = phase,
            elapsedMs = when (stage) {
                HallStage.Letters, HallStage.Back -> 0L
                HallStage.Preshow -> clock.preshowMs
                else -> elapsedMs
            },
            timeSec = clock.timeSec,
            houseLights = frame.houseLights,
            videoOnScreen = videoOnScreen,
            preshowPlayedMs = if (stage == HallStage.Glide) clock.preshowMs else 0L,
            reaction = if (stage == HallStage.Preshow) clock.heard?.at(clock.timeSec) else null, // fork:auditorium reactions
        )
    }
}

/**
 * fork:auditorium - the cinema hall in front of the film, in the same style as prerollGateCleared (and called from
 * it, so App.kt's player route keeps its one gate line).
 *
 * The order, when the hall opens for this launch ([AuditoriumRules.opensFor]):
 * - pre-show on the hall's screen ([AuditoriumSettings.preshowInHall] on and [preshowEligible]): opening (fade in,
 *   lights down, curtains part on the film's art) -> the pre-show plays on the screen ([preshow]) -> the glide into
 *   the screen, ending on black -> [AuditoriumGateResult.ClearedPreshowPlayed] (the caller skips its own pre-show).
 * - otherwise: opening -> glide -> [AuditoriumGateResult.Cleared], and the caller's full-screen pre-show (if any)
 *   follows from black. A full-screen pre-show before the hall would end on black and then open the hall again,
 *   and one after the hall is a cut from black to black, so the hall always comes first.
 *
 * Previously-on and the player come after either way (the caller's business).
 *
 * With [AuditoriumSettings.crowd] (fork:auditorium crowd, not at the drive-in) a doors phase comes first: the hall
 * fades in and holds with the house lights up and the curtains closed while the audience comes in, then the opening
 * carries on from there (without fading in again).
 *
 * Keys (a pad arrives as keys too): Enter, Space, Right, OK / A = the next stage (doors -> opening, opening ->
 * settled, glide -> done); fork:auditorium seat: during the doors with Choose your seat on, the four arrows (Right
 * included) move your seat instead;
 * during the pre-show they belong to the pre-show (skip this trailer). Escape, Back, B = skip the whole hall at once.
 * The hall can never hold the film for good: the opening and the glide run on the clock, and the pre-show has
 * its own per-item time-outs (PrerollGate) plus Escape, which this gate sees first whatever has focus inside it.
 *
 * Off ([AuditoriumSettings.enabled] false, or not a title it opens for), this composes nothing and returns
 * [AuditoriumGateResult.Cleared] from the first frame.
 */
@Composable
fun auditoriumGate(
    launchKey: String,
    launch: PlayerLaunch,
    /** fork:premiere - the film was started with Premiere on its page. */
    premiere: Boolean,
    /** The caller's pre-show would play for this launch (it is fresh and something in it is switched on). */
    preshowEligible: Boolean,
    /** The caller's pre-show, laid out on the hall's screen; it calls onDone when it has finished or was skipped. */
    preshow: @Composable (onDone: () -> Unit) -> Unit,
): AuditoriumGateResult {
    val state = remember(launchKey) {
        // A snapshot read, not collected: the plan is fixed for the launch, so a settings change mid-hall cannot
        // restart or reshape it.
        val settings = AuditoriumSettingsRepository.state.value
        val opens = AuditoriumRules.opensFor(
            settings = settings,
            premiere = premiere,
            metaType = launch.parentMetaType,
            initialPositionMs = launch.initialPositionMs,
            disableProgressTracking = launch.disableProgressTracking,
            isPlaylist = launch.autoPlayMode == PlayerAutoPlayMode.Playlist,
        )
        val crowd = opens && settings.crowd
        HallState(
            opens = opens,
            preshowInHall = settings.preshowInHall && preshowEligible,
            length = settings.length,
            title = launch.title,
            artUrl = launch.background?.takeIf { it.isNotBlank() } ?: launch.poster?.takeIf { it.isNotBlank() },
            crowd = crowd,
            crowdSound = crowd && settings.crowdSound,
            obstruct = settings.obstruct,
            seed = if (crowd) CrowdRules.seedFor(launch.parentMetaId) else 0,
            reactions = crowd && settings.reactions, // fork:auditorium reactions
            // fork:auditorium seat
            seats = if (opens && settings.pickSeat) {
                HallSeats(auditoriumSeatLayout(), launch.title, settings.usualSeat())
            } else {
                null
            },
        )
    }

    // fork:auditorium stubs - the hall opened for this film: its ticket stub (sized once the crowd is chosen).
    LaunchedEffect(launchKey) {
        if (state.opens) recordHallStub(launchKey, launch, state.crowd) { state.crowdChoice?.size }
    }
    // fork:auditorium stubs - the stub keeps the seat you chose (once it is recorded; every change after).
    LaunchedEffect(launchKey) {
        val seats = state.seats ?: return@LaunchedEffect
        TicketStubsRepository.state.first { TicketStubsRepository.stubFor(launchKey) != null }
        snapshotFlow { seats.seat }.collect { TicketStubsRepository.setSeat(launchKey, it) }
    }

    // fork:auditorium crowd - the film's TMDB facts size the crowd, if they are back in time; otherwise it is sized
    // without them. The load carries on either way, so the closing finds them in the cache.
    LaunchedEffect(launchKey) {
        if (!state.crowd) return@LaunchedEffect
        val loading = async { AuditoriumCrowdFacts.load(launch.parentMetaId, launch.parentMetaType) }
        val facts: CrowdFacts? = withTimeoutOrNull(CROWD_FACTS_WAIT_MS) { loading.await() }
        state.chooseCrowd(facts)
        loading.await()
    }

    // The clock. Keyed on the launch only: recomposition never restarts it, and a stage change from a key is
    // picked up on the next frame (the stage is re-read inside the frame callback).
    LaunchedEffect(launchKey) {
        if (!state.opens) return@LaunchedEffect
        while (state.stage != HallStage.Done) {
            if (state.stage == HallStage.Preshow) {
                // No clock while the pre-show plays: the frame is held; wait for it (or a key) to move on.
                snapshotFlow { state.stage }.first { it != HallStage.Preshow }
                continue
            }
            withFrameNanos { now ->
                val stage = state.stage
                if (stage == HallStage.Preshow || stage == HallStage.Done) return@withFrameNanos
                if (state.stageStartNanos < 0L) state.stageStartNanos = now
                val elapsed = (now - state.stageStartNanos) / 1_000_000L
                state.elapsedMs = elapsed
                if (elapsed >= state.stageEndMs(stage)) state.next()
                Unit
            }
        }
    }

    // Only the stage is read here: auditoriumGate returns a value, so it is not a restart scope of its own and
    // every state it reads recomposes its caller (App.kt's player route). The per-frame values (elapsedMs) are read
    // inside HallGateScreen, which recomposes alone.
    val stage = state.stage
    if (stage == HallStage.Done) {
        return if (state.preshowPlayed) AuditoriumGateResult.ClearedPreshowPlayed else AuditoriumGateResult.Cleared
    }
    HallGateScreen(launchKey = launchKey, state = state, launch = launch, preshow = preshow)
    return AuditoriumGateResult.Holding
}

/** The hall on screen while the gate holds: the per-frame part, its own restart scope. */
@Composable
private fun HallGateScreen(
    launchKey: String,
    state: HallState,
    launch: PlayerLaunch, // fork:film-hooks
    preshow: @Composable (onDone: () -> Unit) -> Unit,
) {
    val stage = state.stage
    // fork:film-hooks - tells Switchboard when the hall's lights go down (HALL_DIM), as this launch's film.
    LaunchedEffect(launchKey) {
        var previous: Float? = null
        snapshotFlow { state.frame().houseLights }.collect { lights ->
            val edge = previous?.let { FilmHookRules.hallEdge(it, lights) }
            previous = lights
            // Up only happens here on the way back out of the picture, and the room should not light up for that.
            if (edge == FilmHookEvent.HALL_DIM) {
                val isEpisode = launch.episodeNumber != null || launch.parentMetaType.equals("series", ignoreCase = true)
                FilmHooks.announce(edge, FilmHookRules.kindOf(false, isEpisode), launch.parentMetaId, 0L, launch.title)
            }
        }
    }
    // fork:auditorium crowd - the crowd's clocks and murmur (all per-frame, all in effects: nothing here recomposes).
    val crowdClock = remember(launchKey) { CrowdClock() }
    if (state.crowd) {
        LaunchedEffect(launchKey) {
            var start = -1L
            var written = -1L
            while (true) {
                withFrameNanos { now ->
                    if (start < 0L) start = now
                    // In the pre-show at most 30 updates a second: each one recomposes the hall, and a window redrawn
                    // flat out starved the trailer's first paint (heard, not seen; 2026-11-29). People move slowly.
                    if (state.stage != HallStage.Preshow || written < 0L || now - written >= PRESHOW_CROWD_FRAME_NANOS) {
                        written = now
                        crowdClock.timeSec = (now - start) / 1_000_000_000f
                    }
                }
            }
        }
        // The gate's clock stops in the pre-show; latecomers still need the time into it.
        LaunchedEffect(launchKey, stage) {
            if (stage != HallStage.Preshow) return@LaunchedEffect
            crowdClock.preshowMs = 0L
            var start = -1L
            var written = -1L
            while (true) {
                withFrameNanos { now ->
                    if (start < 0L) start = now
                    if (written < 0L || now - written >= PRESHOW_CROWD_FRAME_NANOS) {
                        written = now
                        crowdClock.preshowMs = (now - start) / 1_000_000L
                    }
                }
            }
        }
        // The murmur: from the doors, through the opening and the whole pre-show (a faint hush under the trailers, as
        // Nick asked), until the glide into the film starts. One audio line for all of it, never closed and reopened
        // around a trailer (that is what upsets the HDMI amp). This loop has its own frames, so it keeps updating in
        // the pre-show while the gate's clock waits. Leaving composition (Escape, the hall done) stops it too.
        LaunchedEffect(launchKey) {
            if (!state.crowdSound) return@LaunchedEffect
            if (snapshotFlow { state.stage }.first { it != HallStage.Letters && it != HallStage.Back } != HallStage.Doors) return@LaunchedEffect
            AuditoriumCrowdSound.start(state.seed)
            // fork:auditorium surround - who is walking, for the footsteps around you (the setting on only).
            val surround = AuditoriumSettingsRepository.state.value.surroundCrowd
            var space: CrowdSpaceTracker? = null
            try {
                while (true) {
                    withFrameNanos { }
                    val now = state.stage
                    if (now != HallStage.Doors && now != HallStage.Opening && now != HallStage.Preshow) break
                    val frame = state.frame()
                    // As the hall sees it: in the pre-show the frame is pinned settled, so the video is on the screen.
                    val moment = state.crowdMoment(crowdClock, frame, videoOnScreen = now == HallStage.Preshow) ?: break
                    val size = state.crowdChoice?.size ?: CrowdRules.sizeFor(null, AuditoriumCrowdFacts.nowYear())
                    AuditoriumCrowdSound.update(
                        CrowdRules.murmur(size, moment, state.length) * CrowdReactions.murmurScale(moment.reaction), // fork:auditorium reactions
                        CrowdRules.activity(size, moment, state.length),
                    )
                    val choice = state.crowdChoice // fork:auditorium surround
                    if (surround && choice != null) {
                        val tracker = space ?: CrowdSpaceTracker(AuditoriumRules.HALL, choice.size, state.seed, choice.facts, state.obstruct)
                        space = tracker
                        tracker.offer(moment, state.length)
                    }
                }
            } finally {
                AuditoriumCrowdSpace.clear() // fork:auditorium surround
                AuditoriumCrowdSound.stop()
            }
        }
    }
    // fork:auditorium screen-light - what is on the hall's screen lights the hall (and, in the pre-show, the room).
    val lightSettings = remember(launchKey) { AuditoriumSettingsRepository.state.value }
    val screenLight = rememberAuditoriumScreenLight(
        launchKey = launchKey,
        enabled = lightSettings.screenLight,
        roomFollows = lightSettings.roomFollowsScreen,
        artUrl = state.artUrl,
        preshowOnScreen = { state.stage == HallStage.Preshow },
    )
    // fork:auditorium reactions - the audience listens to the pre-show's trailers (AuditoriumCrowdListening.kt).
    if (state.reactions) {
        LaunchedEffect(launchKey, stage) {
            if (stage != HallStage.Preshow) return@LaunchedEffect
            AuditoriumListening.setWanted(true, state.crowdChoice?.facts?.genres.orEmpty())
            try {
                var lastSeq = AuditoriumListening.heard.value?.seq ?: 0
                AuditoriumListening.heard.collect { heard ->
                    if (heard == null || heard.seq == lastSeq) return@collect
                    lastSeq = heard.seq
                    crowdClock.heard = CrowdHeardAt(heard.kind, heard.strength, crowdClock.timeSec)
                    if (state.crowdSound) AuditoriumCrowdSound.react(heard.kind, heard.strength)
                }
            } finally {
                AuditoriumListening.setWanted(false)
            }
        }
    }
    state.seats?.let { seats -> PublishHallSeats(launchKey, seats) { state.seatOpen() } } // fork:auditorium seat
    val focus = remember(launchKey) { FocusRequester() }
    // Focus on the hall, so its keys land; again after the pre-show (whose own box held focus) leaves the screen.
    LaunchedEffect(launchKey, stage) {
        if (stage != HallStage.Preshow) runCatching { focus.requestFocus() }
    }
    // fork:premiere - nearer for what is drawn, so that it can be read; at the seat for a video.
    LaunchedEffect(launchKey, stage, PremiereOrder.drawn) {
        if (stage != HallStage.Preshow) return@LaunchedEffect
        val camera = Animatable(state.near)
        camera.animateTo(if (PremiereOrder.drawn) NEAR else 0f, tween(if (PremiereOrder.drawn) 1_100 else 650, easing = FanartMotion.Ease)) { state.near = value }
    }
    // fork:premiere - the running order; its words are kept while it goes, as the pre-show forgets them at its end.
    val words = remember(launchKey) { mutableStateOf(emptyList<String>()) }.let { kept ->
        if (PremiereOrder.parts.isNotEmpty() && kept.value != PremiereOrder.parts) kept.value = PremiereOrder.parts
        kept.value
    }
    val order = remember(launchKey) { Animatable(0f) }
    LaunchedEffect(launchKey, stage) { order.animateTo(if (stage == HallStage.Preshow) 1f else 0f, tween(500, easing = FanartMotion.Ease)) }
    val frame = state.frame()
    // Declared with its type so it is certainly a composable lambda.
    val preshowOnScreen: @Composable () -> Unit = { preshow { state.preshowFinished() } }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // fork:auditorium seat - during the doors the arrows move your seat (Right too; OK still goes on).
                val seatMove = if (state.stage == HallStage.Doors) state.seats?.let { seatMoveFor(event.key) } else null
                if (seatMove != null) {
                    state.seats?.move(seatMove)
                    return@onPreviewKeyEvent true
                }
                when (event.key) {
                    Key.Escape, Key.Back, Key.ButtonB -> {
                        state.skipAll()
                        true
                    }
                    Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionRight, Key.DirectionCenter, Key.ButtonA -> {
                        // The pre-show's own keys (skip this trailer, the trivia's answers) pass through to it.
                        if (state.stage == HallStage.Preshow) return@onPreviewKeyEvent false
                        state.next()
                        true
                    }
                    else -> false
                }
            },
    ) {
        // Laid out on the screen's real bounds. A trailer is a window of its own: PrerollGate waits for the camera to be
        // back at the seat before it opens one, and it is gone before the camera moves again.
        val screenContent: (@Composable () -> Unit)? =
            if (stage == HallStage.Preshow) preshowOnScreen else null
        if (state.crowd) {
            HallWithCrowd(state = state, clock = crowdClock, frame = frame, screenContent = screenContent, screenLight = screenLight.value) // fork:auditorium crowd, screen-light
        } else {
            AuditoriumHall(
                frame = frame,
                title = state.title,
                artUrl = state.artUrl,
                modifier = Modifier.fillMaxSize(),
                screenLight = screenLight.value, // fork:auditorium screen-light
                seat = state.seats?.seat, // fork:auditorium seat
                screenContent = screenContent,
            )
        }
        if (order.value > 0f) PremiereCanvas(Modifier.fillMaxSize()) { PremiereOrderLine(words, PremiereOrder.at, { order.value }) }
        if (stage == HallStage.Letters) {
            PremiereLetters(state.title, state.artUrl, at = { AuditoriumRules.lettersAt(state.elapsedMs, state.length) })
        }
    }
}

/**
 * fork:auditorium crowd - the hall with its audience. Its own restart scope: the crowd's clocks are read here, so in
 * the pre-show (where the gate's frame is held) only this recomposes each frame, not [HallGateScreen].
 */
@Composable
private fun HallWithCrowd(
    state: HallState,
    clock: CrowdClock,
    frame: AuditoriumFrame,
    screenContent: (@Composable () -> Unit)?,
    screenLight: ScreenLight? = null, // fork:auditorium screen-light
) {
    val choice = state.crowdChoice
    val moment = if (choice != null) state.crowdMoment(clock, frame, videoOnScreen = screenContent != null) else null
    val scene = if (choice != null && moment != null) {
        CrowdScene(
            size = choice.size,
            seed = state.seed,
            facts = choice.facts,
            obstruct = state.obstruct,
            length = state.length,
            moment = moment,
            seat = state.seats?.seat, // fork:auditorium seat
        )
    } else {
        null
    }
    AuditoriumHall(
        frame = frame,
        title = state.title,
        artUrl = state.artUrl,
        modifier = Modifier.fillMaxSize(),
        crowd = scene,
        screenLight = screenLight, // fork:auditorium screen-light
        seat = state.seats?.seat, // fork:auditorium seat
        screenContent = screenContent,
    )
}
