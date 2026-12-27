package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow // fork:film-hooks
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
import com.nuvio.app.features.lights.filmhooks.FilmHookRules // fork:film-hooks
import com.nuvio.app.features.lights.filmhooks.FilmHooks // fork:film-hooks
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.player.PlayerAutoPlayMode
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.premiere.Premiere
import com.nuvio.app.features.premiere.PremiereNextLine
import com.nuvio.app.features.premiere.PremiereTicket
import com.nuvio.app.features.premiere.PremiereWhatNext
import com.nuvio.app.features.premiere.rememberCardClock
import com.nuvio.app.features.premiere.slashedIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first // fork:auditorium crowd

/**
 * One closing: the film [launchId] ended by itself and its hall closes before [onFinished] leaves the player route
 * (the same pop App.kt did before). [finished] is set the moment that has been called, after which the route draws
 * black until it goes; it never draws its player again.
 */
class AuditoriumClosingRequest internal constructor(
    val launchId: Long,
    val title: String,
    val artUrl: String?,
    val length: AuditoriumLength,
    internal val onFinished: () -> Unit,
    /** fork:premiere - the film's ticket, torn when the curtain has closed; null: none was made. */
    internal val stub: TicketStub? = null,
    /** fork:premiere - what could be watched after it. */
    internal val next: List<PremiereNextLine> = emptyList(),
    /** fork:auditorium crowd - the audience filing out, or null (the setting off). */
    internal val crowd: ClosingCrowd? = null,
    /** fork:auditorium seat - the usual seat, so the camera pulls back to where you sat; null behind the last row. */
    internal val seat: SeatChoice? = null,
) {
    /** The lit hold before the fade while the audience leaves (Normal-length ms); 0 without a crowd. */
    internal val lingerMs: Long get() = if (crowd != null) CrowdRules.CLOSING_LINGER_MS else 0L

    var finished by mutableStateOf(false)
        internal set
}

/** fork:auditorium crowd - the closing's audience: the same film's crowd as its opening (same seed, size from the facts). */
internal class ClosingCrowd(
    val size: CrowdSize,
    val seed: Int,
    val facts: CrowdFacts?,
    val obstruct: Boolean,
    val sound: Boolean,
    val reactions: Boolean = false, // fork:auditorium reactions - the applause
)

/**
 * fork:auditorium - the closing's state. Snapshot state (not only a flow) on purpose: App.kt's player route reads
 * [current] in the same composition in which it stops publishing the player to PlayerHostLayer, and a flow
 * collected into state lags a frame, in which the route would hand the player back to the layer (and start the
 * film again). [request] mirrors it for anything outside composition.
 */
object AuditoriumClosingController {
    var current: AuditoriumClosingRequest? by mutableStateOf(null)
        private set
    private val _request = MutableStateFlow<AuditoriumClosingRequest?>(null)
    val request: StateFlow<AuditoriumClosingRequest?> = _request.asStateFlow()

    private fun set(value: AuditoriumClosingRequest?) {
        current = value
        _request.value = value
    }

    /** fork:film-guide - whether [startFor] would close the hall and have something to say after it; changes nothing. */
    fun whatNextFollows(launchId: Long, launch: PlayerLaunch): Boolean = AuditoriumRules.closesFor(
        settings = AuditoriumSettingsRepository.state.value,
        premiere = Premiere.isOne(launchId.toString()),
        metaType = launch.parentMetaType,
        endedNaturally = true,
        isPlaylist = launch.autoPlayMode == PlayerAutoPlayMode.Playlist,
    ) && nextAfter(launch).isNotEmpty()

