package com.nuvio.app.features.search.fanart

import com.nuvio.app.features.home.fanart.FanartArrows
import com.nuvio.app.features.home.fanart.minus
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.core.ui.TabBackHandler
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.discover.TmdbBrowseMedia
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.alpha
import com.nuvio.app.features.home.fanart.fanartAlpha
import com.nuvio.app.features.home.fanart.FanartAlpha
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartKind
import com.nuvio.app.features.home.fanart.FanartLeave
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.ShelfHomeMemory
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.home.shelves.posterUrl
import com.nuvio.app.features.home.shelves.rememberShelfArt
import com.nuvio.app.features.home.shelves.stableId
import com.nuvio.app.features.home.shelves.title
import com.nuvio.app.features.music.fanart.FanartMusicRules
import com.nuvio.app.features.music.fanart.MusicFindLine
import com.nuvio.app.features.music.fanart.MusicLine
import com.nuvio.app.features.music.fanart.MusicLines
import com.nuvio.app.features.music.fanart.MusicWords
import com.nuvio.app.features.tonight.rememberTonightBright
import java.time.LocalTime
import kotlin.math.abs
import kotlinx.coroutines.delay

/*
 * fork:fanart-look - Search, and Discover's "Make your own" (Nick, Dec 23 2026; canvas "Nuvio from scratch", page
 * "Search and Discover"). One screen: at the top a line that is typed into, or a sentence whose words are turned; under
 * it what that finds, as slices of the titles' pictures over the picture of the one in focus. [FanartSeek] draws it and
 * owns every key; FanartSeekWiring.kt ties it to the search and to Discover's browser.
 */

/** Where the user is on one of the two, kept while the app runs. */
internal class FanartSeekState(val mix: Boolean) {
    var typed by mutableStateOf("")
    var letter by mutableIntStateOf(0)
    /** The last thing done was typing on a keyboard: Enter then means "search", not "this letter". */
    var byKeys by mutableStateOf(false)
    /** The search of before in focus; -1: the letters have the keys. */
    var past by mutableIntStateOf(-1)
    var part by mutableIntStateOf(1)
    /** The results have the keys. */
    var onRow by mutableStateOf(false)
    /** Go to the results as soon as there are any: Enter was pressed, or the words were spoken. */
    var goDown by mutableStateOf(false)
    var kind by mutableStateOf(SeekKind.Everything)
    var at by mutableIntStateOf(0)
    /** What was in focus: results come in from several addons and the list changes under it. */
    var anchor: Pair<Int, String>? = null

    fun start() {
        at = 0
        anchor = null
        onRow = false
    }

    /** Fills the line with [text]: a spoken search, the phone's, or one of before. */
    fun search(text: String) {
        typed = text.trim()
        kind = SeekKind.Everything
        past = -1
        byKeys = false
        start()
        goDown = typed.isNotEmpty()
    }
}

internal object FanartSeekMemory {
    val search = FanartSeekState(mix = false)
    val mix = FanartSeekState(mix = true)
    /** Discover is on "Make your own". */
    var making by mutableStateOf(false)
}

internal data class SeekModel(
    val hits: List<ShelfCard.Meta> = emptyList(),
    /** The search the [hits] are for; for the sentence they always are. */
    val answered: String = "",
    val loading: Boolean = false,
    /** Said where the results would be. */
    val note: String? = null,
    val recent: List<String> = emptyList(),
    val parts: List<SeekPart> = emptyList(),
    val total: Int = 0,
    /** Year and length of the title in focus, from its full record, by its id. */
    val facts: Pair<String, List<String>>? = null,
    /** The picture behind an empty line. */
    val quiet: ShelfCard? = null,
    /** Changes when a search could answer differently (the addons have loaded). */
    val source: Any? = null,
    /** Pictures without words on them, where TMDB has any. */
    val textless: Boolean = false,
)

internal interface SeekActions {
    fun search(text: String)
    fun choose(part: String, key: String)
    fun more()
    fun lookingAt(card: ShelfCard.Meta)
    fun open(card: ShelfCard.Meta, shown: String?)
    fun menu(card: ShelfCard.Meta)
    fun forget(search: String)
}

