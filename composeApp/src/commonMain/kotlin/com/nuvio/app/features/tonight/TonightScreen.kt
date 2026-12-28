package com.nuvio.app.features.tonight

import com.nuvio.app.core.ui.requestFocusLogged
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import com.nuvio.app.features.remote.RemoteTonight
import com.nuvio.app.features.remote.RemoteTonightAction
import com.nuvio.app.features.remote.RemoteTonightCard
import com.nuvio.app.features.remote.RemoteTonightScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.library.LibraryRepository
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch
import com.nuvio.app.features.tonight.room.RoomHost
import com.nuvio.app.features.tonight.room.rememberRoomDoor
import androidx.compose.runtime.rememberCoroutineScope

/*
 * fork:tonight - phase 1 of design-notes/tonight-picker.md: the launcher, Three Questions and
 * Three Cards, with the bedtime chip. Shown in place of Home while Settings > Random Play >
 * "Open on Tonight" is on. Every box has a fixed size and slot (design rules): nothing moves when
 * a title has a longer name or a card is missing.
 */

internal val GlassFill = Color.White.copy(alpha = 0.06f)
private enum class TonightView { Launcher, Questions, Cards, CoinToss, Knockout, Flick, EndsBy, Pile, Map }

/** The wall clock, re-read every 20 s so "ends 23:06" and the bedtime filter stay true. */
internal data class TonightClock(val minuteOfDay: Int, val isoDate: String, val previousIsoDate: String, val dayName: String, val year: Int) {
    val night: String get() = tonightNightOf(isoDate, minuteOfDay, previousIsoDate)

    companion object {
        fun now(): TonightClock {
            val t = LocalDateTime.now()
            return TonightClock(
                minuteOfDay = t.hour * 60 + t.minute,
                isoDate = t.toLocalDate().toString(),
                previousIsoDate = t.toLocalDate().minusDays(1).toString(),
                dayName = t.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()).uppercase(),
                year = t.year,
            )
        }
    }
}

