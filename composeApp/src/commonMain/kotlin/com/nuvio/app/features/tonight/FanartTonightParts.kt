package com.nuvio.app.features.tonight

import com.nuvio.app.core.ui.navigationKey
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.LocalPlatformContext
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.home.fanart.FanartCutLines
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPageText
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.FanartTitlePage
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.shelves.ShelfBackdropGrids
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.premiere.Premiere
import com.nuvio.app.features.tmdb.TmdbService
import kotlinx.coroutines.CancellationException

/*
 * fork:fanart-look - the pieces of What to watch: one frame with one art layer that all its screens share (so going from one
 * to another never shows black), the panels cut by a slash, and a title's page with its trailer.
 */

/** What is behind the words. A screen says what it wants with [TonightArt]; the picture stays while the screen changes. */
internal class TonightStage {
    var picture by mutableStateOf<FanartPicture?>(null)
    var bright by mutableStateOf(1f)
    var height by mutableStateOf(1080.dp)
    /** How one picture becomes the next: a key has its own cut (FanartCuts.kt). */
    val cuts = FanartCutter()

    /** Before the screen has the key: the picture it asks for comes in this way. */
    fun key(event: KeyEvent) {
        if (event.type != KeyEventType.KeyDown) return
        when (event.navigationKey()) {
            Key.DirectionUp -> cuts.plan(FanartCutKind.Depth, -1)
            Key.DirectionDown -> cuts.plan(FanartCutKind.Depth, 1)
            Key.DirectionLeft -> cuts.plan(FanartCutKind.Slash, -1)
            Key.DirectionRight -> cuts.plan(FanartCutKind.Slash, 1)
            Key.Enter, Key.NumPadEnter, Key.Back, Key.Escape, Key.Backspace -> cuts.plan(FanartCutKind.Dive)
            else -> Unit
        }
    }
}

internal val LocalTonightStage = staticCompositionLocalOf { TonightStage() }

/** Pictures without words, by title, for those whose own has the title painted in. Kept for the session. */
private val plainArt = mutableStateMapOf<String, String>()
private val plainAsked = HashSet<String>()

/** Looks for a picture without words for each of [titles]: the look sets its own title over it. The one shown first fades into it. */
@Composable
internal fun TonightPlainArt(titles: List<TonightTitle>) {
    LaunchedEffect(titles.map { it.key }) {
        for (t in titles) {
            val own = t.backdrop?.takeIf { it.isNotBlank() } ?: continue
            if (t.key in plainAsked) continue
            val kind = if (t.kind == TonightKind.Show) "series" else "movie"
            val found = try {
                val id = t.tmdbId ?: TmdbService.ensureTmdbId(t.id, kind)?.toIntOrNull() ?: continue
                TmdbService.fetchBackdropUrls(id, kind, textlessOnly = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                continue
            }
            plainAsked += t.key
            FanartTonightRules.plainPicture(own, found)?.let { plainArt[t.key] = it }
        }
    }
}

internal fun TonightTitle.fanartPicture(): FanartPicture? =
    (plainArt[key] ?: backdrop)?.takeIf { it.isNotBlank() }?.let { FanartPicture(it.replace("/t/p/w780/", "/t/p/w1280/")) }
        ?: poster?.takeIf { it.isNotBlank() }?.let { FanartPicture(it, blurred = true) }

/** The 1920-wide page, its art and its clock. */
@Composable
internal fun FanartTonightFrame(clock: TonightClock, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val stage = remember { TonightStage() }
    remember { FanartSettingsRepository.ensureLoaded() }
    BoxWithConstraints(modifier.fillMaxSize().background(FanartInk.Dark).onPreviewKeyEvent { stage.key(it); false }) {
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(density) { maxHeight.toPx() } / unit).dp
        SideEffect { stage.height = height }
        val bright by animateFloatAsState(stage.bright, tween(600), label = "tonightBright")
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily(), LocalTonightStage provides stage) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                FanartArt(stage.picture, Modifier.fillMaxSize(), cuts = stage.cuts)
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))
                // Under the words: over the three pictures of the home, which move their own slashes, there is none.
                FanartCutLines(stage.cuts)
                content()
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) {
                    FanartClock(clock.minuteOfDay, FanartInk.Light, shadow = true)
                }
            }
        }
    }
}

/** Puts [title] behind the words, darkened as far as [areas] need, or to [bright]. A title with no picture keeps the last one. */
@Composable
internal fun TonightArt(title: TonightTitle?, areas: List<ShelfToneArea>, bright: Float? = null) {
    val stage = LocalTonightStage.current
    TonightPlainArt(listOfNotNull(title))
    val picture = title?.fanartPicture()
    val level = rememberTonightBright(picture, areas)
    SideEffect {
        if (picture != null) stage.picture = picture
        stage.bright = bright ?: level
    }
}

