// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.details.fanart.DetailLine
import com.nuvio.app.features.details.fanart.DetailList
import com.nuvio.app.features.details.fanart.DetailListSize
import com.nuvio.app.features.details.fanart.DetailTabs
import com.nuvio.app.features.home.fanart.FanartCutHost
import com.nuvio.app.features.home.fanart.FanartCutLines
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPalette
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalTime
import kotlin.math.abs

/*
 * fork:fanart-look - Live TV's Fewer channels in the look (Nick, Dec 24 2026; canvas page "Fewer channels"): the questions of
 * IptvTriageScreen.kt as places side by side on a flat page. Left and Right go between them, Up and Down through the choices,
 * OK takes one in or out. At the right how many channels are left, very large, and the playlist as slashes: bright is in, dim
 * is out, pink is the choice in focus. Nothing is saved before OK on Save.
 */

/** A channel offered for the first ten. */
internal data class FewChannel(val uid: Int, val name: String)

/** What a question says and offers, kept as it was while the slash takes it away. */
private class FewShown(val place: FewPlace, val asks: String, val lines: List<DetailLine>, val index: Int, val foot: String, val reading: Boolean)

/** [book] null: the playlist is still being read. [ten] null: the channels to choose from are not known yet. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartFew(
    book: FewBook?,
    total: Int,
    answers: FewAnswers,
    onAnswers: (FewAnswers) -> Unit,
    place: FewPlace,
    onPlace: (FewPlace) -> Unit,
    ten: List<FewChannel>?,
    chosen: List<Int>,
    onChosen: (List<Int>) -> Unit,
    saved: Boolean,
    palette: FanartPalette,
    onDeed: (FewDeed) -> Unit,
    modifier: Modifier = Modifier,
) {
    val covered = LocalScreenCovered.current
    val ink = palette.text
    val countries = remember(book, answers) { book?.options(FewPlace.Countries, answers).orEmpty() }
    val languages = remember(book, answers) { book?.options(FewPlace.Languages, answers).orEmpty() }
    val kinds = remember(book, answers) { book?.options(FewPlace.Kinds, answers).orEmpty() }
    val left = remember(book, answers, place) { book?.left(place, answers) ?: total }
    val deeds = FanartFewRules.deeds(left, saved)
    val options = when (place) {
        FewPlace.Countries -> countries
        FewPlace.Languages -> languages
        FewPlace.Kinds -> kinds
        else -> emptyList()
    }
    val channels = ten.orEmpty()
    val size = if (book == null) 0 else when (place) {
        FewPlace.Ten -> channels.size
        FewPlace.Done -> deeds.size
        else -> options.size
    }

    // The choice in focus is kept by what it is: another answer can change the order and the number of the choices.
    val focusedIds = remember { mutableStateMapOf<FewPlace, String>() }
    fun idAt(i: Int): String? = when (place) {
        FewPlace.Ten -> channels.getOrNull(i)?.uid?.toString()
        FewPlace.Done -> deeds.getOrNull(i)?.name
        else -> options.getOrNull(i)?.id
    }
    val index = focusedIds[place]?.let { id -> (0 until size).firstOrNull { idAt(it) == id } } ?: 0
    val option = options.getOrNull(index)

    fun moveTo(i: Int) { idAt(FanartRules.clamp(i, size))?.let { focusedIds[place] = it } }
    val cuts = remember { FanartCutter() }
    val scope = rememberCoroutineScope()
    fun goTo(to: FewPlace) {
        if (to == place) return
        cuts.start(scope, FanartCutKind.Slash, if (to > place) 1 else -1, quick = true)
        onPlace(to)
    }
    fun go(by: Int) { FewPlace.entries.getOrNull(place.ordinal + by)?.let(::goTo) }
    fun flip(set: Set<String>, id: String) = if (id in set) set - id else set + id
    fun enter() {
        if (book == null) return
        when (place) {
            FewPlace.Countries -> option?.let { onAnswers(answers.copy(regions = flip(answers.regions, it.id))) }
            FewPlace.Languages -> option?.let { onAnswers(answers.copy(languages = flip(book.languages(answers), it.id))) }
            FewPlace.Kinds -> option?.let { onAnswers(answers.copy(kinds = flip(answers.kinds, it.id))) }
            FewPlace.Ten -> channels.getOrNull(index)?.let { onChosen(FanartFewRules.pick(chosen, it.uid)) }
            FewPlace.Done -> deeds.getOrNull(index)?.let(onDeed)
        }
    }
    fun back() { if (place.ordinal > 0) go(-1) else onDeed(FewDeed.Leave) }

    // ---- Keys. ----
    val root = remember { FocusRequester() }
    var pressed by remember { mutableStateOf<Key?>(null) }
    var backDown by remember { mutableStateOf(false) }
    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown && event.type != KeyEventType.KeyUp) return false
        if (covered) return false
        val nav = event.navigationKey()
        val down = event.type == KeyEventType.KeyDown
        val repeat = down && pressed == event.key
        val beganHere = !down && pressed == event.key
        pressed = if (down) event.key else null
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) backDown = true else if (backDown) {
                backDown = false
                back()
            }
            return true
        }
        if (nav == Key.Enter || nav == Key.NumPadEnter) {
            // The OK that opened the page can still be down: only a press that began here counts.
            if (beganHere) enter()
            return true
        }
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        val act: () -> Unit = when (nav) {
            // A held key never changes the place.
            Key.DirectionLeft -> { { if (!repeat) go(-1) } }
            Key.DirectionRight -> { { if (!repeat) go(1) } }
            Key.DirectionUp -> { { if (repeat) moveTo(index - 1) else moveTo(FanartRules.wrap(index - 1, size)) } }
            Key.DirectionDown -> { { if (repeat) moveTo(index + 1) else moveTo(FanartRules.wrap(index + 1, size)) } }
            Key.PageUp -> { { moveTo(index - PAGE_STEP) } }
            Key.PageDown -> { { moveTo(index + PAGE_STEP) } }
            else -> return false
        }
        if (down) act()
        return true
    }
    val keys by rememberUpdatedState<(KeyEvent) -> Boolean> { onKey(it) }
    LaunchedEffect(covered) {
        pressed = null
        backDown = false
        if (covered) return@LaunchedEffect
        repeat(20) {
            if (root.requestFocusLogged()) return@LaunchedEffect
            delay(40)
        }
    }

    // ---- What stands on the page. ----
    val lines = remember(place, options, channels, chosen, deeds) {
        when (place) {
            FewPlace.Ten -> channels.map { c ->
                val at = chosen.indexOf(c.uid)
                DetailLine(
                    c.uid.toString(), c.name, if (at >= 0) "a favourite" else if (chosen.size < FanartFewRules.TEN) "not a favourite" else "ten is the most",
                    number = if (at >= 0) "${at + 1}" else null, faint = at < 0,
                )
            }
            FewPlace.Done -> deeds.map { DetailLine(it.name, it.label, FanartFewRules.deedFact(it)) }
            else -> options.map { DetailLine(it.id, it.name, if (it.on) "kept" else "left out", number = if (it.on) "/" else null, faint = !it.on) }
        }
    }
    val field = remember(place, countries, languages, kinds, option?.id, chosen, book == null) {
        when {
            book == null -> List(FanartFewRules.FIELD) { FewSlash.In }
            place == FewPlace.Ten -> List(maxOf(FanartFewRules.TEN, chosen.size)) { if (it < chosen.size) FewSlash.In else FewSlash.Out }
            else -> FanartFewRules.field(listOf(countries, languages, kinds).take(place.ordinal + 1), option?.id)
        }
    }
    val number = if (place == FewPlace.Ten) chosen.size else left
    val foot = when {
        book == null -> ""
        place == FewPlace.Ten -> if (ten == null) "" else if (channels.isEmpty()) "No channel is left to choose from." else "What you watch most comes first."
        place == FewPlace.Done -> "Search still finds every channel, and your favourites always stay."
        option != null -> FanartFewRules.foot(option)
        place == FewPlace.Languages -> "No country is chosen."
        place == FewPlace.Kinds -> "No channel is left after the questions before this one."
        else -> "This playlist has no channels."
    }

    var wheel by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(palette.page)
            .keyLayer("FanartFew", active = !covered) { root.requestFocusLogged() }
            .focusGroup()
            .focusRequester(root)
            .onPreviewKeyEvent { keys(it) }
            .onKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
            .focusable()
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { root.requestFocusLogged() }
            .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Main) { event ->
                val change = event.changes.firstOrNull()?.scrollDelta ?: return@onPointerEvent
                wheel += change.y + change.x
                if (abs(wheel) < 1f) return@onPointerEvent
                val by = if (wheel > 0) 1 else -1
                wheel = 0f
                moveTo(index + by)
            },
    ) {
        val unit = with(LocalDensity.current) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(LocalDensity.current) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                DetailTabs(FewPlace.entries.map { it.label }, place.ordinal, ink, false, onTab = { goTo(FewPlace.entries[it]) })
                val said = FewShown(place, if (place == FewPlace.Done) FanartFewRules.sentence(countries, languages, kinds) else place.ask, lines, index, foot, book == null)
                FanartCutHost(said, key = place to said.reading, cutter = cuts, modifier = Modifier.fillMaxSize()) { now ->
                    if (now.reading) FewWait(ink, Modifier.offset(140.dp, 158.dp)) else {
                    FanartText(
                        now.asks,
                        42, FontWeight.Light, ink, Modifier.offset(140.dp, 158.dp).width(900.dp), maxLines = 4, lineHeight = 1.35f,
                    )
                    DetailList(
                        now.lines, now.index, now.place.name, ink, false,
                        onLine = { i -> if (now.place == place) { if (i == index) enter() else moveTo(i) } }, onLineSecondary = { if (now.place == place) moveTo(it) },
                        Modifier.fillMaxSize(), if (now.place == FewPlace.Done) DoneSize else ListSize,
                        numberInk = if (now.place == FewPlace.Ten) ink else FanartInk.Accent, numberWeight = FontWeight.SemiBold,
                    )
                    }
                    FanartText(now.foot, 36, FontWeight.Light, ink, Modifier.offset(60.dp, height - 104.dp).width(1800.dp))
                }

                // How many are left: it runs to the new number, and keeps one size on a page.
                val shown by animateIntAsState(number, tween(NUMBER_MS, easing = FanartMotion.Ease), label = "fewNumber")
                Box(Modifier.offset(1000.dp, 156.dp).size(860.dp, 410.dp), contentAlignment = Alignment.BottomEnd) {
                    FanartText(
                        FanartFewRules.count(shown), if (place == FewPlace.Ten) 400 else FanartFewRules.numberSize(total), FontWeight.ExtraLight, ink, lineHeight = 0.95f,
                    )
                }
                Box(Modifier.offset(1000.dp, 588.dp).width(860.dp), contentAlignment = Alignment.TopEnd) {
                    FanartText(
                        if (place != FewPlace.Ten) "of ${FanartFewRules.channels(total)}" else if (chosen.size > FanartFewRules.TEN) "favourites" else "of 10 favourites",
                        38, FontWeight.Light, ink,
                    )
                }
                FewField(field, if (place == FewPlace.Ten) field.size else FanartFewRules.COLUMNS, ink, Modifier.offset(1120.dp, 676.dp).size(740.dp, 224.dp))

                val clock by produceState(LocalTime.now()) {
                    while (true) {
                        delay(5_000)
                        value = LocalTime.now()
                    }
                }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) {
                    FanartClock(clock.hour * 60 + clock.minute, ink)
                }
                FanartCutLines(cuts)
            }
        }
    }
}

private val ListSize = DetailListSize(y = 440, above = 2, below = 5, heavy = 78, width = 760)
/** Under the sentence. */
private val DoneSize = DetailListSize(y = 600, above = 2, below = 2, heavy = 78, width = 560)
private const val PAGE_STEP = 6
private const val NUMBER_MS = 500

