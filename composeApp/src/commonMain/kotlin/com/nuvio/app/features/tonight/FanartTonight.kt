package com.nuvio.app.features.tonight

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.discover.DiscoverRecommendationsRepository
import com.nuvio.app.features.home.fanart.FanartEnds
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.FanartWordLine
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.iptv.FanartTvLine
import com.nuvio.app.features.iptv.FanartTvList
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toLibraryItem
import com.nuvio.app.features.remote.RemoteTonightAction
import com.nuvio.app.features.remote.RemoteTonightScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

/*
 * fork:fanart-look - What to watch in the fan-art look: tonight's three titles, and the seven other ways to choose. The rules
 * and what each key does are the modes' own (TonightDeal.kt, TonightKnockout.kt and so on); only what is seen is new.
 * Where there is something to choose between, the screen itself is cut by a slash and each side is a picture.
 */

/** The line of the other ways, under the pictures. */
private const val FOOT_H = 150
private val FootArea = listOf(ShelfToneArea(0.02f, 0.5f, 0.7f, 0.95f, 0f), ShelfToneRules.CLOCK)
/** Tonight's three: the words of a panel in focus, over the part of its picture that is under them, and what else stands on it. */
private fun panelAreas(i: Int, count: Int, middle: Float): List<ShelfToneArea> {
    val (from, to) = FanartTonightRules.under(i, count, middle)
    return listOfNotNull(
        // A title seldom goes as far as it may.
        ShelfToneArea(from, 0.55f, from + (to - from) * 0.75f, 0.93f, 0f),
        ShelfToneArea(from, 0.05f, from + 0.19f, 0.21f, 0f).takeIf { i == 0 }, // where we are, and bedtime
        ShelfToneArea((to + 0.06f).coerceAtMost(0.88f), 0.04f, 1f, 0.15f, 0f).takeIf { i == count - 1 }, // the clock
    )
}
/** A white patch as small as one letter counts: a title was lost in one (Nick, Dec 25). */
private const val BRIGHT_PARTS = 0.95f
private val ListArea = listOf(ShelfToneArea(0.06f, 0.12f, 0.97f, 0.97f, 0f), ShelfToneRules.CLOCK)
private val LeftHalf = listOf(ShelfToneArea(0.2f, 0.35f, 0.8f, 0.85f, 0f))

private enum class HomeRow { Bed, Cards, Ways }

private const val PANEL_BACK = 0.34f
private const val PHONE_ROWS = 30

// ---- Tonight's three. --------------------------------------------------------------------------

