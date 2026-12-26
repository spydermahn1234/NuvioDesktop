package com.nuvio.app.features.details.fanart

import com.nuvio.app.features.home.fanart.FanartArrows
import com.nuvio.app.features.home.fanart.minus
import com.nuvio.app.features.remote.RemotePadScreen
import com.nuvio.app.features.remote.RemotePadRules
import com.nuvio.app.features.remote.RemotePadMirror
import com.nuvio.app.features.remote.RemotePadDo
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.nuvio.app.features.home.fanart.withCut
import com.nuvio.app.features.home.fanart.FanartCutHost
import com.nuvio.app.features.home.fanart.FanartCutLines
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.home.fanart.FanartAction
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.alpha
import com.nuvio.app.features.home.fanart.fanartAlpha
import com.nuvio.app.features.home.fanart.FanartAlpha
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPageText
import com.nuvio.app.features.home.fanart.FanartPalette
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.FanartTitlePage
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.music.fanart.MusicMenuItem
import com.nuvio.app.features.tonight.rememberTonightBright
import java.time.LocalTime
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

/** All the page knows. */
@Immutable
internal data class DetailModel(
    /** The title's first page; null until something is known about it. */
    val page: FanartPageText? = null,
    val art: FanartPicture? = null,
    val actions: List<Pair<FanartAction, String>> = emptyList(),
    val seasons: List<DetailSeason> = emptyList(),
    /** The episode to go on with: its season's place in [seasons], and its own. */
    val startSeason: Int = 0,
    val startEpisode: Int = 0,
    val cast: List<DetailPerson> = emptyList(),
    val collectionName: String = "",
    val collection: List<DetailLine> = emptyList(),
    val like: List<DetailLine> = emptyList(),
    val trailers: List<DetailLine> = emptyList(),
    val facts: List<DetailLine> = emptyList(),
    val scores: List<DetailScore> = emptyList(),
    val comments: List<DetailComment> = emptyList(),
    val person: DetailPersonPage? = null,
    val loading: Boolean = false,
    /** What went wrong, for the person to read. */
    val error: String? = null,
    val insights: List<FilmInsight> = emptyList(),
)

internal interface DetailActions {
    fun act(action: FanartAction)
    fun playEpisode(season: Int, episode: Int)
    fun episodeMenu(season: Int, episode: Int): List<MusicMenuItem>
    fun seasonMenu(season: Int): List<MusicMenuItem>
    /** What can be done with the title itself. */
    fun titleMenu(): List<MusicMenuItem>
    fun openTitle(place: DetailPlace, index: Int)
    fun playTrailer(index: Int)
    /** The person behind a line of the facts, or null. */
    fun personOf(fact: Int): DetailPerson?
    /** A line of the facts with no person behind it: a studio, an award. */
    fun openFact(fact: Int)
    /** The end of the comments is near. */
    fun moreComments()
    fun lookUp(person: DetailPerson)
    fun openWork(index: Int)
    fun retry()
}

/** Where the page is, and where each list was left. */
internal class FanartDetailsState(first: DetailPlace? = DetailPlace.Page) {
    /** Null until the title's places are known: then the page opens on the first of them. */
    val stack = mutableStateListOf<DetailPlace>().apply { first?.let(::add) }
    val place: DetailPlace? get() = stack.lastOrNull()
    /** The page under a menu. */
    val under: DetailPlace? get() = stack.lastOrNull { it != DetailPlace.Menu }
    /** The season that is open, as its place in the list; -1 until one was chosen: the one to go on with. */
    var season by mutableIntStateOf(-1)
    val at = mutableStateMapOf<String, Int>()
    var action by mutableIntStateOf(0)
    var menuAt by mutableIntStateOf(0)
    /** The line of the menu that asked "sure?" and waits for a second OK. */
    var asked by mutableIntStateOf(-1)
    /** The comment that gives the story away and is read all the same. */
    var spoilerRead by mutableStateOf<String?>(null)
    var person by mutableStateOf<DetailPerson?>(null)
    /** The faces shown beside a person who is not in the cast are only their own. */
    var fromCast by mutableStateOf(true)