/** The playlist is being read: one word and three slashes, the look's sign that something is on its way. */
@Composable
private fun FewWait(ink: Color, modifier: Modifier) {
    val step by produceState(0) {
        while (true) {
            delay(420)
            value = (value + 1) % 4
        }
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        FanartText("Reading the playlist", 42, FontWeight.Light, ink)
        for (i in 0 until 3) {
            val on by animateFloatAsState(if (i < step) 1f else 0.25f, tween(300), label = "fewWait")
            FanartText("/", 42, FontWeight.SemiBold, FanartInk.Accent, Modifier.graphicsLayer { alpha = on })
        }
    }
}

/** The slashes, [columns] in a line; one that changes goes over from what it was. */
@Composable
private fun FewField(slashes: List<FewSlash>, columns: Int, ink: Color, modifier: Modifier) {
    var from by remember { mutableStateOf(slashes) }
    var to by remember { mutableStateOf(slashes) }
    val far = remember { Animatable(1f) }
    LaunchedEffect(slashes) {
        if (slashes == to) return@LaunchedEffect
        far.snapTo(0f)
        from = to
        to = slashes
        far.animateTo(1f, tween(FanartMotion.FADE_MS, easing = LinearEasing))
    }
    fun colour(of: FewSlash) = when (of) {
        FewSlash.Out -> ink.copy(alpha = 0.18f)
        FewSlash.In -> ink
        FewSlash.HereOut -> FanartInk.Accent.copy(alpha = 0.55f)
        FewSlash.HereIn -> FanartInk.Accent
    }
    Canvas(modifier) {
        val few = columns <= MANY
        val high = (if (few) 150 else 44).dp.toPx()
        val pitch = high + 14.dp.toPx()
        val thick = (if (few) 12 else 5).dp.toPx()
        val lean = high * 113f / 1080f
        val step = (size.width - lean - thick) / (columns - 1).coerceAtLeast(1)
        // Another place has another number of slashes: those are simply there.
        val before = if (from.size == to.size) from else to
        to.forEachIndexed { i, now ->
            val x = thick / 2f + (i % columns) * step
            val y = (i / columns) * pitch
            drawLine(lerp(colour(before[i]), colour(now), far.value), Offset(x + lean, y), Offset(x, y + high), strokeWidth = thick)
        }
    }
}