    /**
     * From the natural-end path (App.kt's onPlaybackCompleted): starts the closing for [launch] and returns true when
     * [AuditoriumRules.closesFor] says it closes; false (and nothing changes) otherwise, the feature off included.
     */
    fun startFor(launchId: Long, launch: PlayerLaunch, onFinished: () -> Unit): Boolean {
        TicketStubsRepository.markFinished(launchId.toString()) // fork:auditorium stubs - played to its natural end
        val settings = AuditoriumSettingsRepository.state.value
        val closes = AuditoriumRules.closesFor(
            settings = settings,
            premiere = Premiere.isOne(launchId.toString()),
            metaType = launch.parentMetaType,
            endedNaturally = true,
            isPlaylist = launch.autoPlayMode == PlayerAutoPlayMode.Playlist,
        )
        if (!closes) return false
        // fork:auditorium crowd - the facts were loaded by the opening, if it ran; peek only (the closing cannot wait).
        val crowd = if (settings.crowd) {
            val facts = AuditoriumCrowdFacts.peek(launch.parentMetaId)
            ClosingCrowd(
                size = CrowdRules.sizeFor(facts, AuditoriumCrowdFacts.nowYear()),
                seed = CrowdRules.seedFor(launch.parentMetaId),
                facts = facts,
                obstruct = settings.obstruct,
                sound = settings.crowdSound,
                reactions = settings.reactions, // fork:auditorium reactions
            )
        } else {
            null
        }
        set(
            AuditoriumClosingRequest(
                launchId = launchId,
                title = launch.title,
                artUrl = launch.background?.takeIf { it.isNotBlank() } ?: launch.poster?.takeIf { it.isNotBlank() },
                length = settings.length,
                onFinished = onFinished,
                stub = TicketStubsRepository.stubFor(launchId.toString()),
                next = nextAfter(launch),
                crowd = crowd,
                seat = settings.usualSeat(), // fork:auditorium seat
            ),
        )
        return true
    }

    /** The closing played out, or was skipped: leave the route. Acts once; true when it did. */
    fun finish(launchId: Long? = null): Boolean {
        val active = current ?: return false
        if (active.finished || (launchId != null && active.launchId != launchId)) return false
        active.finished = true
        active.onFinished()
        return true
    }

    /** The app's own Back (DesktopNavigationGestureBridge) during a closing: finish it, the way the closing's keys do. */
    fun finishFromBack(): Boolean = finish()

    /** Whether [launchId]'s route must draw the closing (or black after it) instead of its player. */
    fun owns(launchId: Long): Boolean = current?.launchId == launchId

    /** The route went (however): forget its closing, without calling anything. */
    internal fun drop(request: AuditoriumClosingRequest) {
        if (current === request) set(null)
    }
}

/**
 * fork:auditorium - App.kt's player route asks this before drawing its player: true while [launchId] is closing (or
 * has closed and is leaving), in which case the closing has been drawn here and the route draws nothing else.
 * False, and nothing is composed, in every other case.
 */
@Composable
fun auditoriumClosingShown(launchId: Long): Boolean {
    val request = AuditoriumClosingController.current?.takeIf { it.launchId == launchId } ?: return false
    DisposableEffect(request) {
        onDispose { AuditoriumClosingController.drop(request) }
    }
    if (request.finished) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black))
    } else {
        AuditoriumClosing(request = request, modifier = Modifier.fillMaxSize())
    }
    return true
}