@Composable
internal fun FanartTonightHome(
    clock: TonightClock,
    settings: TonightSettings,
    bedtimeFilters: Boolean,
    minutesUntilBed: Int,
    dealt: List<TonightCard>,
    answers: List<String>,
    loading: Boolean,
    reshuffleLeft: Boolean,
    modes: List<Pair<TonightMode, String>>,
    onOpenMode: (TonightMode) -> Unit,
    onReshuffle: () -> Unit,
    onPlay: (TonightTitle) -> Unit,
    onDetails: (TonightTitle) -> Unit,
    onClose: () -> Unit,
    onByte: (() -> Unit)? = null,
    /** fork:read-the-room - null while it is off, or was asked to stay away tonight. */
    onRoom: (() -> Unit)? = null,
) {
    val timed = rememberTonightLengths(dealt.map { it.title })
    val hand = dealt.mapIndexed { i, c -> c.copy(title = timed[i]) }
    val key = dealt.map { it.title.key }
    var row by remember { mutableStateOf(HomeRow.Cards) }
    var card by remember(key) { mutableIntStateOf(0) }
    var way by remember { mutableIntStateOf(0) }
    val page = remember { TonightPageState() }
    val focus = rememberScreenFocus(Unit)
    val lit = hand.getOrNull(card)
    // The ways to choose. The cards themselves are Three Cards, so dealing again stands in its place.
    val ways: List<Pair<String, () -> Unit>> = listOfNotNull<Pair<String, () -> Unit>>(
        ("Deal again" to { row = HomeRow.Cards; onReshuffle() }).takeIf { reshuffleLeft },
        onRoom?.let { "Read the Room" to it },
    ) + modes.filter { it.first in FanartTonightRules.FOOT_WAYS }.map { (mode, word) -> word to { onOpenMode(mode) } } + listOfNotNull(onByte?.let { "Byte" to it })
    if (way > ways.lastIndex) way = ways.lastIndex

    fun openWay(i: Int) { ways.getOrNull(i)?.second?.invoke() }

    TonightPlainArt(hand.map { it.title })
    TonightArt(lit?.title, FootArea)
    TonightPane(
        focus,
        Modifier.tonightKeysWithHold(onHoldOk = { if (row == HomeRow.Cards && page.title == null) page.open(lit?.title, lit?.why.orEmpty()) }) { key ->
            if (page.key(key)) return@tonightKeysWithHold true
            when {
                key == TonightKey.Back -> if (row == HomeRow.Cards) onClose() else row = HomeRow.Cards
                row == HomeRow.Bed -> when (key) {
                    TonightKey.Left -> TonightSettingsRepository.nudgeBedtime(-1)
                    TonightKey.Right -> TonightSettingsRepository.nudgeBedtime(1)
                    TonightKey.Down, TonightKey.Ok -> row = HomeRow.Cards
                    else -> Unit
                }
                row == HomeRow.Cards -> when (key) {
                    TonightKey.Left -> card = FanartRules.wrap(card - 1, hand.size)
                    TonightKey.Right -> card = FanartRules.wrap(card + 1, hand.size)
                    TonightKey.Up -> row = HomeRow.Bed
                    TonightKey.Down -> row = HomeRow.Ways
                    TonightKey.Ok -> lit?.let { onPlay(it.title) }
                    else -> Unit
                }
                else -> when (key) {
                    TonightKey.Left -> way = FanartRules.wrap(way - 1, ways.size)
                    TonightKey.Right -> way = FanartRules.wrap(way + 1, ways.size)
                    TonightKey.Up -> row = HomeRow.Cards
                    TonightKey.Ok -> openWay(way)
                    else -> Unit
                }
            }
            true
        },
    ) {
        val place = rememberFanartPosition(card, key)
        val away by animateFloatAsState(if (row == HomeRow.Cards) 1f else 0.45f, tween(FanartMotion.FADE_MS), label = "tonightAway")
        if (hand.isEmpty()) {
            TonightNote(if (loading) TONIGHT_GATHERING else "Nothing fits tonight yet. Add a few films or series to your library, or move bedtime later.")
        } else {
            val pictures = hand.map { it.title.fanartPicture() }
            val middles = rememberTonightMiddles(pictures)
            val brights = hand.mapIndexed { i, c ->
                val full = rememberTonightBright(pictures[i], remember(i, hand.size, middles[i]) { panelAreas(i, hand.size, middles[i]) }, BRIGHT_PARTS)
                if (i == card) full * (if (row == HomeRow.Cards) 1f else 0.6f) else PANEL_BACK
            }
            TonightPanels(
                pictures, brights, { FanartTonightRules.edges(hand.size, place.value) },
                onPanel = { i -> if (i == card && row == HomeRow.Cards) lit?.let { onPlay(it.title) } else { card = i.coerceIn(hand.indices); row = HomeRow.Cards } },
                modifier = Modifier.height(LocalTonightStage.current.height - FOOT_H.dp), middles = middles,
            )
            hand.forEachIndexed { i, c ->
                Column(
                    Modifier.offset(y = 500.dp).size(FanartTonightRules.WORDS_WIDE.dp, 370.dp).graphicsLayer {
                        translationX = FanartTonightRules.wordsAt(FanartTonightRules.edges(hand.size, place.value)[i], wide = true).dp.toPx()
                        alpha = FanartRules.swap(FanartRules.focus(i, place.value)) * away
                    },
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    val ends = FanartTonightRules.ends(c.title, clock.minuteOfDay, minutesUntilBed) { clockLabel(it) }
                    FanartText(FanartTonightRules.slotWord(c.slot), 44, FontWeight.Light, FanartInk.Light, shadow = true)
                    FanartText(c.title.name, FanartTonightRules.titleSize(c.title.name, 116), FontWeight.Black, FanartInk.Light, shadow = true, maxLines = 2, lineHeight = 1.08f)
                    Row(Modifier.height(52.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                        FanartFacts(FanartTonightRules.facts(c.title), 34, FontWeight.SemiBold, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
                        if (ends != null) {
                            FanartText("/", 34, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                            FanartEnds(ends.first, ends.second, Modifier.alignByBaseline())
                        }
                    }
                    FanartText(FanartTonightRules.why(c.title, c.why), 34, FontWeight.Light, FanartInk.Light, Modifier.height(48.dp), shadow = true)
                }
                // Standing back: what the card is, and its name.
                Column(
                    Modifier.offset(y = 500.dp).size(FanartTonightRules.WORDS_NARROW.dp, 370.dp).graphicsLayer {
                        translationX = FanartTonightRules.wordsAt(FanartTonightRules.edges(hand.size, place.value)[i], wide = false).dp.toPx()
                        alpha = (1f - FanartRules.swap(FanartRules.focus(i, place.value))) * away
                    },
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom),
                ) {
                    FanartText(FanartTonightRules.slotWord(c.slot), 44, FontWeight.Light, FanartInk.Light, shadow = true)
                    FanartText(c.title.name, FanartTonightRules.asideSize(c.title.name), FontWeight.SemiBold, FanartInk.Light, Modifier.height(142.dp), shadow = true, maxLines = 4, lineHeight = 1.25f)
                }
            }
        }
        // Every other way to choose, one line along the foot, on a page of its own: a slash never crosses the words.
        Box(Modifier.offset(y = LocalTonightStage.current.height - FOOT_H.dp).size(1920.dp, FOOT_H.dp).background(FanartInk.Dark))
        val linePlace = rememberFanartPosition(if (row == HomeRow.Ways) way else -10, row == HomeRow.Ways)
        FanartWordLine(
            ways.map { it.first }, linePlace,
            onWord = { i -> if (row == HomeRow.Ways && i == way) openWay(i) else { way = i; row = HomeRow.Ways } },
            modifier = Modifier.offset(y = LocalTonightStage.current.height - FOOT_H.dp).size(1920.dp, FOOT_H.dp).graphicsLayer { alpha = if (row == HomeRow.Ways) 1f else 0.75f },
            thinSize = 35, heavySize = 60,
        )
        val from = answers.filter { it.isNotBlank() && it != "Either" }.joinToString(", ")
        val says = FanartTonightRules.saysBed(minutesUntilBed, changed = row == HomeRow.Bed)
        val corner = listOfNotNull(
            "What to watch", from.takeIf { it.isNotEmpty() },
            "Bed at ${clockLabel(settings.bedMinuteOfDay)}".takeIf { says }, "Showing everything".takeIf { says && !bedtimeFilters },
        )
        val bedAt = if (from.isEmpty()) 1 else 2
        TonightCorner(corner, heavy = if (row == HomeRow.Bed) bedAt else 0, steps = row == HomeRow.Bed, onLine = { i -> if (i >= bedAt) row = HomeRow.Bed })
        TonightTitlePage(page, clock, minutesUntilBed, focus, onPlay, onDetails)
    }
}

// ---- Two sides. --------------------------------------------------------------------------------

/** The slash between two sides: a choice swings it that way and it comes back, over whatever is shown next. */
private class Swing(val share: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>) {
    var turn by mutableIntStateOf(0)
    var to = 0.5f
    fun choose(left: Boolean) {
        to = if (left) 0.8f else 0.2f
        turn++
    }
}

@Composable
private fun rememberSwing(): Swing {
    val swing = remember { Swing(Animatable(0.5f)) }
    LaunchedEffect(swing.turn) {
        if (swing.turn == 0) return@LaunchedEffect
        swing.share.animateTo(swing.to, tween(170, easing = LinearEasing))
        swing.share.animateTo(0.5f, tween(FanartMotion.MOVE_MS + 160, easing = FanartMotion.Ease))
    }
    return swing
}

/** One side's words, in the middle of what is seen of it. */
@Composable
private fun SideWords(left: Boolean, share: () -> Float, y: Int, content: @Composable () -> Unit) {
    Box(
        Modifier.offset(y = y.dp).size(800.dp, 420.dp).graphicsLayer {
            val s = share()
            translationX = ((if (left) 1920f * s / 2f else 1920f * (1f + s) / 2f) - 400f).dp.toPx()
            alpha = (((if (left) s else 1f - s) - 0.24f) / 0.2f).coerceIn(0f, 1f)
        },
        contentAlignment = Alignment.TopCenter,
    ) { content() }
}

@Composable
internal fun FanartQuestions(
    question: TonightQuestion?,
    number: Int,
    answers: List<String>,
    totalCount: Int,
    leftCount: Int,
    loading: Boolean,
    leftArt: TonightTitle?,
    rightArt: TonightTitle?,
    onAnswer: (TonightQuestion, TonightSide) -> Unit,
    onBack: () -> Unit,
) {
    val focus = rememberScreenFocus(Unit)
    val swing = rememberSwing()
    fun answer(side: TonightSide) {
        val q = question ?: return
        if (side != TonightSide.Skip) swing.choose(side == TonightSide.Left)
        onAnswer(q, side)
    }
    TonightArt(leftArt ?: rightArt, FootArea, bright = 0.4f)
    TonightPane(
        focus,
        Modifier.tonightKeys { key ->
            when (key) {
                TonightKey.Left -> answer(TonightSide.Left)
                TonightKey.Right -> answer(TonightSide.Right)
                TonightKey.Down, TonightKey.Ok -> answer(TonightSide.Skip)
                TonightKey.Back -> onBack()
                TonightKey.Up -> Unit
            }
            true
        },
    ) {
        if (question == null) {
            TonightNote(if (loading) TONIGHT_GATHERING else "Nothing fits those answers tonight")
        } else {
            TonightPlainArt(listOfNotNull(leftArt, rightArt))
            val pictures = listOf(leftArt, rightArt).map { it?.fanartPicture() }
            TonightPanels(
                pictures, pictures.map { minOf(0.62f, rememberTonightBright(it, LeftHalf)) }, { FanartTonightRules.split(swing.share.value) },
                onPanel = { answer(if (it == 0) TonightSide.Left else TonightSide.Right) },
            )
            for ((left, a) in listOf(true to question.left, false to question.right)) SideWords(left, { swing.share.value }, 400) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FanartText(if (left) "‹" else "›", 92, FontWeight.ExtraLight, FanartInk.Accent, lineHeight = 1f)
                    FanartText(a.label, if (a.label.length <= 12) 108 else 72, FontWeight.Black, FanartInk.Light, shadow = true, maxLines = 2, lineHeight = 1.1f, align = TextAlign.Center)
                    FanartText(a.detail, 38, FontWeight.Light, FanartInk.Light, shadow = true, maxLines = 2, align = TextAlign.Center)
                }
            }
            // All words stay on one side of the slash.
            FanartText(question.prompt, 68, FontWeight.ExtraLight, FanartInk.Light, Modifier.offset(60.dp, 140.dp).width(860.dp), shadow = true, maxLines = 2)
            FanartText("Either", 52, FontWeight.ExtraLight, FanartInk.Light, Modifier.offset(60.dp, 940.dp).pointerInput(question) { detectTapGestures { answer(TonightSide.Skip) } }, shadow = true)
            FanartText(answers.filter { it != "Either" }.joinToString(", "), 38, FontWeight.Light, FanartInk.Light, Modifier.offset(1060.dp, 952.dp).width(800.dp), shadow = true, align = TextAlign.End)
        }
        TonightCrumbs(
            listOf("What to watch", "Question ${number.coerceAtMost(TONIGHT_QUESTION_COUNT)} of $TONIGHT_QUESTION_COUNT", "$leftCount of $totalCount left"),
            heavy = 1,
        )
    }
}