private val FindAreas = listOf(ShelfToneArea(0.02f, 0.03f, 0.98f, 0.33f, 0f), ShelfToneArea(0.02f, 0.76f, 0.7f, 0.97f, 0f), ShelfToneRules.CLOCK)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartSeek(
    state: FanartSeekState,
    model: SeekModel,
    actions: SeekActions,
    modifier: Modifier = Modifier,
    leave: FanartLeave? = null,
    /** Back past the first step; null: it is the app's own. */
    onExit: (() -> Unit)? = null,
) {
    remember { FanartSettingsRepository.ensureLoaded() }
    val covered = LocalScreenCovered.current
    val act by rememberUpdatedState(actions)
    val mix = state.mix
    val typed = state.typed

    // ---- What there is to show. ----
    val empty = !mix && typed.isBlank()
    val counts = remember(model.hits, empty, mix) { if (empty || mix) emptyList() else FanartSeekRules.kinds(model.hits) }
    val kind = if (counts.isEmpty()) SeekKind.Everything else state.kind
    val hits = remember(model.hits, kind, empty) { if (empty) emptyList() else FanartSeekRules.ofKind(kind, model.hits) }
    val stored = state.at
    val anchor = state.anchor?.takeIf { it.first == stored && state.onRow }
    fun keyAt(i: Int): String? = hits.getOrNull(i)?.stableId()
    val index = FanartRules.clamp(
        if (anchor == null || keyAt(stored) == anchor.second) stored else hits.indexOfFirst { it.stableId() == anchor.second }.takeIf { it >= 0 } ?: stored,
        hits.size,
    )
    SideEffect {
        if (state.at == stored && hits.isNotEmpty()) {
            if (index != stored) state.at = index
            keyAt(index)?.let { state.anchor = index to it }
        }
    }
    val row = state.onRow && hits.isNotEmpty()
    val card = hits.getOrNull(index)
    val recent = if (empty) model.recent else emptyList()
    val past = if (recent.isEmpty()) -1 else state.past.coerceAtMost(recent.lastIndex)

    // A word that was just turned is shown at once and asked for a moment later, so going through a list asks once.
    var ahead by remember { mutableStateOf<Pair<String, String>?>(null) }
    var turned by remember { mutableIntStateOf(0) }
    var turns by remember { mutableIntStateOf(0) }
    val parts = model.parts.map { p -> ahead?.takeIf { it.first == p.id }?.let { p.copy(at = it.second) } ?: p }
    val part = FanartRules.clamp(state.part, parts.size)
    fun settle() {
        ahead?.let { (id, key) -> act.choose(id, key) }
        ahead = null
    }
    LaunchedEffect(ahead) {
        if (ahead == null) return@LaunchedEffect
        delay(TURN_WAIT_MS)
        settle()
    }

    // ---- What is asked for. ----
    LaunchedEffect(typed.trim(), model.source, mix) {
        val wanted = typed.trim()
        if (mix || wanted.length < FanartSeekRules.SEARCH_FROM || model.answered == wanted && model.note == null) return@LaunchedEffect
        delay(if (state.goDown) 0L else SEARCH_WAIT_MS)
        act.search(wanted)
    }
    val answers = mix || model.answered == typed.trim()
    LaunchedEffect(state.goDown, answers, hits.isNotEmpty(), model.loading) {
        if (!state.goDown || !answers) return@LaunchedEffect
        if (hits.isNotEmpty()) {
            state.goDown = false
            state.onRow = true
        } else if (!model.loading && model.note != null) {
            state.goDown = false
        }
    }
    val near = hits.isNotEmpty() && index >= hits.size - 8
    LaunchedEffect(near, hits.size, model.loading) { if (near && mix && !model.loading) act.more() }
    LaunchedEffect(card?.stableId(), covered) {
        if (card == null || covered) return@LaunchedEffect
        delay(LOOKING_MS)
        act.lookingAt(card)
    }

    // ---- The picture. ----
    val wantedCard = card ?: model.quiet.takeIf { empty }
    var artCard by remember { mutableStateOf<ShelfCard?>(null) }
    // Results and the sentence's words are gone through one by one: the picture behind moves with the key (FanartCuts.kt).
    val cuts = remember { FanartCutter() }
    LaunchedEffect(wantedCard?.stableId()) {
        val next = wantedCard ?: return@LaunchedEffect
        if (artCard != null) delay(FanartMotion.ART_WAIT_MS)
        artCard = next
    }
    val art = rememberShelfArt(artCard, enabled = model.textless)
    val picture = art.backdrop?.let { FanartPicture(it) } ?: artCard?.posterUrl()?.let { FanartPicture(it, blurred = true) }
    fun openCard(of: ShelfCard.Meta) = act.open(of, art.backdrop?.takeIf { artCard?.stableId() == of.stableId() })

    // ---- The gallery: nothing pressed for a while, so only the picture is left. ----
    var input by remember { mutableIntStateOf(0) }
    var idle by remember { mutableStateOf(false) }
    val canIdle = !covered && picture != null && (row || mix)
    LaunchedEffect(input, canIdle, idle) {
        if (!canIdle) idle = false
        if (!canIdle || idle) return@LaunchedEffect
        delay(FanartMotion.IDLE_AFTER_MS)
        idle = true
    }
    fun wake() {
        idle = false
        input++
    }
    val drift = remember { Animatable(0f) }
    LaunchedEffect(idle) {
        if (idle) drift.animateTo(1f, infiniteRepeatable(tween(FanartMotion.DRIFT_MS, easing = FanartMotion.Ease), RepeatMode.Reverse))
        else drift.animateTo(0f, tween(1_200, easing = FanartMotion.Ease))
    }
    val readable = rememberTonightBright(picture, FindAreas)
    // The picture is there twice, sharp in its slice: behind it is only its light.
    val bright by animateFloatAsState(if (idle) 1f else minOf(readable, if (empty) 0.3f else 0.38f), tween(if (idle) FanartMotion.IDLE_FADE_MS else 600), label = "seekBright")

    // ---- Keys. ----
    fun type(ch: Char) {
        if (state.typed.length < 60 && !(ch == ' ' && state.typed.isEmpty())) state.typed += ch
        state.kind = SeekKind.Everything
        state.past = -1
        state.goDown = false
        state.start()
    }
    fun erase() {
        state.typed = state.typed.dropLast(1)
        state.goDown = false
        state.start()
    }
    fun pressLetter(i: Int) {
        state.letter = i
        state.byKeys = false
        when (i) {
            FanartMusicRules.LETTERS.length -> type(' ')
            FanartMusicRules.LETTERS.length + 1 -> erase()
            else -> type(FanartMusicRules.LETTERS[i])
        }
    }
    fun turn(by: Int, repeat: Boolean) {
        val on = parts.getOrNull(part) ?: return
        if (on.options.size < 2) return
        val to = if (repeat) FanartRules.clamp(on.index + by, on.options.size) else FanartRules.wrap(on.index + by, on.options.size)
        if (to == on.index) return
        state.start()
        cuts.plan(FanartCutKind.Depth, by)
        turned = by
        turns++
        ahead = on.id to on.options[to].key
    }
    fun partTo(to: Int) {
        settle()
        state.part = FanartRules.wrap(to, parts.size)
    }
    fun down() {
        settle()
        if (hits.isNotEmpty() && ahead == null) state.onRow = true else state.goDown = true
    }
    fun arrows(dx: Int, dy: Int, repeat: Boolean) {
        when {
            row -> when {
                dx != 0 -> { cuts.plan(FanartCutKind.Depth, dx); state.at = FanartRules.clamp(index + dx, hits.size) }
                repeat -> Unit
                dy < 0 -> state.onRow = false
                counts.isNotEmpty() -> {
                    state.kind = SeekKind.entries[FanartRules.wrap(kind.ordinal + 1, SeekKind.entries.size)]
                    state.at = 0
                    state.anchor = null
                }
            }
            mix -> if (dx != 0) { if (!repeat || part + dx in parts.indices) partTo(part + dx) } else turn(dy, repeat)
            past >= 0 -> if (dy != 0) state.past = (past + dy).coerceIn(if (repeat) 0 else -1, recent.lastIndex)
            dx != 0 -> {
                state.letter = FanartRules.wrap(state.letter + dx, FanartMusicRules.KEYS)
                state.byKeys = false
            }
            dy > 0 && !repeat -> if (empty) { if (recent.isNotEmpty()) state.past = 0 } else if (hits.isNotEmpty()) state.onRow = true
        }
    }
    fun enter() {
        when {
            row -> card?.let(::openCard)
            mix -> down()
            past >= 0 -> state.search(recent[past])
            !state.byKeys -> pressLetter(state.letter)
            !empty -> if (hits.isNotEmpty() && answers) state.onRow = true else { state.goDown = true; if (!answers) act.search(typed.trim()) }
        }
    }
    fun hold() {
        when {
            row -> card?.let { act.menu(it) }
            past >= 0 -> act.forget(recent[past])
        }
    }
    fun back(): Boolean {
        when {
            row -> state.onRow = false
            past >= 0 -> state.past = -1
            !mix && typed.isNotEmpty() -> state.search("")
            onExit != null -> { settle(); onExit() }
            else -> return false
        }
        return true
    }
    val atStart = !row && past < 0 && (mix || typed.isEmpty())

    val root = remember { FocusRequester() }
    var enterAt by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    var backDown by remember { mutableStateOf(false) }
    var swallowUp by remember { mutableStateOf<Key?>(null) }
    var pressed by remember { mutableStateOf<Key?>(null) }
    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown && event.type != KeyEventType.KeyUp) return false
        val nav = event.navigationKey()
        val down = event.type == KeyEventType.KeyDown
        if (idle) {
            // An arrow brings the words back and does its work; any other key only wakes the screen.
            val moves = nav in FanartArrows
            if (down) {
                wake()
                if (!moves) swallowUp = event.key
            }
            if (!moves || !down) return true
        }
        if (down) input++
        val repeat = down && pressed == event.key
        pressed = if (down) event.key else null
        if (!down && swallowUp == event.key) {
            swallowUp = null
            enterAt = 0L
            held = false
            backDown = false
            return true
        }
        val plain = !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        if (plain && !mix) {
            // A letter always goes to the line. A pad's buttons have no character and stay the app's own.
            val letter = if (down) FanartMusicRules.typed(event.utf16CodePoint) else null
            if (letter != null) {
                type(letter)
                state.letter = FanartMusicRules.letterOf(letter, state.letter)
                state.byKeys = true
                swallowUp = event.key
                return true
            }
            if (event.key == Key.Spacebar) {
                if (down) {
                    type(' ')
                    state.byKeys = true
                }
                return true
            }
            if (event.key == Key.Backspace && event.utf16CodePoint == BACKSPACE && (typed.isNotEmpty() || repeat)) {
                // A pad's B and the phone's Back come with no character: they are Back.
                if (down) {
                    if (typed.isNotEmpty()) erase()
                    state.byKeys = true
                    swallowUp = event.key
                }
                return true
            }
        }
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) {
                if (atStart && onExit == null) return false
                backDown = true
            } else if (backDown) {
                backDown = false
                back()
            } else {
                return false
            }
            return true
        }
        if (nav == Key.Enter || nav == Key.NumPadEnter) {
            val now = System.currentTimeMillis()
            val holds = row || past >= 0
            if (down) {
                if (enterAt == 0L) {
                    enterAt = now
                    held = false
                } else if (!held && holds && now - enterAt >= FanartMotion.HOLD_MS) {
                    held = true
                    hold()
                }
            } else if (enterAt != 0L) {
                val long = holds && now - enterAt >= FanartMotion.HOLD_MS
                enterAt = 0L
                if (!held) if (long) hold() else enter()
            }
            return true
        }
        if (!plain) return false
        val run: () -> Unit = when (nav) {
            Key.DirectionLeft -> { { arrows(-1, 0, repeat) } }
            Key.DirectionRight -> { { arrows(1, 0, repeat) } }
            Key.DirectionUp -> { { arrows(0, -1, repeat) } }
            Key.DirectionDown -> { { arrows(0, 1, repeat) } }
            Key.PageUp -> { { if (row) state.at = FanartRules.clamp(index - 5, hits.size) } }
            Key.PageDown -> { { if (row) state.at = FanartRules.clamp(index + 5, hits.size) } }
            Key.Menu -> { { if (!repeat) hold() } }
            else -> return false
        }
        if (down) run()
        return true
    }

    // The keyboard comes back here when a page, the player or a dialog closes.
    LaunchedEffect(covered) {
        pressed = null
        enterAt = 0L
        held = false
        backDown = false
        swallowUp = null
        if (covered) return@LaunchedEffect
        repeat(FOCUS_TRIES) {
            delay(40)
            if (root.requestFocusLogged()) return@LaunchedEffect
        }
    }
    // Back from a mouse or by voice does not come as a key.
    TabBackHandler(enabled = !covered && (!atStart || onExit != null)) { back() }

    // ---- Drawing. ----
    @Composable
    fun fade(on: Boolean, label: String): FanartAlpha =
        fanartAlpha(animateFloatAsState(if (on) 1f else 0f, tween(if (idle) FanartMotion.IDLE_FADE_MS else FanartMotion.FADE_MS), label = label))
    val wordsAlpha = fade(!idle, "seekWords")
    val pastAlpha = fade(empty && recent.isNotEmpty(), "seekPast")
    val rowAlpha = fade(hits.isNotEmpty(), "seekRow")
    val note = model.note.takeIf { hits.isEmpty() && !empty && (answers || typed.trim().length < FanartSeekRules.SEARCH_FROM) && ahead == null }
    val noteAlpha = fade(note != null, "seekNote")
    // The results stay while the next ones are on their way.
    var shown by remember { mutableStateOf(hits) }
    if (hits.isNotEmpty()) shown = hits
    var wheel by remember { mutableFloatStateOf(0f) }
    var pointer by remember { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .then(leave?.screen() ?: Modifier)
            .background(FanartInk.Dark)
            .keyLayer("FanartSeek", active = !covered) { root.requestFocusLogged() }
            .focusGroup()
            .focusRequester(root)
            .onPreviewKeyEvent(::onKey)
            .onKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
            .focusable()
            .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
                val at = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                val before = pointer
                pointer = at
                if (before != null && (abs(at.x - before.x) > 2f || abs(at.y - before.y) > 2f)) wake()
            }
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
                if (idle) event.changes.forEach { it.consume() }
                wake()
                root.requestFocusLogged()
            }
            .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Main) { event ->
                val was = idle
                wake()
                if (was) return@onPointerEvent
                val change = event.changes.firstOrNull() ?: return@onPointerEvent
                wheel += change.scrollDelta.y + change.scrollDelta.x
                if (abs(wheel) < 1f) return@onPointerEvent
                val by = if (wheel > 0) 1 else -1
                wheel = 0f
                // Over the sentence the wheel turns its word; anywhere else it goes through the results.
                if (mix && change.position.y < size.height * SENTENCE_FOOT) {
                    state.onRow = false
                    turn(by, repeat = false)
                } else if (hits.isNotEmpty()) {
                    state.onRow = true
                    cuts.plan(FanartCutKind.Depth, by)
                    state.at = FanartRules.clamp(index + by, hits.size)
                }
            },
    ) {
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(density) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                Box(Modifier.fillMaxSize().then(leave?.picture() ?: Modifier)) {
                    FanartArt(picture, Modifier.fillMaxSize(), drift = { drift.value }, cuts = cuts) { url, painter -> ShelfHomeMemory.shownArtPainter = url to painter }
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))
                }
                if (wordsAlpha > 0f) Box(Modifier.fillMaxSize().alpha(wordsAlpha)) {
                    // ---- The results. ----
                    if (rowAlpha > 0f) Box(Modifier.fillMaxSize().alpha(rowAlpha)) {
                        val at = FanartRules.clamp(index, shown.size)
                        SeekSlices(
                            shown, rememberFanartPosition(at, if (mix) "mix" else typed), lit = row, faint = !answers || ahead != null || model.loading && mix,
                            onCard = { i -> if (row && i == index) hits.getOrNull(i)?.let(::openCard) else { state.onRow = true; state.at = i } },
                            onCardSecondary = { i -> state.onRow = true; state.at = i; hits.getOrNull(i)?.let { act.menu(it) } },
                        )
                        shown.getOrNull(at)?.let { on ->
                            val facts = model.facts?.takeIf { it.first == on.stableId() }?.second ?: FanartRules.facts(on)
                            val name = on.title()
                            Row(Modifier.offset(60.dp, 838.dp).width(1800.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                // Both weights are there, so the heavy one coming in does not push the facts.
                                val size = if (name.length <= 34) 78 else if (name.length <= 52) 56 else 42
                                Box(Modifier.alignByBaseline()) {
                                    FanartText(name, size, FontWeight.Black, FanartInk.Light, Modifier.widthIn(max = 1420.dp).alpha(if (row) 1f else 0f), shadow = true)
                                    FanartText(name, size, FontWeight.ExtraLight, FanartInk.Light, Modifier.widthIn(max = 1420.dp).alpha(if (row) 0f else 1f), shadow = true)
                                }
                                val both = if (mix) parts.none { it.id == "type" || it.id == "media" && it.at != TmdbBrowseMedia.All.name } else kind == SeekKind.Everything
                                val what = if (both) FanartRules.kindOf(on)?.let { if (it == FanartKind.Films) "Film" else "Series" } else null
                                FanartFacts(listOfNotNull(what) + facts, 36, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline(), lead = true, shadow = true)
                            }
                        }
                    }
                    if (noteAlpha > 0f) {
                        var last by remember { mutableStateOf("") }
                        if (note != null) last = note
                        FanartText(last, 52, FontWeight.ExtraLight, FanartInk.Light, Modifier.offset(60.dp, 540.dp).width(1800.dp).alpha(noteAlpha), shadow = true)
                    }

                    // ---- The line, or the sentence. ----
                    if (mix) {
                        SeekSentence(
                            parts, part, lit = !row, turned = turned, turns = turns,
                            onPart = { i -> if (row || i != part) { state.onRow = false; partTo(i) } else turn(1, repeat = false) },
                            onTurn = { by -> state.onRow = false; turn(by, repeat = false) },
                        )
                    } else {
                        MusicFindLine(typed, state.letter, !row && past < 0, FanartInk.Light, ::pressLetter)
                        if (pastAlpha > 0f) {
                            var last by remember { mutableStateOf(recent) }
                            if (recent.isNotEmpty()) last = recent
                            Box(Modifier.offset(y = 420.dp).alpha(pastAlpha)) {
                                FanartText("Searched before", 34, FontWeight.Light, FanartInk.Light, Modifier.offset(60.dp, 0.dp), shadow = true)
                                MusicLines(
                                    remember(last) { last.map { MusicLine(it, it, emptyList()) } }, past.coerceAtLeast(0), resetKey = "past", ink = FanartInk.Light,
                                    width = 1700, rowHeight = 84, rows = 6, thin = 48, heavy = 74,
                                    onLine = { i -> last.getOrNull(i)?.let(state::search) }, onLineSecondary = { i -> last.getOrNull(i)?.let { act.forget(it) } },
                                    modifier = Modifier.offset(y = 64.dp), lit = past >= 0,
                                )
                            }
                        }
                    }

                    // ---- The foot. ----
                    if (counts.isNotEmpty() && hits.isNotEmpty()) MusicWords(
                        counts.map { "${it.first.label} ${it.second}" }, kind.ordinal, FanartInk.Light, shadow = true,
                        onWord = { i -> state.kind = SeekKind.entries[i]; state.at = 0; state.anchor = null; state.onRow = true },
                        modifier = Modifier.offset(60.dp, 972.dp),
                    )
                    if (mix && hits.isNotEmpty() && ahead == null && !model.loading) FanartText(
                        "%,d found".format(maxOf(model.total, hits.size)), 40, FontWeight.Light, FanartInk.Light,
                        Modifier.align(Alignment.BottomEnd).padding(end = 60.dp, bottom = 56.dp), shadow = true,
                    )
                }
                // The gallery names what it shows, small.
                if (wordsAlpha < 1f) FanartText(
                    artCard?.title().orEmpty(), 40, FontWeight.Black, FanartInk.Light,
                    Modifier.align(Alignment.BottomStart).padding(start = 60.dp, bottom = 56.dp).alpha(1f - wordsAlpha), shadow = true,
                )
                val clock by produceState(LocalTime.now()) {
                    while (true) {
                        delay(5_000)
                        value = LocalTime.now()
                    }
                }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) {
                    FanartClock(clock.hour * 60 + clock.minute, FanartInk.Light, shadow = true)
                }
            }
        }
    }
}

/** The character a keyboard's own Backspace carries. */
private const val BACKSPACE = 8
private const val SEARCH_WAIT_MS = 450L
private const val TURN_WAIT_MS = 350L
private const val LOOKING_MS = 350L
private const val FOCUS_TRIES = 50
/** The sentence and what stands under it end here, as a share of the screen's height. */
private const val SENTENCE_FOOT = 0.37f