@Composable
internal fun rememberTonightBright(picture: FanartPicture?, areas: List<ShelfToneArea>): Float {
    val settings by FanartSettingsRepository.state.collectAsStateWithLifecycle()
    val context = LocalPlatformContext.current
    val level by produceState<Float?>(null, picture?.url, areas) {
        val url = picture?.url ?: return@produceState
        val grid = ShelfBackdropGrids.cached(url) ?: ShelfBackdropGrids.load(context, url)
        value = grid?.let { g -> areas.mapNotNull { ShelfToneRules.level(g, it, 1920f, 1080f) }.maxOrNull() }
    }
    return FanartRules.brightness(level, settings.brightness)
}

/** A screen of What to watch: it owns the keys, and its words fade in over the art that is there. */
@Composable
internal fun TonightPane(focus: FocusRequester, keys: Modifier, content: @Composable () -> Unit) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(FanartMotion.FADE_MS)) }
    Box(
        Modifier
            .fillMaxSize()
            // Focus router fallback (KeyLayers): an arrow or OK that went to no one puts focus back here.
            .keyLayer("Tonight") { focus.requestFocusLogged() }
            .focusRequester(focus)
            .focusable()
            .then(keys)
            .graphicsLayer { alpha = shown.value },
    ) { content() }
}

/** Where we are, top left: the [heavy] word is the one in focus. */
@Composable
internal fun TonightCrumbs(words: List<String>, heavy: Int = 0, steps: Boolean = false, onWord: (Int) -> Unit = {}) {
    val click by rememberUpdatedState(onWord)
    Row(Modifier.offset(60.dp, 58.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        words.forEachIndexed { i, word ->
            if (i > 0) FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
            if (steps && i == heavy) FanartText("‹", 40, FontWeight.Light, FanartInk.Accent, shadow = true)
            FanartText(
                word, 40, if (i == heavy) FontWeight.Black else FontWeight.Light, FanartInk.Light,
                Modifier.widthIn(max = 900.dp).pointerInput(i) { detectTapGestures { click(i) } }, shadow = true,
            )
            if (steps && i == heavy) FanartText("›", 40, FontWeight.Light, FanartInk.Accent, shadow = true)
        }
    }
}

/** What a screen says when it has nothing to show. */
@Composable
internal fun TonightNote(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        FanartText(text, 52, FontWeight.ExtraLight, FanartInk.Light, Modifier.width(1400.dp), shadow = true, maxLines = 3, lineHeight = 1.3f, align = TextAlign.Center)
    }
}

internal const val TONIGHT_GATHERING = "Gathering tonight’s titles"

/**
 * Pictures side by side, edge to edge, cut by the look's slash from the top of the screen to its foot. [edges] is read while
 * drawing, so the panels move without anything being laid out again.
 */
@Composable
internal fun TonightPanels(pictures: List<FanartPicture?>, bright: List<Float>, edges: () -> FloatArray, onPanel: (Int) -> Unit, modifier: Modifier = Modifier) {
    val click by rememberUpdatedState(onPanel)
    val at by rememberUpdatedState(edges)
    Box(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { tap -> click(FanartTonightRules.panelAt(at(), tap.x.toDp().value, tap.y.toDp().value, size.height.toDp().value)) }
            },
    ) {
        pictures.forEachIndexed { i, picture ->
            val light by animateFloatAsState(bright.getOrElse(i) { 1f }, tween(500), label = "tonightPanel")
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    val e = at()
                    val lean = FanartTonightRules.LEAN.dp.toPx() / 2f
                    val left = e[i].dp.toPx()
                    val right = e[i + 1].dp.toPx()
                    val cut = Path().apply {
                        moveTo(left + lean, 0f)
                        lineTo(right + lean, 0f)
                        lineTo(right - lean, size.height)
                        lineTo(left - lean, size.height)
                        close()
                    }
                    clipPath(cut) { this@drawWithContent.drawContent() }
                },
            ) {
                Box(
                    Modifier.fillMaxSize().background(FanartInk.Dark).graphicsLayer {
                        // The middle of the picture is in the middle of what is seen of the panel.
                        val e = at()
                        val l = e[i].coerceAtLeast(0f)
                        val r = e[i + 1].coerceAtMost(FanartTonightRules.WIDTH)
                        translationX = ((l + r) / 2f - 960f).dp.toPx()
                    },
                ) { FanartArt(picture, Modifier.fillMaxSize()) }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - light }.background(FanartInk.Dark))
            }
        }
        // The slashes.
        Box(
            Modifier.fillMaxSize().drawWithContent {
                val e = at()
                val lean = FanartTonightRules.LEAN.dp.toPx() / 2f
                for (i in 1 until e.lastIndex) {
                    val x = e[i].dp.toPx()
                    drawLine(FanartInk.Accent, Offset(x + lean * 1.1f, -size.height * 0.05f), Offset(x - lean * 1.1f, size.height * 1.05f), strokeWidth = 10.dp.toPx())
                }
            },
        )
    }
}