private const val WINNER_SECONDS = 5

@Composable
internal fun FanartKnockout(
    pool: List<TonightTitle>, taste: TonightTaste, clock: TonightClock, minutesUntilBed: Int, loading: Boolean, onPlay: (TonightTitle) -> Unit, onBack: () -> Unit,
) {
    val entrants = remember(pool.isEmpty()) { tonightKnockoutEntrants(pool, taste, clock.night.hashCode().toLong()) }
    var bracket by remember(entrants) { mutableStateOf(TonightBracket(entrants)) }
    LaunchedEffect(entrants) { TonightLedger.shown(entrants.map { it.key }) }
    val champion = bracket.champion
    var secondsLeft by remember(champion?.key) { mutableIntStateOf(WINNER_SECONDS) }
    // Down plays a 20 s taste of each side, left then right.
    var tasting by remember(bracket.winners.size) { mutableStateOf<Int?>(null) }
    val focus = rememberScreenFocus(Unit)
    val swing = rememberSwing()
    val match = bracket.currentMatch
    LaunchedEffect(champion?.key) {
        val winner = champion ?: return@LaunchedEffect
        while (secondsLeft > 0) {
            delay(1_000)
            secondsLeft -= 1
        }
        onPlay(winner)
    }
    fun taste() {
        if (match == null) return
        tasting = when (tasting) { null -> 0; 0 -> 1; else -> null }
    }
    fun keep(left: Boolean) {
        if (match == null) return
        swing.choose(left)
        bracket = bracket.keep(left)
    }
    val round = when {
        champion != null -> "Tonight’s winner"
        bracket.roundNumber == bracket.roundCount -> "The final"
        else -> "Round ${bracket.roundNumber} of ${bracket.roundCount}"
    }
    MirrorOnPhone(
        RemoteTonightScreen(
            view = RemoteTonightScreen.KNOCKOUT, loading = loading && entrants.size < 2, prompt = round.takeIf { entrants.size >= 2 },
            number = bracket.roundNumber, total = bracket.roundCount, countLeft = entrants.size,
            cards = when {
                champion != null -> listOf(champion.remoteCard("WINNER", "", clock, minutesUntilBed))
                match != null -> listOf(match.first.remoteCard("◀ KEEP", "", clock, minutesUntilBed), match.second.remoteCard("KEEP ▶", "", clock, minutesUntilBed))
                else -> emptyList()
            },
            extra = match?.let { m -> tasting?.let { "Taste ${it + 1} of 2: ${if (it == 0) m.first.name else m.second.name}" } },
            seconds = if (champion != null) secondsLeft else -1, secondsTotal = WINNER_SECONDS,
        ),
    )
    TonightArt(champion ?: match?.first, FootArea)
    TonightPane(
        focus,
        Modifier.tonightKeys { key ->
            when (key) {
                TonightKey.Left -> keep(left = true)
                TonightKey.Right -> keep(left = false)
                TonightKey.Ok -> champion?.let(onPlay)
                TonightKey.Down -> taste()
                TonightKey.Up -> tasting = null
                TonightKey.Back -> when {
                    tasting != null -> tasting = null
                    bracket.winners.isEmpty() -> onBack()
                    else -> bracket = bracket.undo()
                }
            }
            true
        },
    ) {
        when {
            champion != null -> {
                TonightBig(champion, "Tonight’s winner", clock, minutesUntilBed)
                TonightCount(secondsLeft.toString())
                TonightDrain(champion.key, secondsLeft, WINNER_SECONDS, paused = false)
            }
            match == null -> TonightNote(if (loading) TONIGHT_GATHERING else "Not enough titles for a knockout tonight")
            else -> {
                val sides = listOf(match.first, match.second)
                TonightPanels(
                    sides.map { it.fanartPicture() }, sides.map { minOf(0.8f, rememberTonightBright(it.fanartPicture(), LeftHalf)) }, { FanartTonightRules.split(swing.share.value) },
                    onPanel = { keep(it == 0) },
                )
                sides.forEachIndexed { i, t ->
                    SideWords(i == 0, { swing.share.value }, 620) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FanartText(t.name, FanartTonightRules.titleSize(t.name, 92), FontWeight.Black, FanartInk.Light, shadow = true, maxLines = 2, lineHeight = 1.08f, align = TextAlign.Center)
                            FanartFacts(FanartTonightRules.facts(t), 34, FontWeight.SemiBold, FanartInk.Light, Modifier.offset(y = 10.dp), shadow = true)
                        }
                    }
                }
                tasting?.let { side ->
                    val t = sides[side]
                    key(t.key) {
                        TonightTrailerFrame(
                            title = t, modifier = Modifier.offset((if (side == 0) 110 else 1010).dp, 160.dp).size(800.dp, 450.dp), limitMs = 20_000L, square = true,
                            onFinished = { taste() }, onReclaimFocus = { focus.requestFocusLogged() },
                        )
                    }
                }
                // Who is through, in the order they won.
                if (bracket.winners.isNotEmpty()) Row(Modifier.offset(60.dp, 976.dp).width(790.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    FanartText("Through", 32, FontWeight.SemiBold, FanartInk.Light, shadow = true)
                    FanartText("/", 32, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                    FanartText(bracket.winners.map { it.name }.distinct().takeLast(4).joinToString(", "), 32, FontWeight.Light, FanartInk.Light, shadow = true)
                }
            }
        }
        TonightCrumbs(listOfNotNull("What to watch", "Knockout", round.takeIf { match != null }), heavy = 1)
    }
}