    /** Beside: Left and Right change the place without leaving a way back through every one of them. */
    fun beside(to: DetailPlace) { if (stack.isEmpty()) stack += to else stack[stack.lastIndex] = to }
    fun into(to: DetailPlace) { if (stack.lastOrNull() != to) stack += to }
    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }
}

/** What is drawn of one place: kept as it was while it fades out. */
private data class Shown(val slot: String, val place: DetailPlace?, val lines: List<DetailLine>, val index: Int, val note: String?)

private val Areas = listOf(ShelfToneArea(0.03f, 0.15f, 0.60f, 0.72f, 0f), ShelfToneArea(0.03f, 0.77f, 0.68f, 0.95f, 0f), ShelfToneRules.CLOCK)
private val PageAreas = listOf(ShelfToneArea(0.20f, 0.30f, 0.80f, 0.85f, 0f), ShelfToneRules.CLOCK)
private const val FOCUS_TRIES = 50
private val MISSING_FOR = 1.minutes
/** Pictures that did not come, and when. */
private val missing = mutableStateMapOf<String, TimeMark>()

@OptIn(ExperimentalComposeUiApi::class, androidx.compose.animation.ExperimentalAnimationApi::class)
@Composable
internal fun FanartDetails(
    state: FanartDetailsState,
    model: DetailModel,
    actions: DetailActions,
    /** Something is over the page: the source list, a dialog. */
    covered: Boolean,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    /** What was on the screen when the page was asked for, under its own art until that has come. */
    before: ImageBitmap? = null,
) {
    remember { FanartSettingsRepository.ensureLoaded() }
    val settings by FanartSettingsRepository.state.collectAsStateWithLifecycle()
    val palette = if (settings.light) FanartPalette.Day else FanartPalette.Oled
    val act by rememberUpdatedState(actions)

    // ---- Where the page is. ----
    val places = remember(model) {
        FanartDetailsRules.places(model.seasons.size, model.cast.size, model.collection.size, model.like.size, model.trailers.size, model.facts.size, model.comments.size, model.insights.size)
    }
    val home = if (DetailPlace.Episodes in places) DetailPlace.Episodes else places.firstOrNull()
    LaunchedEffect(places, state.under) {
        // The page was asked for by "Details": it opens on what is there first, once that is known.
        if (state.stack.isEmpty()) home?.let { state.stack += it }
        // A place that has gone (the record came in richer, or poorer) gives way to the first.
        val at = state.under
        if (at == DetailPlace.Insights && at !in places && home == null) {
            state.stack.clear()
            state.stack += DetailPlace.Page
        }
        if (at != null && at != DetailPlace.Page && at != DetailPlace.Person && !(at == DetailPlace.Comment && DetailPlace.Comments in places) && at !in places && home != null) {
            state.stack.clear()
            state.stack += home
        }
    }
    val under = state.under
    val menuOpen = state.place == DetailPlace.Menu
    val season = if (state.season < 0) FanartRules.clamp(model.startSeason, model.seasons.size) else FanartRules.clamp(state.season, model.seasons.size)
    val open = model.seasons.getOrNull(season)
    val castLines = remember(model.cast) { model.cast.map { DetailLine(it.key, it.name, story = it.role, facts = it.facts) } }
    val commentLines = remember(model.comments) { model.comments.map { it.line } }
    fun linesOf(place: DetailPlace?): List<DetailLine> = when (place) {
        DetailPlace.Seasons -> model.seasons.map { it.line }
        DetailPlace.Episodes -> open?.episodes.orEmpty()
        DetailPlace.Cast -> castLines
        DetailPlace.Collection -> model.collection
        DetailPlace.Like -> model.like
        DetailPlace.Trailers -> model.trailers
        DetailPlace.Facts -> model.facts
        DetailPlace.Insights -> model.insights.map { DetailLine("byte:${it.section.name}", it.label) }
        DetailPlace.Comments, DetailPlace.Comment -> commentLines
        DetailPlace.Person -> model.person?.takeIf { it.key == state.person?.key }?.works.orEmpty()
        else -> emptyList()
    }
    val lines = remember(under, model, season, state.person, castLines) { linesOf(under) }
    val slot = when (under) {
        DetailPlace.Episodes -> "Episodes:${open?.number}"
        DetailPlace.Person -> "Person:${state.person?.key}"
        // Going to the next comment while reading moves the list as well.
        DetailPlace.Comment -> DetailPlace.Comments.name
        else -> under?.name ?: "none"
    }
    // How one picture becomes the next, and one place the next: a key has its own cut (FanartCuts.kt).
    val cuts = remember { FanartCutter() }
    val first = when {
        under == DetailPlace.Seasons -> season
        under == DetailPlace.Episodes && season == model.startSeason -> model.startEpisode
        else -> 0
    }
    val index = FanartRules.clamp(state.at[slot] ?: first, lines.size)
    val line = lines.getOrNull(index)
    val insight = model.insights.getOrNull(index).takeIf { under == DetailPlace.Insights }
    // Returning to a category, changing title/profile/pairing/content, or covering it always hides it again.
    var insightRevealed by remember(under, insight, model.insights, covered) { mutableStateOf(false) }
    val reading = under == DetailPlace.Comment && !menuOpen
    LaunchedEffect(under, index, lines.size) {
        if ((under == DetailPlace.Comments || under == DetailPlace.Comment) && index >= lines.size - 3) act.moreComments()
    }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(under, index) { if (reading) scroll.scrollTo(0) }

    // ---- The menu: of the episode or the season in focus, or of the title itself. ----
    val menu: List<MusicMenuItem> = if (!menuOpen) emptyList() else when (FanartDetailsRules.menuOf(under)) {
        DetailMenu.Episode -> actions.episodeMenu(season, index)
        DetailMenu.Season -> actions.seasonMenu(index)
        DetailMenu.Title -> actions.titleMenu()
        null -> emptyList()
    }
    val menuIndex = FanartRules.clamp(state.menuAt, menu.size)
    val menuLines = menu.mapIndexed { i, it -> DetailLine(it.title, it.title, if (i == state.asked) it.sure else it.fact) }

    // ---- The picture. ----
    val faces = !menuOpen && (under == DetailPlace.Cast || under == DetailPlace.Person)
    val wanted = when {
        under == null || under == DetailPlace.Page || under == DetailPlace.Facts || under == DetailPlace.Insights || under == DetailPlace.Comments || under == DetailPlace.Comment || faces -> model.art
        else -> line?.picture ?: model.art
    }
    val best = wanted?.takeIf { (missing[it.url]?.elapsedNow() ?: Duration.INFINITE) > MISSING_FOR } ?: model.art
    var picture by remember { mutableStateOf<FanartPicture?>(null) }
    LaunchedEffect(best) {
        if (best == null) return@LaunchedEffect
        if (picture != null && !cuts.hurried) delay(FanartMotion.ART_WAIT_MS)
        picture = best
    }

    // ---- The gallery: nothing pressed for a while, so only the picture is left. ----
    var input by remember { mutableIntStateOf(0) }
    var idle by remember { mutableStateOf(false) }
    val canIdle = !covered && !faces && !menuOpen && !reading && under != DetailPlace.Insights && picture != null && model.error == null && under != null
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
    val readable = rememberTonightBright(picture, if (under == DetailPlace.Page) PageAreas else Areas)
    val bright by animateFloatAsState(
        when {
            idle -> 1f
            menuOpen -> minOf(readable, 0.34f)
            under == DetailPlace.Page -> minOf(readable, 0.5f)
            under == DetailPlace.Facts -> minOf(readable, 0.42f)
            under == DetailPlace.Insights -> minOf(readable, 0.25f)
            reading -> minOf(readable, 0.2f)
            else -> minOf(readable, 0.55f)
        },
        tween(if (idle) FanartMotion.IDLE_FADE_MS else 600), label = "detailBright",
    )

    // ---- What the keys do. ----
    fun set(to: Int) { state.at[slot] = to }
    fun moveBy(by: Int, repeat: Boolean) {
        if (lines.isEmpty()) return
        cuts.plan(FanartCutKind.Depth, by)
        set(if (repeat) FanartRules.clamp(index + by, lines.size) else FanartRules.wrap(index + by, lines.size))
    }
    /** To what lies beside: the slash takes the words with it. */
    fun slash(dir: Int) = cuts.start(scope, FanartCutKind.Slash, dir, quick = true)
    fun leave() {
        if (under == DetailPlace.Insights && insightRevealed) { insightRevealed = false; return }
        if (!state.back()) onExit()
    }
    fun openPerson(who: DetailPerson, fromCast: Boolean) {
        state.person = who
        state.fromCast = fromCast
        state.at.remove("Person:${who.key}")
        act.lookUp(who)
        state.into(DetailPlace.Person)
    }
    fun openPlaces() { home?.let { cuts.plan(FanartCutKind.Dive); state.into(it) } }
    val holds = !menuOpen && when (FanartDetailsRules.menuOf(under)) {
        null -> false
        DetailMenu.Title -> model.page != null && model.error == null
        else -> lines.isNotEmpty()
    }
    fun hold(i: Int = index) {
        if (!holds) return
        if (lines.isNotEmpty()) set(i)
        state.menuAt = 0
        state.asked = -1
        state.into(DetailPlace.Menu)
    }
    fun menuTo(to: Int) {
        state.menuAt = to
        state.asked = -1
    }
    fun press(i: Int) {
        when (val a = model.actions.getOrNull(i)?.first) {
            null -> Unit
            FanartAction.Details -> openPlaces()
            FanartAction.More -> hold()
            else -> act.act(a)
        }
    }
    fun enter() {
        when {
            menuOpen -> menu.getOrNull(menuIndex)?.let { chosen ->
                if (chosen.sure != null && state.asked != menuIndex) {
                    state.asked = menuIndex
                    return
                }
                if (!chosen.stays) state.back()
                chosen.run()
            }
            model.error != null -> act.retry()
            under == DetailPlace.Page -> press(FanartRules.wrap(state.action, model.actions.size))
            line == null -> Unit
            under == DetailPlace.Seasons -> { state.season = index; slash(1); state.beside(DetailPlace.Episodes) }
            under == DetailPlace.Episodes -> act.playEpisode(season, index)
            under == DetailPlace.Cast -> model.cast.getOrNull(index)?.let { openPerson(it, true) }
            under == DetailPlace.Collection || under == DetailPlace.Like -> act.openTitle(under, index)
            under == DetailPlace.Trailers -> act.playTrailer(index)
            under == DetailPlace.Facts -> act.personOf(index)?.let { openPerson(it, false) } ?: act.openFact(index)
            under == DetailPlace.Insights -> if (insight?.requiresReveal == true) insightRevealed = !insightRevealed
            under == DetailPlace.Person -> act.openWork(index)
            under == DetailPlace.Comments -> { state.spoilerRead = null; state.into(DetailPlace.Comment) }
            reading -> state.spoilerRead = line.key
        }
    }
    fun goTo(to: DetailPlace) {
        if (to == under) return
        slash(if (places.indexOf(to) > places.indexOf(under)) 1 else -1)
        state.beside(to)
    }
    fun read(by: Int) { scope.launch { scroll.animateScrollTo((scroll.value + by * (scroll.viewportSize * 0.6f).toInt()).coerceIn(0, scroll.maxValue), tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease)) } }
    fun arrows(dx: Int, dy: Int, repeat: Boolean) {
        when {
            menuOpen && dx != 0 && menu.getOrNull(menuIndex)?.step != null -> menu[menuIndex].step?.invoke(dx)
            menuOpen -> if (dy != 0 && menu.isNotEmpty()) menuTo(if (repeat) FanartRules.clamp(menuIndex + dy, menu.size) else FanartRules.wrap(menuIndex + dy, menu.size)) else if (dx < 0 && !repeat) state.back()
            // In a comment Up and Down read on, Left and Right go to the one beside it.
            reading -> if (dy != 0) read(dy) else if (!repeat && index + dx in lines.indices) { slash(dx); set(index + dx) }
            under == DetailPlace.Page -> if (dx != 0) { if (model.actions.isNotEmpty()) state.action = FanartRules.wrap(state.action + dx, model.actions.size) } else if (dy > 0 && !repeat) openPlaces()
            dy != 0 -> moveBy(dy, repeat)
            // A held key never changes the place.
            repeat || dx == 0 -> Unit
            under == DetailPlace.Person -> if (dx < 0) leave()
            under == DetailPlace.Seasons && dx > 0 -> { state.season = index; slash(1); state.beside(DetailPlace.Episodes) }
            else -> {
                val to = places.indexOf(under) + dx
                if (to < 0) leave() else places.getOrNull(to)?.let(::goTo)
            }
        }
    }

    // ---- The phone's pad (RemotePad). ----
    val pad = if (covered || under == null) null else {
        val base = RemotePadScreen(place = "title", heading = model.page?.title.orEmpty(), art = (picture ?: model.art)?.url)
        val names = lines.map { it.title }
        val beside = places.indexOf(under)
        when {
            menuOpen -> base.copy(
                row = "Menu", title = menu.getOrNull(menuIndex)?.title.orEmpty(), facts = menu.getOrNull(menuIndex)?.fact.orEmpty(), key = "OK", left = "Close",
                up = RemotePadRules.beside(menu.map { it.title }, menuIndex, -1, wraps = true), down = RemotePadRules.beside(menu.map { it.title }, menuIndex, 1, wraps = true),
            )
            under == DetailPlace.Page -> model.actions.map { it.second }.let { said ->
                val at = FanartRules.wrap(state.action, said.size)
                base.copy(
                    title = model.page?.title.orEmpty(), heading = "", facts = RemotePadRules.facts(model.page?.facts.orEmpty()), down = home?.label,
                    left = RemotePadRules.beside(said, at, -1, wraps = true), right = RemotePadRules.beside(said, at, 1, wraps = true), key = said.getOrNull(at) ?: "OK",
                )
            }
            else -> base.copy(
                row = if (under == DetailPlace.Episodes) open?.line?.title ?: under.label else if (under == DetailPlace.Person) state.person?.name.orEmpty() else under.label,
                title = line?.let { l -> l.number?.let { "$it ${l.title}" } ?: l.title }.orEmpty(),
                facts = if (under == DetailPlace.Insights) {
                    if (insight?.requiresReveal == true) "Spoilers hidden until revealed on TV" else "Cached guide from Byte"
                } else RemotePadRules.facts(listOfNotNull(line?.fact) + line?.facts.orEmpty()), index = index, count = lines.size,
                up = if (reading) null else RemotePadRules.beside(names, index, -1, wraps = true), down = if (reading) null else RemotePadRules.beside(names, index, 1, wraps = true),
                left = places.getOrNull(beside - 1)?.label ?: "Back", right = if (beside < 0) null else places.getOrNull(beside + 1)?.label,
                key = when {
                    under == DetailPlace.Insights -> if (insight?.requiresReveal == true) if (insightRevealed) "Hide" else "Reveal" else "Read"
                    under == DetailPlace.Episodes || under == DetailPlace.Trailers -> "Play"
                    else -> "Open"
                },
            )
        }
    }
    RemotePadMirror(pad) { asked ->
        wake()
        when (asked) {
            RemotePadDo.Up -> arrows(0, -1, false)
            RemotePadDo.Down -> arrows(0, 1, false)
            RemotePadDo.Left -> arrows(-1, 0, false)
            RemotePadDo.Right -> arrows(1, 0, false)
            RemotePadDo.Ok, RemotePadDo.Go -> enter()
            RemotePadDo.Hold -> hold()
            RemotePadDo.Wake -> Unit
        }
    }

    val root = remember { FocusRequester() }
    var enterAt by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    var backDown by remember { mutableStateOf(false) }
    var swallowUp by remember { mutableStateOf<Key?>(null) }
    var pressed by remember { mutableStateOf<Key?>(null) }
    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown && event.type != KeyEventType.KeyUp) return false
        if (covered) return false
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
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) backDown = true
            else if (backDown) {
                backDown = false
                leave()
            }
            return true
        }
        if (nav == Key.Enter || nav == Key.NumPadEnter) {
            val at = System.currentTimeMillis()
            if (down) {
                if (enterAt == 0L) {
                    // The OK that opened the page is still down when it opens: only a press that began here counts.
                    if (!repeat) enterAt = at
                    held = false
                } else if (!held && at - enterAt >= FanartMotion.HOLD_MS && holds) {
                    held = true
                    hold()
                }
            } else if (enterAt != 0L) {
                val long = at - enterAt >= FanartMotion.HOLD_MS && holds
                enterAt = 0L
                if (!held) if (long) hold() else enter()
            }
            return true
        }
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        val run: () -> Unit = when (nav) {
            Key.DirectionLeft -> { { arrows(-1, 0, repeat) } }
            Key.DirectionRight -> { { arrows(1, 0, repeat) } }
            Key.DirectionUp -> { { arrows(0, -1, repeat) } }
            Key.DirectionDown -> { { arrows(0, 1, repeat) } }
            Key.PageUp -> { { if (!menuOpen && lines.isNotEmpty()) set(FanartRules.clamp(index - 7, lines.size)) } }
            Key.PageDown -> { { if (!menuOpen && lines.isNotEmpty()) set(FanartRules.clamp(index + 7, lines.size)) } }
            Key.LeftBracket, Key.RightBracket -> { {
                if (!repeat && under == DetailPlace.Episodes && !menuOpen) {
                    val by = if (nav == Key.LeftBracket) -1 else 1
                    if (season + by in model.seasons.indices) slash(by)
                    state.season = FanartRules.clamp(season + by, model.seasons.size)
                    state.at.remove(DetailPlace.Seasons.name)
                }
            } }
            Key.Menu -> { { if (!repeat) hold() } }
            else -> return false
        }
        if (down) run()
        return true
    }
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

    // ---- Drawing. ----
    @Composable
    fun fade(on: Boolean, label: String): FanartAlpha =
        fanartAlpha(animateFloatAsState(if (on) 1f else 0f, tween(if (idle) FanartMotion.IDLE_FADE_MS else FanartMotion.FADE_MS), label = label))
    val facesAlpha = fade(faces, "detailFaces").withCut(faces, cuts)
    // Off the faces: what stands on the picture keeps its own colour until the slash has passed it.
    val darkAlpha = fade(!faces, "detailDark").withCut(!faces, cuts)
    val wordsAlpha = fade(!idle, "detailWords")
    val listed = menuOpen || under != null && under != DetailPlace.Page && under != DetailPlace.Person
    val tabsAlpha = fade(listed && !idle, "detailTabs")
    val numbered = !idle && !menuOpen && (under == DetailPlace.Seasons || under == DetailPlace.Episodes)
    val numberAlpha = fade(numbered, "detailNumber").withCut(numbered, cuts)
    val big = menu.getOrNull(menuIndex)?.big
    val bigAlpha = fade(big != null, "detailBig")
    val scored = !idle && under == DetailPlace.Facts
    val scoresAlpha = fade(scored, "detailScores").withCut(scored, cuts)
    var wheel by remember { mutableFloatStateOf(0f) }
    var pointer by remember { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(FanartInk.Dark)
            .keyLayer("FanartDetails", active = !covered) { root.requestFocusLogged() }
            .focusGroup()
            .focusRequester(root)
            .onPreviewKeyEvent(::onKey)
            .onKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
            .focusable()
            .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
                val at = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                val was = pointer
                pointer = at
                if (was != null && (abs(at.x - was.x) > 2f || abs(at.y - was.y) > 2f)) wake()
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
                val change = event.changes.firstOrNull()?.scrollDelta ?: return@onPointerEvent
                wheel += change.y + change.x
                if (abs(wheel) < 1f) return@onPointerEvent
                val by = if (wheel > 0) 1 else -1
                wheel = 0f
                if (menuOpen) menuTo(FanartRules.clamp(menuIndex + by, menu.size)) else if (reading) read(by) else if (under != DetailPlace.Page) moveBy(by, true)
            },
    ) {
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(density) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                before?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                FanartArt(picture, Modifier.fillMaxSize(), drift = { drift.value }, cuts = cuts, onFailed = { missing[it] = TimeSource.Monotonic.markNow() })
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))
                if (facesAlpha > 0f) Box(Modifier.fillMaxSize().alpha(facesAlpha)) {
                    Box(Modifier.fillMaxSize().background(palette.page))
                    // The faces stay as they were while they fade.
                    val alone = under == DetailPlace.Person && !state.fromCast
                    val people = if (alone) listOfNotNull(state.person) else model.cast
                    val at = when {
                        alone -> 0
                        under == DetailPlace.Person -> model.cast.indexOfFirst { it.key == state.person?.key }.coerceAtLeast(0)
                        else -> FanartRules.clamp(state.at[DetailPlace.Cast.name] ?: 0, model.cast.size)
                    }
                    if (people.isNotEmpty()) DetailFaces(
                        people, at, person = under == DetailPlace.Person, height = height,
                        onFace = { i -> if (under == DetailPlace.Cast) { if (i == at) enter() else set(i) } },
                        photoOf = { who -> who.photo ?: model.person?.takeIf { it.key == who.key }?.photo },
                    )
                }
                if (numberAlpha > 0f) {
                    val number = if (under == DetailPlace.Seasons) model.seasons.getOrNull(index)?.number else open?.numbers?.getOrNull(FanartRules.clamp(state.at["Episodes:${open.number}"] ?: if (season == model.startSeason) model.startEpisode else 0, open.numbers.size))
                    var last by remember { mutableIntStateOf(number ?: 1) }
                    if (number != null && (under == DetailPlace.Seasons || under == DetailPlace.Episodes)) last = number
                    Box(Modifier.fillMaxSize().alpha(numberAlpha)) { DetailNumber(last) }
                }
                if (bigAlpha > 0f) {
                    var last by remember { mutableIntStateOf(big ?: 1) }
                    if (big != null) last = big
                    DetailNumber(last, Modifier.alpha(bigAlpha))
                }
                if (scoresAlpha > 0f) Box(Modifier.fillMaxSize().alpha(scoresAlpha)) { DetailScores(model.scores) }

                // ---- The words of a place: the old ones fade away as they were. ----
                val note = when {
                    model.error != null -> "${model.error.trimEnd('.')}. Press OK to try again."
                    under == DetailPlace.Person -> state.person?.let { who -> model.person?.takeIf { it.key == who.key }?.works.let { if (it == null) "Looking" else if (it.isEmpty()) "No other titles found" else null } }
                    under == null && !model.loading && model.page != null && places.isEmpty() -> "There is nothing more about this title"
                    else -> null
                }
                val shown = if (menuOpen) Shown("Menu:$slot", DetailPlace.Menu, menuLines, menuIndex, null) else Shown(if (reading) "Comment:$index" else slot, under, lines, index, note)
                FanartCutHost(shown, key = shown.slot, cutter = cuts, modifier = Modifier.fillMaxSize().alpha(wordsAlpha)) { page ->
                    val flat = page.place == DetailPlace.Cast || page.place == DetailPlace.Person
                    val color = if (flat) palette.text else FanartInk.Light
                    val at = page.lines.getOrNull(page.index)
                    val live = page.slot == shown.slot && page.place != DetailPlace.Comment
                    fun tapped(i: Int) {
                        if (!live) return
                        if (menuOpen) { if (i == menuIndex) enter() else state.menuAt = i } else if (i == index) enter() else set(i)
                    }
                    when (page.place) {
                        null -> Unit
                        DetailPlace.Page -> {
                            val action = FanartRules.wrap(state.action, model.actions.size)
                            model.page?.let {
                                FanartTitlePage(it, model.actions.getOrNull(action)?.second.orEmpty(), model.actions.size > 1, onAction = { press(action) }, onStep = { by -> state.action = action + by })
                            }
                        }
                        DetailPlace.Person -> state.person?.let { who ->
                            val size = FanartDetailsRules.nameSize(who.name)
                            Box(Modifier.offset(860.dp, 170.dp).size(1000.dp, 300.dp), contentAlignment = Alignment.BottomStart) {
                                FanartText(who.name, size, FontWeight.Black, color, maxLines = 2, lineHeight = 0.98f)
                            }
                            model.person?.takeIf { it.key == who.key }?.born?.let { FanartText(it, 38, FontWeight.Light, color, Modifier.offset(860.dp, 500.dp).width(1000.dp)) }
                            DetailList(
                                page.lines, page.index, page.slot, color, false, ::tapped, {}, Modifier.fillMaxSize(),
                                DetailListSize(x = 860, y = 620, above = 0, below = ((height.value - 700) / 84).toInt().coerceIn(3, 6), thin = 48, heavy = 72, width = 860),
                            )
                        }
                        DetailPlace.Comment -> model.comments.getOrNull(page.index)?.let { c ->
                            FanartText(c.line.title, FanartDetailsRules.nameSize(c.line.title).coerceAtMost(84), FontWeight.Black, color, Modifier.offset(140.dp, 150.dp).width(1400.dp), shadow = true)
                            FanartFacts(c.line.facts, 34, FontWeight.Light, color, Modifier.offset(140.dp, 262.dp), shadow = true)
                            val hidden = c.spoiler && state.spoilerRead != c.line.key
                            Box(
                                Modifier.offset(140.dp, 340.dp).size(1400.dp, height - 400.dp).verticalScroll(scroll, enabled = false)
                                    .pointerInput(Unit) { detectTapGestures { enter() } },
                            ) { FanartText(if (hidden) "This comment gives the story away. Press OK to read it." else c.text, 40, FontWeight.Light, color, shadow = true, maxLines = Int.MAX_VALUE, lineHeight = 1.42f) }
                        }
                        DetailPlace.Insights -> {
                            // Never draw a revealed insight in a retained fade frame or after a pairing swap.
                            if (live && under == DetailPlace.Insights) DetailBytePane(model.insights, index, insightRevealed, height, ::tapped)
                        }
                        DetailPlace.Menu, DetailPlace.Facts ->
                            DetailList(page.lines, page.index, page.slot, color, true, ::tapped, {}, Modifier.fillMaxSize(), DetailListSize(below = 7, width = if (page.place == DetailPlace.Facts) 760 else 1100))
                        else -> DetailList(
                            page.lines, page.index, page.slot, color, !flat, ::tapped, { i -> if (live) hold(i) }, Modifier.fillMaxSize(),
                            DetailListSize(width = if (flat) 860 else if (page.place == DetailPlace.Episodes || page.place == DetailPlace.Seasons) 1000 else 1100),
                        )
                    }
                    if (page.place != null && page.place != DetailPlace.Page && page.place != DetailPlace.Person && page.place != DetailPlace.Menu && page.place != DetailPlace.Facts && page.place != DetailPlace.Insights && page.place != DetailPlace.Comment) {
                        DetailFoot(at?.story.orEmpty(), at?.facts.orEmpty(), at?.share, color, !flat, height, width = if (flat) 940 else 1240)
                    }
                    page.note?.let {
                        FanartText(
                            it, 44, FontWeight.ExtraLight, color,
                            Modifier.offset(if (flat) 860.dp else 140.dp, if (flat) 630.dp else 410.dp).width(1000.dp).pointerInput(Unit) { detectTapGestures { enter() } }, shadow = !flat, maxLines = 2, lineHeight = 1.3f,
                        )
                    }
                }
                if (tabsAlpha > 0f) {
                    val names = if (menuOpen) listOf((if (FanartDetailsRules.menuOf(under) == DetailMenu.Title) model.page?.title else line?.title).orEmpty()) else places.map { p ->
                        when (p) {
                            DetailPlace.Episodes -> open?.label ?: p.label
                            else -> p.label
                        }
                    }
                    var last by remember { mutableStateOf(names to 0) }
                    if (listed) last = names to if (menuOpen) 0 else places.indexOf(if (under == DetailPlace.Comment) DetailPlace.Comments else under)
                    @Composable
                    fun tabs(color: Color, shadow: Boolean, on: FanartAlpha) {
                        if (on > 0f) Box(Modifier.fillMaxSize().alpha(on)) { DetailTabs(last.first, last.second, color, shadow, onTab = { i -> if (!menuOpen) places.getOrNull(i)?.let { p -> if (p == under) Unit else goTo(p) } }, Modifier.alpha(tabsAlpha)) }
                    }
                    tabs(FanartInk.Light, true, darkAlpha)
                    tabs(palette.text, false, facesAlpha)
                }
                val clock by produceState(LocalTime.now()) {
                    while (true) {
                        delay(5_000)
                        value = LocalTime.now()
                    }
                }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) {
                    // Over the faces the clock is on a picture; on a person's page it is on the page.
                    val onPage = under == DetailPlace.Person && !menuOpen
                    FanartClock(clock.hour * 60 + clock.minute, if (onPage) palette.text else FanartInk.Light, shadow = !onPage)
                }
                FanartCutLines(cuts)
            }
        }
    }
}