/** One thing a title's page can do. [sure]: it asks once more, in these words. */
internal class TonightPageAction(val label: String, val sure: String? = null, val run: () -> Unit)

/** A title's page over any of the screens, opened by holding OK; it takes the keys while it is open. */
internal class TonightPageState {
    var title by mutableStateOf<TonightTitle?>(null)
        private set
    var why by mutableStateOf("")
        private set
    var trailer by mutableStateOf(false)
    var action by mutableIntStateOf(0)
    var asking by mutableStateOf(false)
    internal var actions: List<TonightPageAction> = emptyList()

    fun open(of: TonightTitle?, why: String = "") {
        title = of ?: return
        this.why = why
        action = 0
        asking = false
        trailer = false
    }

    fun close() {
        title = null
        trailer = false
    }

    fun step(by: Int) {
        action = FanartRules.wrap(action + by, actions.size)
        asking = false
    }

    fun run() {
        val a = actions.getOrNull(action) ?: return
        if (a.sure != null && !asking) {
            asking = true
            return
        }
        asking = false
        a.run()
    }

    /** True when the page took [key]. */
    fun key(key: TonightKey): Boolean {
        if (title == null) return false
        when {
            key == TonightKey.Back -> if (trailer) trailer = false else if (asking) asking = false else close()
            trailer -> if (key == TonightKey.Ok) actions.firstOrNull()?.run?.invoke()
            key == TonightKey.Left -> step(-1)
            key == TonightKey.Right -> step(1)
            key == TonightKey.Ok -> run()
        }
        return true
    }
}

/** Draws [state]'s page. The first action must be Play: it is what OK does over the trailer. */
@Composable
internal fun TonightTitlePage(
    state: TonightPageState,
    clock: TonightClock,
    minutesUntilBed: Int,
    focus: FocusRequester,
    onPlay: (TonightTitle) -> Unit,
    onDetails: ((TonightTitle) -> Unit)?,
    more: (TonightTitle) -> List<TonightPageAction> = { emptyList() },
) {
    val open = state.title
    // The last title stays while the page fades away.
    var last by remember { mutableStateOf(open) }
    if (open != null && last != open) last = open
    val alpha by animateFloatAsState(if (open != null) 1f else 0f, tween(FanartMotion.FADE_MS), label = "tonightPage")
    val title = last ?: return
    val actions = buildList {
        add(TonightPageAction(if (title.started) "Carry on" else "Play") { Premiere.forget(); onPlay(title) })
        if (Premiere.offered(title.type, title.started)) add(
            TonightPageAction("Premiere") {
                Premiere.ask(title.id, title.name) // its page may know it by another id; then the name decides
                onPlay(title)
            },
        )
        add(TonightPageAction("Trailer") { state.trailer = true })
        if (onDetails != null) add(TonightPageAction("Details") { onDetails(title) })
        addAll(more(title))
    }
    SideEffect { state.actions = actions }
    val story by produceState("", title.key) {
        value = ""
        val (type, id) = tonightOpenableId(title.type, title.id)
        MetaDetailsRepository.peekAny(type, id)?.description?.let { value = it }
        if (value.isBlank()) value = try {
            MetaDetailsRepository.fetchHeroSummary(type = type, id = id)?.description.orEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            ""
        }
    }
    if (alpha <= 0f) return
    val ends = FanartTonightRules.ends(title, clock.minuteOfDay, minutesUntilBed) { clockLabel(it) }
    // A page over a screen takes its clicks too.
    Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }.background(FanartInk.Dark).pointerInput(Unit) { detectTapGestures { } }) {
        FanartArt(title.fanartPicture(), Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = 0.62f }.background(FanartInk.Dark))
        val now = actions.getOrNull(state.action)
        FanartTitlePage(
            text = FanartPageText(
                title = title.name,
                facts = FanartTonightRules.facts(title) + listOfNotNull(title.genres.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.uppercase()),
                stars = FanartRules.stars(title.rating?.toString()),
                story = story.ifBlank { state.why },
                ends = ends?.second,
                endsLead = ends?.first.orEmpty(),
            ),
            action = (if (state.asking) now?.sure else null) ?: now?.label.orEmpty(),
            several = actions.size > 1,
            onAction = { state.run() },
            onStep = { state.step(it) },
        )
    }
    if (open != null && state.trailer) {
        Box(Modifier.fillMaxSize().background(FanartInk.Dark)) {
            TonightTrailerFrame(
                title = open, modifier = Modifier.fillMaxSize(), square = true,
                onFinished = { state.trailer = false },
                onReclaimFocus = { focus.requestFocusLogged() },
            )
        }
    }
}