// ---- One title. --------------------------------------------------------------------------------

/** One title at the foot of its own picture. */
@Composable
private fun TonightBig(t: TonightTitle, over: String, clock: TonightClock, minutesUntilBed: Int) {
    Column(Modifier.offset(60.dp, 470.dp).size(1500.dp, 420.dp), verticalArrangement = Arrangement.Bottom) {
        val ends = FanartTonightRules.ends(t, clock.minuteOfDay, minutesUntilBed) { clockLabel(it) }
        FanartText(over, 44, FontWeight.ExtraLight, FanartInk.Light, shadow = true)
        FanartText(t.name, FanartTonightRules.titleSize(t.name, 136), FontWeight.Black, FanartInk.Light, shadow = true, maxLines = 2, lineHeight = 1.06f)
        Row(Modifier.height(56.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            FanartFacts(FanartTonightRules.facts(t), 36, FontWeight.SemiBold, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
            if (ends != null) {
                FanartText("/", 36, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                FanartEnds(ends.first, ends.second, Modifier.alignByBaseline())
            }
        }
    }
}

/** The seconds, as large as the screen takes. */
@Composable
private fun TonightCount(text: String) {
    Box(Modifier.offset(1240.dp, 190.dp).size(620.dp, 460.dp), contentAlignment = Alignment.TopEnd) {
        FanartText(text, if (text.length > 2) 190 else 400, FontWeight.Black, FanartInk.Light, shadow = true, lineHeight = 1f)
    }
}

/** The line along the foot, its pink part running out with the seconds. */
@Composable
private fun TonightDrain(of: Any, secondsLeft: Int, total: Int, paused: Boolean) = key(of) {
    val left = remember { Animatable(1f) }
    LaunchedEffect(secondsLeft, paused) {
        if (!paused) left.animateTo((secondsLeft - 1).coerceAtLeast(0) / total.toFloat(), tween(1_000, easing = LinearEasing))
    }
    Box(
        Modifier.offset(60.dp, 1004.dp).size(1800.dp, 18.dp).drawBehind {
            val thin = 6.dp.toPx()
            drawRect(FanartInk.Light, Offset(0f, (size.height - thin) / 2f), Size(size.width, thin), alpha = FanartRules.LINE_REST)
            drawRect(FanartInk.Accent, size = Size(size.width * left.value, size.height))
        },
    )
}

@Composable
internal fun FanartCoinToss(
    pool: List<TonightTitle>, taste: TonightTaste, clock: TonightClock, minutesUntilBed: Int, loading: Boolean,
    onPlay: (TonightTitle) -> Unit, onDetails: (TonightTitle) -> Unit, onBack: () -> Unit,
) {
    val vetoes = remember { mutableStateListOf<TonightVeto>() }
    val seed = (clock.night.hashCode().toLong() shl 8) + vetoes.size
    // Only a veto picks again: the pool grows while it gathers, and the coin must not turn under the viewer.
    val current = remember(pool.isEmpty(), vetoes.size) { tonightToss(pool, taste, vetoes, seed) }
    LaunchedEffect(current?.key) { current?.let { TonightLedger.shown(listOf(it.key)) } }
    var secondsLeft by remember(current?.key) { mutableIntStateOf(TONIGHT_COIN_SECONDS) }
    var paused by remember(current?.key) { mutableStateOf(false) }
    val page = remember { TonightPageState() }
    val focus = rememberScreenFocus(Unit)
    LaunchedEffect(current?.key, paused) {
        val title = current ?: return@LaunchedEffect
        while (!paused && secondsLeft > 0) {
            delay(1_000)
            if (!paused) secondsLeft -= 1
        }
        if (!paused && secondsLeft <= 0) onPlay(title)
    }
    fun veto() {
        val title = current ?: return
        vetoes += TonightVeto(title, tonightVetoTrait(title, pool))
    }
    val lean = tonightLeanLabel(vetoes)
    MirrorOnPhone(
        RemoteTonightScreen(
            view = RemoteTonightScreen.COIN_TOSS, loading = loading && current == null, number = vetoes.size + 1,
            cards = listOfNotNull(current?.remoteCard("NUVIO PICKED THIS", "", clock, minutesUntilBed)),
            answers = vetoes.takeLast(3).map { v -> v.title.name + (v.trait?.let { " · ${it.reason}" } ?: "") },
            extra = lean, seconds = if (current == null) -1 else secondsLeft, secondsTotal = TONIGHT_COIN_SECONDS, paused = paused,
        ),
    )
    TonightArt(current, FootArea)
    TonightPane(
        focus,
        Modifier.tonightKeys { key ->
            if (page.key(key)) return@tonightKeys true
            when (key) {
                TonightKey.Left -> veto()
                TonightKey.Ok -> current?.let(onPlay)
                TonightKey.Up, TonightKey.Right -> paused = !paused
                TonightKey.Down -> { paused = true; page.open(current) }
                TonightKey.Back -> onBack()
            }
            true
        },
    ) {
        if (current == null) {
            TonightNote(if (loading) TONIGHT_GATHERING else "That is everything for tonight")
        } else {
            val over = vetoes.lastOrNull()?.let { v -> v.trait?.let { "Not ${v.title.name}, ${it.reason}. Then" } ?: "Not ${v.title.name}. Then" } ?: "Nuvio picks"
            TonightBig(current, over, clock, minutesUntilBed)
            TonightCount(if (paused) "Held" else secondsLeft.toString())
            TonightDrain(current.key, secondsLeft, TONIGHT_COIN_SECONDS, paused)
            Row(Modifier.offset(60.dp, 922.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                FanartText("‹", 40, FontWeight.Light, FanartInk.Accent, shadow = true)
                FanartText("Not this", 40, FontWeight.ExtraLight, FanartInk.Light, Modifier.pointerInput(current.key) { detectTapGestures { veto() } }, shadow = true)
            }
        }
        TonightCrumbs(listOfNotNull("What to watch", "Coin Toss", lean?.replaceFirstChar { it.uppercase() }), heavy = 1)
        TonightTitlePage(page, clock, minutesUntilBed, focus, onPlay, onDetails)
    }
}

@Composable
internal fun FanartFlick(
    pool: List<TonightTitle>, taste: TonightTaste, clock: TonightClock, minutesUntilBed: Int, loading: Boolean, onPlay: (TonightTitle) -> Unit, onBack: () -> Unit,
) {
    val order = remember(pool.isEmpty()) { tonightFlickOrder(pool, taste, clock.night.hashCode().toLong()) }
    val gone = remember { mutableStateListOf<String>() }
    val channels = order.filter { it.key !in gone }
    var index by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf<String?>(null) }
    val focus = rememberScreenFocus(Unit)
    val at = if (channels.isEmpty()) 0 else index % channels.size
    val current = channels.getOrNull(at)
    LaunchedEffect(current?.key) { current?.let { TonightLedger.shown(listOf(it.key)) } }
    fun next() {
        note = null
        if (channels.isNotEmpty()) index = (at + 1) % channels.size
    }
    fun never() {
        val title = current ?: return
        DiscoverRecommendationsRepository.markNotInterested(title.toMetaPreview())
        TonightPool.forget(title.key)
        TonightLedger.skipped(title.key)
        gone += title.key
        note = "${title.name} will not come up again"
    }
    fun save() {
        val title = current ?: return
        if (TonightOrigin.Library !in title.origins) LibraryRepository.addToAllLibraries(title.toMetaPreview().toLibraryItem(System.currentTimeMillis()))
        next()
        note = "${title.name} saved for later"
    }
    val upNext = (1..4).mapNotNull { i -> if (channels.size > i) channels[(at + i) % channels.size] else null }
    MirrorOnPhone(
        RemoteTonightScreen(
            view = RemoteTonightScreen.FLICK, loading = loading && current == null, number = at + 1, total = channels.size,
            cards = (listOfNotNull(current) + upNext.take(3)).mapIndexed { i, t -> t.remoteCard(if (i == 0) "CH ${at + 1}" else "UP NEXT", "", clock, minutesUntilBed) },
            extra = note ?: current?.flickOriginLine(),
        ),
    )
    TonightArt(current, FootArea, bright = 0.32f)
    TonightPane(
        focus,
        Modifier.tonightKeys { key ->
            when (key) {
                TonightKey.Right, TonightKey.Down -> next()
                TonightKey.Left -> never()
                TonightKey.Up -> save()
                TonightKey.Ok -> current?.let(onPlay)
                TonightKey.Back -> onBack()
            }
            true
        },
    ) {
        if (current == null) {
            TonightNote(if (loading) TONIGHT_GATHERING else "No channels left tonight")
        } else {
            // The trailer, to the screen's right edge. It is a window of its own, so no word can be over it.
            key(current.key) {
                TonightTrailerFrame(
                    title = current, modifier = Modifier.offset(640.dp, 170.dp).size(1280.dp, 720.dp), square = true,
                    onFinished = { played -> if (played) next() else gone += current.key }, onReclaimFocus = { focus.requestFocusLogged() },
                )
            }
            Column(Modifier.offset(60.dp, 190.dp).width(540.dp)) {
                FanartText((at + 1).toString(), 260, FontWeight.Black, FanartInk.Light, Modifier.height(270.dp), shadow = true, lineHeight = 1f)
                Box(Modifier.height(210.dp)) { FanartText(current.name, if (current.name.length <= 16) 68 else 50, FontWeight.Black, FanartInk.Light, shadow = true, maxLines = 3, lineHeight = 1.1f) }
                FanartFacts(FanartTonightRules.facts(current), 30, FontWeight.SemiBold, FanartInk.Light, Modifier.height(50.dp), shadow = true)
                FanartText(current.flickOriginLine().lowercase().replaceFirstChar { it.uppercase() }, 32, FontWeight.Light, FanartInk.Light, shadow = true, maxLines = 2)
            }
            Row(Modifier.offset(60.dp, 934.dp).width(1800.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                @Composable
                fun word(text: String, run: () -> Unit) = FanartText(text, 38, FontWeight.ExtraLight, FanartInk.Light, Modifier.pointerInput(text, current.key) { detectTapGestures { run() } }, shadow = true)
                FanartText("‹", 38, FontWeight.Light, FanartInk.Accent, shadow = true)
                word("Never again") { never() }
                FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                word("Save for later") { save() }
                FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                word("Next") { next() }
                FanartText("›", 38, FontWeight.Light, FanartInk.Accent, shadow = true)
                FanartText(
                    note ?: upNext.take(3).joinToString(", ") { it.name }.let { if (it.isEmpty()) "" else "Up next: $it" }, 34, FontWeight.Light, FanartInk.Light,
                    Modifier.weight(1f), shadow = true, align = TextAlign.End,
                )
            }
        }
        TonightCrumbs(listOf("What to watch", "Channel Flick", "${channels.size} channels"), heavy = 1)
    }
}

// ---- Lists. ------------------------------------------------------------------------------------

@Composable
internal fun FanartEndsBy(
    titles: List<TonightTitle>, taste: TonightTaste, clock: TonightClock, settings: TonightSettings, minutesUntilBed: Int, loading: Boolean,
    onPlay: (TonightTitle) -> Unit, onDetails: (TonightTitle) -> Unit, onBack: () -> Unit,
) {
    val rows = remember(titles, minutesUntilBed) { tonightEndsByRows(titles, taste, minutesUntilBed) }
    var selected by remember { mutableIntStateOf(0) }
    if (selected > rows.lastIndex) selected = rows.lastIndex.coerceAtLeast(0)
    val chosen = rows.getOrNull(selected)
    val page = remember { TonightPageState() }
    val focus = rememberScreenFocus(Unit)
    MirrorOnPhone(
        RemoteTonightScreen(
            view = RemoteTonightScreen.ENDS_BY, loading = loading && rows.isEmpty(),
            cards = rows.take(PHONE_ROWS).map { row ->
                val slot = when {
                    row.title.kind == TonightKind.Show -> "${row.episodesBeforeBed} before bed"
                    row.fits -> row.title.endsAtLabel(clock.minuteOfDay)?.let { "Ends $it" } ?: "Fits"
                    else -> "Past bed"
                }
                row.title.remoteCard(slot, "", clock, minutesUntilBed, flag = row.fits)
            },
            extra = "Bed at ${clockLabel(settings.bedMinuteOfDay)}", selected = if (rows.isEmpty()) 0 else selected + 1,
        ),
    ) { action, n ->
        if (action == RemoteTonightAction.Play && n > 0) {
            rows.getOrNull(n - 1)?.let { selected = n - 1; onPlay(it.title) }
            true
        } else false
    }
    TonightArt(chosen?.title, ListArea)
    TonightPane(
        focus,
        Modifier.wheelSteps { if (page.title == null) selected = FanartRules.clamp(selected + it, rows.size) }
            .tonightKeysWithHold(onHoldOk = { if (page.title == null) page.open(chosen?.title) }) { key ->
                if (page.key(key)) return@tonightKeysWithHold true
                when (key) {
                    TonightKey.Up -> selected = FanartRules.clamp(selected - 1, rows.size)
                    TonightKey.Down -> selected = FanartRules.clamp(selected + 1, rows.size)
                    TonightKey.Left -> TonightSettingsRepository.nudgeBedtime(-1)
                    TonightKey.Right -> TonightSettingsRepository.nudgeBedtime(1)
                    TonightKey.Ok -> chosen?.let { onPlay(it.title) }
                    TonightKey.Back -> onBack()
                }
                true
            },
    ) {
        if (rows.isEmpty()) TonightNote(if (loading) TONIGHT_GATHERING else "Nothing with a known length yet")
        FanartTvList(
            rows.size, rememberFanartPosition(selected, Unit),
            line = { i -> rows[i].let { FanartTvLine(it.title.key, null, it.title.name, FanartTonightRules.aside(it.title), FanartTonightRules.rowEnd(it, clock.minuteOfDay) { m -> clockLabel(m) }, faint = !it.fits) } },
            asideAlways = true,
            onLine = { i -> if (i == selected) rows.getOrNull(i)?.let { onPlay(it.title) } else selected = i },
            onLineSecondary = { i -> selected = i; page.open(rows.getOrNull(i)?.title) },
            modifier = Modifier.fillMaxSize(),
        )
        if (chosen != null) TonightTimeline(chosen, clock, minutesUntilBed)
        TonightCrumbs(listOf("What to watch", "Ends By", "Bed at ${clockLabel(settings.bedMinuteOfDay)}"), heavy = 2, steps = true)
        TonightTitlePage(page, clock, minutesUntilBed, focus, onPlay, onDetails)
    }
}

/** The evening as a line: the hours over it, the title in pink on it, bed as a stroke through it. */
@Composable
internal fun TonightTimeline(row: EndsByRowPlan, clock: TonightClock, minutesUntilBed: Int) {
    val axis = tonightEndsByAxis(clock.minuteOfDay, minutesUntilBed)
    val (start, end) = axis
    val px = 1720f / (end - start)
    fun x(minute: Int) = ((minute - start) * px).coerceIn(0f, 1720f)
    val length by animateFloatAsState(row.shownBlocks.sum() * px, tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease), label = "tonightLength")
    val bed by animateFloatAsState(x(clock.minuteOfDay + minutesUntilBed), tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease), label = "tonightBed")
    Box(Modifier.offset(140.dp, 900.dp).size(1720.dp, 150.dp)) {
        for (hour in start until end step tonightEndsByStep(axis)) {
            val label = hourLabel(hour)
            FanartText(label, 32, FontWeight.Light, FanartInk.Light, Modifier.offset(x(hour).dp), shadow = true)
        }
        Box(
            Modifier.offset(y = 58.dp).size(1720.dp, 44.dp).drawBehind {
                val mid = size.height / 2f
                fun rect(from: Float, wide: Float, tall: Float, color: androidx.compose.ui.graphics.Color, alpha: Float = 1f) {
                    val l = from.coerceIn(0f, 1720f)
                    val w = (from + wide).coerceIn(0f, 1720f) - l
                    if (w > 0f) drawRect(color, Offset(l.dp.toPx(), mid - tall.dp.toPx() / 2f), Size(w.dp.toPx(), tall.dp.toPx()), alpha = alpha)
                }
                rect(0f, 1720f, 6f, FanartInk.Light)
                val from = x(clock.minuteOfDay)
                rect(from, length, 18f, FanartInk.Accent)
                // Where one episode ends and the next begins.
                var at = 0
                row.shownBlocks.dropLast(1).forEach { at += it; if (at * px < length - 4f) rect(from + at * px - 4f, 8f, 18f, FanartInk.Dark) }
                rect(bed - 4f, 8f, 44f, FanartInk.Light)
            },
        )
        Box(Modifier.offset(y = 108.dp).size(200.dp, 40.dp).graphicsLayer { translationX = (bed - 100f).coerceAtMost(1520f).dp.toPx() }, contentAlignment = Alignment.TopCenter) {
            FanartText("Bed", 32, FontWeight.Black, FanartInk.Light, shadow = true, lineHeight = 1f)
        }
    }
}

@Composable
internal fun FanartPile(
    titles: List<TonightTitle>, clock: TonightClock, minutesUntilBed: Int, loading: Boolean, onPlay: (TonightTitle) -> Unit, onDetails: (TonightTitle) -> Unit, onBack: () -> Unit,
) {
    val letGo = remember { mutableStateListOf<String>() }
    val now = remember { System.currentTimeMillis() }
    val pile = remember(titles, letGo.size) { tonightPile(titles, now).filter { it.title.key !in letGo } }
    var selected by remember { mutableIntStateOf(0) }
    if (selected > pile.lastIndex) selected = pile.lastIndex.coerceAtLeast(0)
    val current = pile.getOrNull(selected)
    val page = remember { TonightPageState() }
    val focus = rememberScreenFocus(Unit)
    fun letItGo(title: TonightTitle) {
        DiscoverRecommendationsRepository.markNotInterested(title.toMetaPreview())
        TonightPool.forget(title.key)
        letGo += title.key
    }
    MirrorOnPhone(
        RemoteTonightScreen(
            view = RemoteTonightScreen.PILE, loading = loading && pile.isEmpty(), total = pile.size,
            cards = pile.take(PHONE_ROWS).map { it.title.remoteCard(pileAgeLabel(it.waitedDays), "", clock, minutesUntilBed) },
            selected = if (pile.isEmpty()) 0 else selected + 1, paused = page.asking,
        ),
    ) { action, n ->
        when {
            action == RemoteTonightAction.Play && n > 0 -> true.also { pile.getOrNull(n - 1)?.let { selected = n - 1; onPlay(it.title) } }
            action == RemoteTonightAction.LetGo -> true.also { pile.getOrNull((if (n > 0) n else selected + 1) - 1)?.let { letItGo(it.title) } }
            else -> false
        }
    }
    TonightArt(current?.title, ListArea)
    TonightPane(
        focus,
        Modifier.wheelSteps { if (page.title == null) selected = FanartRules.clamp(selected + it, pile.size) }
            .tonightKeysWithHold(onHoldOk = { if (page.title == null) page.open(current?.title) }) { key ->
                if (page.key(key)) return@tonightKeysWithHold true
                when (key) {
                    TonightKey.Up -> selected = FanartRules.clamp(selected - 1, pile.size)
                    TonightKey.Down -> selected = FanartRules.clamp(selected + 1, pile.size)
                    // A screenful at a time: a pile is long.
                    TonightKey.Left -> selected = FanartRules.clamp(selected - 7, pile.size)
                    TonightKey.Right -> selected = FanartRules.clamp(selected + 7, pile.size)
                    TonightKey.Ok -> current?.let { onPlay(it.title) }
                    TonightKey.Back -> onBack()
                }
                true
            },
    ) {
        if (pile.isEmpty()) TonightNote(if (loading) TONIGHT_GATHERING else "Nothing is waiting: you have started everything you kept")
        FanartTvList(
            pile.size, rememberFanartPosition(selected, Unit),
            line = { i -> pile[i].let { FanartTvLine(it.title.key, null, it.title.name, pileAgeLabel(it.waitedDays).replaceFirstChar { c -> c.uppercase() }, it.title.minutesTonight()?.let(::lengthLabel) ?: "") } },
            asideAlways = true,
            onLine = { i -> if (i == selected) pile.getOrNull(i)?.let { onPlay(it.title) } else selected = i },
            onLineSecondary = { i -> selected = i; page.open(pile.getOrNull(i)?.title) },
            modifier = Modifier.fillMaxSize(),
        )
        if (current != null) Row(Modifier.offset(140.dp, 960.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            FanartFacts(FanartTonightRules.facts(current.title) + current.title.genres.take(2), 36, FontWeight.SemiBold, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
            FanartTonightRules.ends(current.title, clock.minuteOfDay, minutesUntilBed) { clockLabel(it) }?.let {
                FanartText("/", 36, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                FanartEnds(it.first, it.second, Modifier.alignByBaseline())
            }
        }
        TonightCrumbs(listOf("What to watch", "The Pile", "${pile.size} waiting"), heavy = 1)
        TonightTitlePage(page, clock, minutesUntilBed, focus, onPlay, onDetails) { t ->
            listOf(TonightPageAction("Let it go", sure = "Let it go for good?") { letItGo(t); page.close() })
        }
    }
}

// ---- The Map. ----------------------------------------------------------------------------------

@Composable
internal fun FanartMap(
    pool: List<TonightTitle>, clock: TonightClock, settings: TonightSettings, minutesUntilBed: Int, loading: Boolean,
    onPlay: (TonightTitle) -> Unit, onDetails: (TonightTitle) -> Unit, onBack: () -> Unit,
) {
    remember { TonightMapAi.ensureLoaded() }
    val tones by TonightMapAi.tones.collectAsStateWithLifecycle()
    // Laid out from the pool as first shown: titles must not move about while it grows.
    val spots = remember(pool.isEmpty(), tones) { tonightMapSpots(pool, tones) }
    var here by remember { mutableStateOf<String?>(null) }
    val places = remember(spots) { FanartTonightRules.places(spots) }
    val start = remember(spots) { tonightLensStart(spots).let { (x, y) -> spots.nearest(x, y).firstOrNull() }?.title?.key }
    val place = places.firstOrNull { it.spot.title.key == here } ?: places.firstOrNull { it.spot.title.key == start }
    val spot = place?.spot
    val page = remember { TonightPageState() }
    val focus = rememberScreenFocus(Unit)
    LaunchedEffect(pool, settings.mapAiEnabled) { TonightMapAi.fill(pool, clock.isoDate) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { TonightMapAi.stop() } }
    fun go(dx: Int, dy: Int) {
        val from = place ?: return
        here = (FanartTonightRules.step(places, from, dx, dy) ?: from).spot.title.key
    }
    val near = remember(spots, spot) { spot?.let { s -> spots.nearest(s.x, s.y).drop(1).take(2) }.orEmpty() }
    MirrorOnPhone(
        RemoteTonightScreen(
            view = RemoteTonightScreen.MAP, loading = loading && spots.isEmpty(), total = spots.size,
            cards = (listOfNotNull(spot) + near).mapIndexed { i, s -> s.title.remoteCard(if (i == 0) "UNDER THE LENS" else "NEARBY", s.readingLabel(), clock, minutesUntilBed) },
            extra = spot?.readingLabel(), number = ((spot?.x ?: 0.5f) * 100).toInt(), countLeft = ((spot?.y ?: 0.5f) * 100).toInt(),
        ),
    )
    TonightArt(spot?.title, ListArea, bright = 0.42f)
    TonightPane(
        focus,
        Modifier.tonightKeysWithHold(onHoldOk = { if (page.title == null) page.open(spot?.title, spot?.readingLabel().orEmpty()) }) { key ->
            if (page.key(key)) return@tonightKeysWithHold true
            when (key) {
                TonightKey.Left -> go(-1, 0)
                TonightKey.Right -> go(1, 0)
                TonightKey.Up -> go(0, -1)
                TonightKey.Down -> go(0, 1)
                TonightKey.Ok -> spot?.let { onPlay(it.title) }
                TonightKey.Back -> onBack()
            }
            true
        },
    ) {
        if (place == null || spot == null) {
            TonightNote(if (loading) TONIGHT_GATHERING else "Nothing to put on the map tonight")
        } else {
            val glide = tween<Float>(FanartMotion.MOVE_MS + 120, easing = FanartMotion.Ease)
            val camX = animateFloatAsState(place.x, glide, label = "tonightMapX")
            val camY = animateFloatAsState(place.y, glide, label = "tonightMapY")
            val readX = animateFloatAsState(spot.x, glide, label = "tonightMapLight")
            val readY = animateFloatAsState(spot.y, glide, label = "tonightMapNew")
            for (p in places) {
                if (abs(p.x - place.x) > 2000f || abs(p.y - place.y) > 900f) continue
                key(p.spot.title.key) {
                    val name = p.spot.title.name
                    val shown by animateFloatAsState(if (p === place) 0f else 1f, tween(FanartMotion.FADE_MS), label = "tonightMapName")
                    Box(
                        Modifier
                            .size(FanartTonightRules.CELL_W.dp, 60.dp)
                            .graphicsLayer {
                                val (x, y) = FanartTonightRules.parted(p.x - camX.value, p.y - camY.value)
                                val at = 540f + y
                                translationX = (960f + x - FanartTonightRules.CELL_W / 2f).dp.toPx()
                                translationY = (at - 30f).dp.toPx()
                                // Names go before they reach the line at the top and the scales at the foot.
                                alpha = shown * minOf((at - 130f) / 60f, (900f - at) / 60f).coerceIn(0f, 1f)
                            }
                            .pointerInput(p.spot.title.key) { detectTapGestures { here = p.spot.title.key } },
                        contentAlignment = Alignment.Center,
                    ) {
                        FanartText(
                            if (name.length > FanartTonightRules.NAME_MAX) name.take(FanartTonightRules.NAME_MAX - 1).trimEnd() + "…" else name,
                            36, FontWeight.ExtraLight, FanartInk.Light, shadow = true,
                        )
                    }
                }
            }
            // The title under us keeps the middle of the screen.
            Column(
                Modifier.offset(380.dp, 400.dp).size(1160.dp, 290.dp).pointerInput(spot.title.key) { detectTapGestures { onPlay(spot.title) } },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                FanartText(spot.title.name, FanartTonightRules.titleSize(spot.title.name, 116), FontWeight.Black, FanartInk.Light, shadow = true, maxLines = 2, lineHeight = 1.06f, align = TextAlign.Center)
                FanartFacts(FanartTonightRules.facts(spot.title), 36, FontWeight.SemiBold, FanartInk.Light, Modifier.offset(y = 12.dp), shadow = true)
            }
            MapScale("Light", "Heavy", { readX.value }, Modifier.offset(140.dp, 950.dp))
            MapScale("New to you", "Familiar", { readY.value }, Modifier.offset(1020.dp, 950.dp))
        }
        TonightCrumbs(listOfNotNull("What to watch", "The Map", spot?.readingLabel()), heavy = 1)
        TonightTitlePage(page, clock, minutesUntilBed, focus, onPlay, onDetails)
    }
}

private fun abs(v: Float) = kotlin.math.abs(v)

/** One way across the map: its two ends as words, and where we are on the line between them. */
@Composable
private fun MapScale(low: String, high: String, at: () -> Float, modifier: Modifier) {
    Box(modifier.size(760.dp, 90.dp)) {
        FanartText(low, 34, FontWeight.Light, FanartInk.Light, shadow = true)
        FanartText(high, 34, FontWeight.Light, FanartInk.Light, Modifier.align(Alignment.TopEnd), shadow = true)
        Box(
            Modifier.offset(y = 58.dp).size(760.dp, 18.dp).drawBehind {
                val thin = 6.dp.toPx()
                drawRect(FanartInk.Light, Offset(0f, (size.height - thin) / 2f), Size(size.width, thin))
                val w = 40.dp.toPx()
                drawRect(FanartInk.Accent, Offset((size.width - w) * at().coerceIn(0f, 1f), 0f), Size(w, size.height))
            },
        )
    }
}