/** Up to this many in a line are large. */
private const val MANY = 30

/**
 * Fewer channels for [playlist]. Opens on the saved answers when there are some; Save and Show every channel write them,
 * anything else leaves them as they are. [onClose] goes back to Live TV.
 */
@Composable
internal fun FanartFewScreen(
    playlist: IptvPlaylist,
    content: IptvPlaylistContent,
    categoryRegions: Map<String, String>,
    settings: IptvSettings,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
) {
    remember { FanartSettingsRepository.ensureLoaded() }
    val look by FanartSettingsRepository.state.collectAsStateWithLifecycle()
    // No reminder over the questions; one that comes up waits until they close.
    DisposableEffect(Unit) {
        val release = IptvReminderEngine.hold()
        onDispose { release() }
    }
    val before = settings.triage[playlist.id]
    var place by remember { mutableStateOf(FewPlace.Countries) }
    var answers by remember {
        mutableStateOf(
            FewAnswers(
                before?.regions.orEmpty(), before?.languages?.takeIf { it.isNotEmpty() },
                before?.kinds ?: IptvChannelKind.DEFAULT_ON.mapTo(HashSet()) { it.name },
            ),
        )
    }
    // Null until something is changed there: then what is a favourite already stands.
    var picked by remember { mutableStateOf<List<Int>?>(null) }

    val book by produceState<FewBook?>(null, content, categoryRegions) { value = withContext(Dispatchers.Default) { FewBook.of(content, categoryRegions) } }
    fun refs(channel: IptvMergedChannel) = channel.sources.map { IptvRepository.channelRef(playlist.id, it.key) }

    // Folding thousands of channels takes a moment, so only for the favourites, and not while the questions are answered.
    val wanted = answers.takeIf { place == FewPlace.Ten || picked != null && place == FewPlace.Done }
    val offered by produceState<Pair<FewAnswers, List<IptvMergedChannel>>?>(null, book, wanted) {
        val now = wanted ?: return@produceState
        val read = book ?: return@produceState
        if (value?.first == now) return@produceState
        value = now to withContext(Dispatchers.Default) {
            val kept = IptvTriageRules.keptCategories(content, read.triage(now), categoryRegions)
            if (read.left(FewPlace.Done, now) == 0) emptyList() else IptvTriageRules.firstTenCandidates(
                channels = IptvChannelMerge.merge(content.channels.filter { kept.keeps(it) }) { categoryRegions[it.categoryId] },
                refOf = { IptvRepository.channelRef(playlist.id, it.key) },
                plays = settings.plays.map { it.ref },
                favourites = settings.favourites,
            )
        }
    }
    val candidates = offered?.takeIf { it.first == answers }?.second
    val starred = remember(candidates, settings.favourites) {
        candidates.orEmpty().filter { c -> refs(c).any { it in settings.favourites } }
            .sortedBy { c -> refs(c).minOf { ref -> settings.favourites.indexOf(ref).let { if (it < 0) Int.MAX_VALUE else it } } }.map { it.primary.uid }
    }
    // What the last answers left out cannot be chosen any more.
    val chosen = remember(picked, starred, candidates) {
        val there = candidates.orEmpty().mapTo(HashSet()) { it.primary.uid }
        picked?.filter { it in there } ?: starred
    }

    fun save() {
        val read = book ?: return
        val channels = candidates
        if (picked != null && channels == null) return
        IptvRepository.setTriage(playlist.id, read.triage(answers))
        if (picked != null) {
            val byUid = channels.orEmpty().associateBy { it.primary.uid }
            (starred - chosen.toSet()).forEach { uid -> byUid[uid]?.let { IptvRepository.toggleFavourite(playlist.id, it) } }
            // In the order they were chosen: that is the order of the favourites.
            (chosen - starred.toSet()).forEach { uid -> byUid[uid]?.let { IptvRepository.toggleFavourite(playlist.id, it) } }
        }
        onClose()
    }

    FanartFew(
        book = book,
        total = content.channels.size,
        answers = answers,
        onAnswers = { answers = it },
        place = place,
        onPlace = { place = it },
        ten = remember(candidates) { candidates?.map { FewChannel(it.primary.uid, FanartTvRules.cleanName(it.primary.name, it.primary.num)) } },
        chosen = chosen,
        onChosen = { picked = it },
        saved = before != null,
        palette = if (look.light) FanartPalette.Day else FanartPalette.Oled,
        onDeed = { deed ->
            when (deed) {
                FewDeed.Save -> save()
                FewDeed.All -> {
                    IptvRepository.setTriage(playlist.id, null)
                    onClose()
                }
                FewDeed.Leave -> onClose()
            }
        },
        modifier = modifier,
    )
}