@Composable
fun TonightHost(
    onPlay: (type: String, id: String) -> Unit,
    onOpenDetails: (type: String, id: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    remember { TonightSettingsRepository.ensureLoaded() }
    // Trending titles carry TMDB's own id ("tmdb:111803"), which most metadata addons cannot open, so the details
    // page said "Failed to load" (Knockout's White Lotus). Swap it for the IMDb id first, as Discover's posters do.
    val openScope = rememberCoroutineScope()
    val play: (String, String) -> Unit = { type, id -> openScope.launch { val (t, i) = tonightOpenableId(type, id); onPlay(t, i) } }
    val openDetails: (String, String) -> Unit = { type, id -> openScope.launch { val (t, i) = tonightOpenableId(type, id); onOpenDetails(t, i) } }
    val settings by TonightSettingsRepository.state.collectAsStateWithLifecycle()
    val poolState by TonightPool.state.collectAsStateWithLifecycle()
    val library by LibraryRepository.uiState.collectAsStateWithLifecycle()
    var clock by remember { mutableStateOf(TonightClock.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            clock = TonightClock.now()
            delay(20_000)
        }
    }
    // The library usually finishes loading after the app opens: gather again once it has (see TonightPool.refresh).
    // And again when another profile's titles were thrown away (fork:read-the-room).
    LaunchedEffect(library.isLoaded, poolState.loadedAtEpochMs == 0L && !poolState.loading) { TonightPool.refresh(System.currentTimeMillis(), libraryLoaded = library.isLoaded) }

    val minutesUntilBed = tonightMinutesUntilBed(clock.minuteOfDay, settings.bedMinuteOfDay)
    // With bedtime (nearly) here, the filter would leave nothing; it simply stops filtering.
    val bedtimeFilters = minutesUntilBed >= 20
    val bedtimePool = remember(poolState.titles, minutesUntilBed, bedtimeFilters) {
        if (bedtimeFilters) poolState.titles.filter { it.fitsBedtime(minutesUntilBed) } else poolState.titles
    }
    // The dealing modes rest what was lately shown or skipped; The Map, Ends By and The Pile keep everything.
    val pool = remember(bedtimePool, clock) { tonightFresh(bedtimePool, TonightLedger.load(), System.currentTimeMillis()) }
    val taste = remember(poolState.titles, poolState.finished) {
        TonightTaste.fromFinished(poolState.finished, poolState.titles, System.currentTimeMillis())
    }

    var view by remember { mutableStateOf(TonightView.Launcher) }
    // Three Questions: the pool narrowed so far, the questions asked and the answers given.
    val asked = remember { mutableStateListOf<String>() }
    val answers = remember { mutableStateListOf<String>() }
    val narrowed = remember { mutableStateListOf<List<TonightTitle>>() }
    // Three Cards: the hand, and every title dealt this visit (a reshuffle never repeats one).
    var hand by remember { mutableStateOf<List<TonightCard>>(emptyList()) }
    val dealt = remember { mutableStateListOf<String>() }
    var dealtFrom by remember { mutableStateOf<List<TonightTitle>>(emptyList()) }

    fun deal(from: List<TonightTitle>, reshuffle: Boolean) {
        val seed = (clock.night + answers.joinToString("|")).hashCode().toLong() + if (reshuffle) dealt.size else 0
        hand = tonightDeal(
            from, taste, seed,
            exclude = if (reshuffle) dealt.toSet() else emptySet(),
            pickFrom = settings.pickFromTop,
        )
        if (!reshuffle) dealt.clear()
        dealt += hand.map { it.title.key }
        TonightLedger.shown(hand.map { it.title.key })
        dealtFrom = from
        view = TonightView.Cards
    }

    fun startQuestions() {
        asked.clear(); answers.clear(); narrowed.clear()
        TonightSettingsRepository.setLastMode(TonightMode.ThreeQuestions)
        view = TonightView.Questions
    }

    val order = remember(clock.night, clock.year) { tonightQuestionOrder(clock.night, clock.year - 3) }
    val current = narrowed.lastOrNull() ?: pool
    val question = if (view == TonightView.Questions) tonightNextQuestion(order, asked, current) else null

    fun answer(q: TonightQuestion, side: TonightSide) {
        asked += q.id
        answers += when (side) {
            TonightSide.Left -> q.left.label
            TonightSide.Right -> q.right.label
            TonightSide.Skip -> "Either"
        }
        narrowed += tonightApply(current, q, side)
    }

    fun questionBack() {
        if (asked.isEmpty()) {
            view = TonightView.Launcher
        } else {
            asked.removeAt(asked.lastIndex)
            answers.removeAt(answers.lastIndex)
            if (narrowed.isNotEmpty()) narrowed.removeAt(narrowed.lastIndex)
        }
    }

    val reshuffleLeft = settings.reshuffleUsedNight != clock.night

    fun reshuffle() {
        if (settings.reshuffleUsedNight == clock.night) return
        TonightSettingsRepository.markReshuffleUsed(clock.night)
        deal(dealtFrom, reshuffle = true)
    }

    fun openThreeCards() {
        TonightSettingsRepository.setLastMode(TonightMode.ThreeCards)
        answers.clear()
        deal(pool, reshuffle = false)
    }

    fun openMode(mode: TonightMode) {
        when (mode) {
            TonightMode.ThreeQuestions -> startQuestions()
            TonightMode.ThreeCards -> openThreeCards()
            else -> {
                val next = when (mode) {
                    TonightMode.CoinToss -> TonightView.CoinToss
                    TonightMode.Knockout -> TonightView.Knockout
                    TonightMode.ChannelFlick -> TonightView.Flick
                    TonightMode.TheMap -> TonightView.Map
                    TonightMode.EndsBy -> TonightView.EndsBy
                    TonightMode.ThePile -> TonightView.Pile
                    else -> null
                } ?: return
                TonightSettingsRepository.setLastMode(mode)
                view = next
            }
        }
    }

    // A pad's B and the phone remote's Back arrive as the app's GoBack, not as a key: while a mode is open, Tonight
    // takes them (the screen showing runs its own Back); on the launcher they go on to the app as before.
    com.nuvio.app.core.ui.TabBackHandler(enabled = true) { TonightBackBus.press() }

    // fork:phone-remote tonight - the phone mirrors the launcher, Three Questions and Three Cards; its taps run here.
    // The other modes publish their own screens (MirrorOnPhone), so the host publishes nothing while one is open.
    val remoteOwner = remember { Any() }
    val loadingTitles = poolState.loading && poolState.titles.isEmpty()
    var byteOpen by remember { mutableStateOf(false) }
    // fork:read-the-room - a child of this page, with an evening of its own (tonight/room). It is behind its own switch.
    val room = rememberRoomDoor(clock)
    val remoteScreen = if (byteOpen || room.open) null else when (view) {
        TonightView.Launcher -> RemoteTonightScreen(
            RemoteTonightScreen.LAUNCHER,
            mode = settings.lastMode.name,
            loading = loadingTitles,
            // Every tile, in the TV's order: slot is the mode's name, flag says it is built (all are, Nov 11).
            cards = Tiles.map { RemoteTonightCard(slot = it.mode.name, name = it.title, why = it.line, meta = "", poster = null, flag = true) },
        )
        TonightView.Questions -> RemoteTonightScreen(
            view = RemoteTonightScreen.QUESTION,
            loading = loadingTitles || question == null,
            number = (asked.size + 1).coerceAtMost(TONIGHT_QUESTION_COUNT),
            total = TONIGHT_QUESTION_COUNT,
            countFrom = pool.size,
            countLeft = current.size,
            prompt = question?.prompt,
            leftLabel = question?.left?.label,
            leftDetail = question?.left?.detail,
            rightLabel = question?.right?.label,
            rightDetail = question?.right?.detail,
            answers = answers.toList(),
        )
        TonightView.Cards -> RemoteTonightScreen(
            view = RemoteTonightScreen.CARDS,
            loading = loadingTitles,
            reshuffleLeft = reshuffleLeft,
            answers = answers.filter { it != "Either" },
            cards = hand.map { card ->
                RemoteTonightCard(
                    slot = card.slot.label(),
                    name = card.title.name,
                    why = card.why,
                    meta = card.title.tonightMetaLine(clock, minutesUntilBed),
                    poster = card.title.poster ?: card.title.backdrop,
                )
            },
        )
        else -> null
    }
    val remoteHandler by rememberUpdatedState { action: RemoteTonightAction, number: Int ->
        when (action) {
            RemoteTonightAction.Open -> Unit // already open
            RemoteTonightAction.OpenQuestions -> startQuestions()
            RemoteTonightAction.OpenCards -> openThreeCards()
            RemoteTonightAction.Left -> question?.let { answer(it, TonightSide.Left) }
            RemoteTonightAction.Right -> question?.let { answer(it, TonightSide.Right) }
            RemoteTonightAction.Either -> question?.let { answer(it, TonightSide.Skip) }
            RemoteTonightAction.Back -> {
                if (view == TonightView.Questions) questionBack() else view = TonightView.Launcher
            }
            RemoteTonightAction.Play -> if (view == TonightView.Cards) hand.getOrNull(number - 1)?.let { play(it.title.type, it.title.id) }
            RemoteTonightAction.Details -> if (view == TonightView.Cards) hand.getOrNull(number - 1)?.let { openDetails(it.title.type, it.title.id) }
            RemoteTonightAction.Reshuffle -> if (view == TonightView.Cards) reshuffle()
            RemoteTonightAction.Mode -> Tiles.getOrNull(number - 1)?.let { openMode(it.mode) }
            // Older phone apps only send the above; the TV's keys belong to the modes (MirrorOnPhone).
            RemoteTonightAction.Up, RemoteTonightAction.Down, RemoteTonightAction.Ok, RemoteTonightAction.LetGo -> Unit
        }
        Unit
    }
    LaunchedEffect(remoteScreen) {
        if (remoteScreen != null) RemoteTonight.publish(remoteOwner, remoteScreen) { a, n -> remoteHandler(a, n) }
        else RemoteTonight.clear(remoteOwner)
    }
    DisposableEffect(Unit) { onDispose { RemoteTonight.clear(remoteOwner) } }
    // Out of questions (three asked, or nothing left to split): deal from what is left. Not held back by a pool
    // refresh that is still running: what the answers narrowed is already here. Empty only before the first pool
    // arrives, and the effect runs again when it does (loading changes).
    LaunchedEffect(view, question, poolState.loading) {
        if (view == TonightView.Questions && question == null && current.isNotEmpty()) deal(current, reshuffle = false)
    }

    // fork:fanart-look - every screen of What to watch over full-screen fan-art (FanartTonight.kt).
    val gathering = poolState.loading && poolState.titles.isEmpty()
    val playTitle: (TonightTitle) -> Unit = { play(it.type, it.id) }
    val openTitle: (TonightTitle) -> Unit = { openDetails(it.type, it.id) }
    val leave: () -> Unit = { view = TonightView.Launcher }
    FanartTonightFrame(clock, modifier) {
        if (room.open) {
            RoomHost(clock, settings, poolState, taste, reshuffleLeft, { TonightSettingsRepository.markReshuffleUsed(clock.night) }, playTitle, openTitle) { room.close() }
        } else if (byteOpen) {
            ByteNuvioScreen(clock, poolState.titles, playTitle, openTitle, onClose) { byteOpen = false }
        } else when (view) {
            TonightView.Launcher, TonightView.Cards -> FanartTonightHome(
                clock = clock, settings = settings, bedtimeFilters = bedtimeFilters, minutesUntilBed = minutesUntilBed, dealt = hand,
                answers = if (view == TonightView.Cards) answers.toList() else emptyList(),
                loading = poolState.loading && (poolState.titles.isEmpty() || hand.isEmpty()), reshuffleLeft = reshuffleLeft,
                modes = Tiles.map { it.mode to it.title }, onOpenMode = { openMode(it) }, onReshuffle = { reshuffle() },
                onPlay = playTitle, onDetails = openTitle, onClose = onClose, onByte = { byteOpen = true },
                onRoom = { room.enter() }.takeIf { room.offered },
            )
            TonightView.Questions -> {
                val sides = remember(current, question) {
                    val left = question?.let { tonightRepresentativeTitle(tonightApply(current, it, TonightSide.Left), null) }
                    left to question?.let { tonightRepresentativeTitle(tonightApply(current, it, TonightSide.Right), left?.key) }
                }
                FanartQuestions(question, asked.size + 1, answers, pool.size, current.size, gathering, sides.first, sides.second, { q, side -> answer(q, side) }, { questionBack() })
            }
            TonightView.CoinToss -> FanartCoinToss(pool, taste, clock, minutesUntilBed, gathering, playTitle, openTitle, leave)
            TonightView.EndsBy -> FanartEndsBy(poolState.titles, taste, clock, settings, minutesUntilBed, gathering, playTitle, openTitle, leave)
            TonightView.Pile -> FanartPile(poolState.titles, clock, minutesUntilBed, gathering, playTitle, openTitle, leave)
            TonightView.Map -> FanartMap(bedtimePool, clock, settings, minutesUntilBed, gathering, playTitle, openTitle, leave)
            TonightView.Flick -> FanartFlick(pool, taste, clock, minutesUntilBed, gathering, playTitle, leave)
            TonightView.Knockout -> FanartKnockout(pool, taste, clock, minutesUntilBed, gathering, playTitle, leave)
        }
    }
    // An empty hand is dealt again whenever there is something to deal: a hand dealt before the pool arrived, or one
    // that came out empty any other way. Keyed on the view and the pool too, not only on the pool landing: Three Cards
    // showed "Nothing fits tonight yet" with a 246-title pool loaded (user, Nov 23).
    LaunchedEffect(view, hand.isEmpty(), pool.size, poolState.loadedAtEpochMs, room.open) {
        // Behind Read the Room nothing is dealt, so nothing is noted down as shown.
        if (room.open) return@LaunchedEffect
        // It opens on the cards, so it deals as soon as there is a pool.
        val showsHand = view == TonightView.Cards || view == TonightView.Launcher
        if (showsHand && hand.isEmpty() && pool.isNotEmpty()) {
            if (view == TonightView.Launcher) answers.clear()
            deal(pool, reshuffle = false)
        }
    }
}

/** A title as the phone remote shows it (fork:phone-remote tonight). */
internal fun TonightTitle.remoteCard(slot: String, why: String, clock: TonightClock, minutesUntilBed: Int, flag: Boolean = false): RemoteTonightCard =
    RemoteTonightCard(slot = slot, name = name, why = why, meta = tonightMetaLine(clock, minutesUntilBed), poster = poster ?: backdrop, flag = flag)

// ---- Keys --------------------------------------------------------------------------------------

internal enum class TonightKey { Left, Right, Up, Down, Ok, Back }

/**
 * Back that does not arrive as a key: a pad's B and the phone remote's Back go through the app's GoBack shortcut
 * (DesktopNavigationGestureBridge), which [TonightHost] claims with a TabBackHandler while a mode is open and
 * forwards here, to whichever Tonight screen is showing.
 */
internal object TonightBackBus {
    private val _presses = kotlinx.coroutines.flow.MutableSharedFlow<TonightKey>(extraBufferCapacity = 8)
    val presses: kotlinx.coroutines.flow.SharedFlow<TonightKey> = _presses

    /** Nov 11: the phone remote's mode buttons arrive here too, as the TV's own keys. */
    fun press(key: TonightKey = TonightKey.Back) {
        _presses.tryEmit(key)
    }
}

/**
 * fork:phone-remote tonight - a mode screen mirrored on the phone (user, Nov 11: "all picker modes"). [screen] is what
 * the phone shows; its taps go to [onAction] first (numbered rows, letting go), and anything it leaves (returns false
 * for) becomes the TV's own key, so the phone does exactly what the remote's arrows, OK and Back would.
 */
@Composable
internal fun MirrorOnPhone(screen: RemoteTonightScreen, onAction: (RemoteTonightAction, Int) -> Boolean = { _, _ -> false }) {
    val owner = remember { Any() }
    val latest by rememberUpdatedState(onAction)
    LaunchedEffect(screen) {
        RemoteTonight.publish(owner, screen) { action, number ->
            if (!latest(action, number)) {
                val key = when (action) {
                    RemoteTonightAction.Left -> TonightKey.Left
                    RemoteTonightAction.Right -> TonightKey.Right
                    RemoteTonightAction.Up -> TonightKey.Up
                    RemoteTonightAction.Down -> TonightKey.Down
                    RemoteTonightAction.Ok, RemoteTonightAction.Play -> TonightKey.Ok
                    RemoteTonightAction.Back -> TonightKey.Back
                    else -> null
                }
                if (key != null) TonightBackBus.press(key)
            }
        }
    }
    DisposableEffect(Unit) { onDispose { RemoteTonight.clear(owner) } }
}

@Composable
internal fun Modifier.tonightKeys(passBack: Boolean = false, handle: (TonightKey) -> Boolean): Modifier {
    val latest by rememberUpdatedState(handle)
    LaunchedEffect(Unit) { TonightBackBus.presses.collect { latest(it) } }
    return onPreviewKeyEvent { event ->
        // Back acts when the key comes up: on the HTPC Esc's key-down never reached these screens (Nov 10), while
        // the rest of the app goes back on its key-up. Its key-down is still taken so nothing else acts on it too.
        if (event.key in BackKeys) {
            // The launcher leaves Back to the app, as before.
            if (passBack) return@onPreviewKeyEvent false
            if (event.type == KeyEventType.KeyUp) latest(TonightKey.Back)
            return@onPreviewKeyEvent event.type == KeyEventType.KeyUp || event.type == KeyEventType.KeyDown
        }
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val key = when (event.key) {
            Key.DirectionLeft -> TonightKey.Left
            Key.DirectionRight -> TonightKey.Right
            Key.DirectionUp -> TonightKey.Up
            Key.DirectionDown -> TonightKey.Down
            Key.Enter, Key.NumPadEnter, Key.DirectionCenter, Key.Spacebar -> TonightKey.Ok
            else -> null
        } ?: return@onPreviewKeyEvent false
        latest(key)
    }
}

private val BackKeys = setOf(Key.Escape, Key.Back, Key.Backspace)
private val OkKeys = setOf(Key.Enter, Key.NumPadEnter, Key.DirectionCenter, Key.Spacebar)
private const val HOLD_MS = 500L

private class HoldState {
    var downAt = -1L
    var fired = false
}

/**
 * [tonightKeys], with OK acting on release so a hold can be told from a tap: held for half a
 * second it calls [onHoldOk] (once) instead of passing OK on.
 */
@Composable
internal fun Modifier.tonightKeysWithHold(onHoldOk: () -> Unit, handle: (TonightKey) -> Boolean): Modifier {
    val hold = remember { HoldState() }
    return onPreviewKeyEvent { event ->
        if (event.key !in OkKeys) return@onPreviewKeyEvent false
        val now = System.currentTimeMillis()
        when (event.type) {
            KeyEventType.KeyDown -> {
                if (hold.downAt < 0) {
                    hold.downAt = now
                    hold.fired = false
                } else if (!hold.fired && now - hold.downAt >= HOLD_MS) {
                    hold.fired = true
                    onHoldOk()
                }
                true
            }
            KeyEventType.KeyUp -> {
                // A release whose press this screen never saw is the tail of the OK that opened it (the launcher acts
                // on the press): taken as a tap, it played the middle card the moment Three Cards opened (Nov 16).
                if (hold.downAt < 0) return@onPreviewKeyEvent true
                val fired = hold.fired || (hold.downAt >= 0 && now - hold.downAt >= HOLD_MS && run { onHoldOk(); true })
                hold.downAt = -1L
                hold.fired = false
                if (!fired) handle(TonightKey.Ok)
                true
            }
            else -> false
        }
    }.tonightKeys(handle = handle)
}

@Composable
internal fun rememberScreenFocus(key: Any?): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(key) { requester.requestFocusLogged() }
    return requester
}