/** The closing, full screen: [AuditoriumRules.closingFrame] over [AuditoriumRules.closingMs], then the finish. */
@Composable
private fun AuditoriumClosing(request: AuditoriumClosingRequest, modifier: Modifier = Modifier) {
    var elapsedMs by remember(request) { mutableLongStateOf(0L) }
    // fork:premiere - with something after it, the hall stays lit and shut behind that instead of going black.
    val totalMs = remember(request) {
        val all = AuditoriumRules.closingMs(request.length, request.lingerMs)
        if (request.stub == null && request.next.isEmpty()) all
        else all - ((AuditoriumRules.CLOSE_END - AuditoriumRules.CLOSE_FADE_START) * request.length.scale).toLong()
    }
    var part by remember(request) { mutableStateOf(ClosingPart.Hall) }
    var line by remember(request) { mutableIntStateOf(0) }
    fun go() {
        val to = when (part) {
            ClosingPart.Hall -> if (request.stub != null) ClosingPart.Ticket else ClosingPart.Next
            else -> ClosingPart.Next
        }
        if (part == ClosingPart.Next || to == ClosingPart.Next && request.next.isEmpty()) AuditoriumClosingController.finish(request.launchId) else part = to
    }
    fun open(i: Int) {
        val chosen = request.next.getOrNull(i) ?: return
        if (AuditoriumClosingController.finish(request.launchId)) Premiere.open(chosen.type, chosen.id)
    }
    val light = rememberAuditoriumScreenLight(
        launchKey = "closing${request.launchId}", enabled = remember { AuditoriumSettingsRepository.state.value.screenLight },
        roomFollows = false, artUrl = request.artUrl, preshowOnScreen = { false },
    )
    val partClock = rememberCardClock(part)
    LaunchedEffect(request, part) {
        if (part == ClosingPart.Ticket) {
            delay(TicketStubMomentRules.TOTAL_MS)
            go()
        }
    }
    // Nobody chose anything: the film's page again, rather than one picture all night.
    LaunchedEffect(request, part, line) {
        if (part == ClosingPart.Next) {
            delay(NEXT_IDLE_MS)
            AuditoriumClosingController.finish(request.launchId)
        }
    }
    LaunchedEffect(request) {
        var start = -1L
        while (elapsedMs < totalMs) {
            withFrameNanos { now ->
                if (start < 0L) start = now
                elapsedMs = (now - start) / 1_000_000L
            }
        }
        if (part == ClosingPart.Hall) go()
    }
    // fork:film-hooks - tells Switchboard when the hall's lights come back up (HALL_UP), as the film last started.
    LaunchedEffect(request) {
        var previous: Float? = null
        snapshotFlow { AuditoriumRules.closingFrame(elapsedMs.coerceAtMost(totalMs), request.length, request.lingerMs).houseLights }.collect { lights ->
            val edge = previous?.let { FilmHookRules.hallEdge(it, lights) }
            previous = lights
            val film = FilmHooks.lastFilm
            if (edge != null && film != null) FilmHooks.announce(edge, film.kind, film.id, 0L, film.title)
        }
    }
    // fork:auditorium crowd - the murmur of people leaving. Not until the house lights start coming up, well after the
    // film's player (mpv) has gone, so the two audio lines never overlap; stopped when the closing leaves.
    val crowd = request.crowd
    if (crowd != null && crowd.sound) {
        LaunchedEffect(request) {
            snapshotFlow {
                AuditoriumRules.closingFrame(elapsedMs.coerceAtMost(totalMs), request.length, request.lingerMs).houseLights
            }.first { it > 0f }
            AuditoriumCrowdSound.start(crowd.seed)
            // fork:auditorium surround - people filing out step past you (the setting on only).
            val space = if (AuditoriumSettingsRepository.state.value.surroundCrowd) {
                CrowdSpaceTracker(AuditoriumRules.HALL, crowd.size, crowd.seed, crowd.facts, crowd.obstruct)
            } else {
                null
            }
            var clapped = false // fork:auditorium reactions
            try {
                while (true) {
                    withFrameNanos { }
                    val at = elapsedMs.coerceAtMost(totalMs)
                    val moment = closingMoment(at, request)
                    // fork:auditorium reactions - the applause is heard once, as it starts.
                    val clap = moment.reaction?.takeIf { it.kind == CrowdReactionKind.Applause }
                    if (clap != null && !clapped) {
                        clapped = true
                        AuditoriumCrowdSound.react(clap.kind, clap.strength)
                    }
                    AuditoriumCrowdSound.update(
                        CrowdRules.murmur(crowd.size, moment, request.length),
                        CrowdRules.activity(crowd.size, moment, request.length),
                    )
                    space?.offer(moment, request.length) // fork:auditorium surround
                }
            } finally {
                AuditoriumCrowdSpace.clear() // fork:auditorium surround
                AuditoriumCrowdSound.stop()
            }
        }
    }
    val focus = remember(request) { FocusRequester() }
    LaunchedEffect(request) { runCatching { focus.requestFocus() } }
    val shownMs = elapsedMs.coerceAtMost(totalMs)
    Box(
        modifier = modifier
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Escape, Key.Back, Key.ButtonB -> AuditoriumClosingController.finish(request.launchId)
                    Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter, Key.ButtonA -> if (part == ClosingPart.Next) open(line) else go()
                    Key.DirectionUp -> if (part == ClosingPart.Next) line = (line - 1).coerceAtLeast(0)
                    Key.DirectionDown -> if (part == ClosingPart.Next) line = (line + 1).coerceAtMost(request.next.lastIndex)
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
    ) {
        // Under What next only until the slash has gone over it.
        if (part == ClosingPart.Next && partClock.value > 900L) Unit else if (crowd == null) {
            AuditoriumHall(
                frame = AuditoriumRules.closingFrame(shownMs, request.length),
                title = request.title,
                artUrl = request.artUrl,
                modifier = Modifier.fillMaxSize(),
                screenLight = light.value,
                seat = request.seat, // fork:auditorium seat
            )
        } else {
            // fork:auditorium crowd
            AuditoriumHall(
                frame = AuditoriumRules.closingFrame(shownMs, request.length, request.lingerMs),
                title = request.title,
                artUrl = request.artUrl,
                modifier = Modifier.fillMaxSize(),
                screenLight = light.value,
                crowd = CrowdScene(
                    size = crowd.size,
                    seed = crowd.seed,
                    facts = crowd.facts,
                    obstruct = crowd.obstruct,
                    length = request.length,
                    moment = closingMoment(shownMs, request),
                ),
                seat = request.seat, // fork:auditorium seat
            )
        }
        if (request.stub != null && part != ClosingPart.Hall && (part == ClosingPart.Ticket || partClock.value <= 900L)) {
            val ticketClock = rememberCardClock(request.stub)
            PremiereTicket(request.stub, ticketClock)
        }
        if (part == ClosingPart.Next) {
            PremiereWhatNext(request.next, line, partClock, onLine = { i -> if (i == line) open(i) else line = i }, modifier = Modifier.slashedIn(partClock))
        }
    }
}