// ---- Launcher ----------------------------------------------------------------------------------

private data class TileInfo(val mode: TonightMode, val title: String, val line: String)

private val Tiles = listOf(
    TileInfo(TonightMode.ThreeQuestions, "Three Questions", "Three taps, three cards"),
    TileInfo(TonightMode.ThreeCards, "Three Cards", "Safe, new, wildcard: one reshuffle"),
    TileInfo(TonightMode.Knockout, "Knockout", "Eight titles, two at a time"),
    TileInfo(TonightMode.TheMap, "The Map", "Light or heavy, comfort or new"),
    TileInfo(TonightMode.EndsBy, "Ends By", "What fits before bed"),
    TileInfo(TonightMode.ChannelFlick, "Channel Flick", "Trailers, back to back"),
    TileInfo(TonightMode.CoinToss, "Coin Toss", "Nuvio picks; you veto or let it play"),
    TileInfo(TonightMode.ThePile, "The Pile", "Everything you meant to watch"),
)

// ---- Three Questions ---------------------------------------------------------------------------

// ---- Three Cards -------------------------------------------------------------------------------

/** A title's id as the details page and the addons expect it: a `tmdb:` id becomes its IMDb id when TMDB knows one. */
internal suspend fun tonightOpenableId(type: String, id: String): Pair<String, String> {
    val tmdbId = id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")?.substringBefore(':')?.toIntOrNull()
        ?: return type to id
    val imdb = runCatching {
        com.nuvio.app.features.tmdb.TmdbService.tmdbToImdb(tmdbId, if (type == "series") "tv" else "movie")
    }.getOrNull()
    return type to (imdb ?: id)
}