/** After the curtain: the ticket is torn, and then what to watch next. */
private enum class ClosingPart { Hall, Ticket, Next }

private const val NEXT_IDLE_MS = 60_000L

/** The rest of the film's set and titles like it, as its page knows them; nothing is fetched here. */
private fun nextAfter(launch: PlayerLaunch): List<PremiereNextLine> {
    val meta = runCatching { MetaDetailsRepository.peekAny(launch.parentMetaType, launch.parentMetaId) }.getOrNull() ?: return emptyList()
    return (meta.collectionItems + meta.moreLikeThis).filter { it.id != launch.parentMetaId }.distinctBy { it.id }.take(12).map {
        PremiereNextLine(it.type, it.id, it.name, it.releaseInfo?.take(4)?.takeIf { y -> y.length == 4 && y.all(Char::isDigit) }, it.banner ?: it.poster)
    }
}

/** fork:auditorium crowd - the closing at [elapsedMs], for the crowd. Its idle clock is the closing's own time. */
private fun closingMoment(elapsedMs: Long, request: AuditoriumClosingRequest): CrowdMoment =
    CrowdMoment(
        phase = CrowdPhase.Closing,
        elapsedMs = elapsedMs,
        timeSec = elapsedMs / 1000f,
        houseLights = AuditoriumRules.closingFrame(elapsedMs, request.length, request.lingerMs).houseLights,
        videoOnScreen = false,
        // fork:auditorium reactions - a film people loved gets applause as the lights come up.
        reaction = request.crowd?.takeIf { it.reactions }?.let { CrowdReactions.applauseAt(it.facts, elapsedMs, request.length) },
    )
