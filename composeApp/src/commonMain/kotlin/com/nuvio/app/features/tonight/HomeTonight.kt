package com.nuvio.app.features.tonight

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.HomeStyle
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.home.shelves.ShelfClock

// fork:home-style tonight - What to watch in the home screen's look (mockup "Nuvio home-style screens", board
// "What to watch", Dec 17 2026). Shown when the Shelf home is on: Tonight opens straight on tonight's three cards,
// with every way of choosing as a capital tab above them. The other modes open from the tabs in their own screens.

/** The words and order of the home-style What to watch screen. */
internal object HomeTonightRules {
    /** The tabs: Three Cards first (it is the screen itself), then the other modes in the launcher's order. */
    fun tabOrder(modes: List<TonightMode>): List<TonightMode> =
        listOf(TonightMode.ThreeCards).filter { it in modes } + modes.filter { it != TonightMode.ThreeCards }

    /**
     * A card's facts in capitals: the slot, then for a film its length (or time left), when it ends and the minutes it
     * leaves before bed; for a show the next episode, the episode length and how many fit before bed.
     */
    fun facts(
        slot: String,
        title: TonightTitle,
        nowMinute: Int,
        minutesUntilBed: Int,
        clock: (Int) -> String,
    ): String {
        val parts = mutableListOf(slot)
        when (title.kind) {
            TonightKind.Film -> {
                val minutes = title.minutesTonight()
                if (minutes != null) {
                    parts += lengthLabel(minutes) + if (title.resumeMinutesLeft != null) " left" else ""
                    parts += "ends ${clock(nowMinute + minutes)}"
                    val spare = minutesUntilBed - minutes
                    if (minutesUntilBed > 0) {
                        parts += if (spare >= 0) "$spare min to spare" else "${-spare} min past bed"
                    }
                } else {
                    title.year?.let { parts += it.toString() }
                }
            }
            TonightKind.Show -> {
                parts += title.nextEpisodeLabel?.let { "next $it" } ?: "series"
                title.runtimeMinutes?.let { minutes ->
                    parts += "$minutes min eps"
                    if (minutesUntilBed > 0) parts += "${tonightEpisodesBeforeBed(minutes, minutesUntilBed)} before bed"
                }
            }
        }
        return parts.joinToString(" · ").uppercase()
    }

    /** The line under the title: bedtime, then the answers given (Three Questions) or where the cards came from. */
    fun subline(bed: String, filtering: Boolean, answers: List<String>): String {
        val bedPart = if (filtering) "BED AT $bed" else "BED AT $bed · NOT FILTERING"
        val from = answers.filter { it.isNotBlank() && it != "Either" }.takeIf { it.isNotEmpty() }
            ?.joinToString(" · ")
            ?: "from everything that fits"
        return "$bedPart · ${from.uppercase()}"
    }
}

private enum class HomeTonightArea { Bed, Tabs, Cards, Controls }

@Composable
private fun TonightCaps(text: String, color: Color, size: TextUnit, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        fontSize = size,
        letterSpacing = HomeStyle.CapsSpacing,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** A white line under a lit tab or button. */
private fun Modifier.underline(on: Boolean): Modifier = drawBehind {
    if (!on) return@drawBehind
    val line = 2.dp.toPx()
    drawRect(Color.White, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
}

@Composable
internal fun HomeTonightScreen(
    clock: TonightClock,
    settings: TonightSettings,
    bedtimeFilters: Boolean,
    minutesUntilBed: Int,
    hand: List<TonightCard>,
    answers: List<String>,
    loading: Boolean,
    reshuffleLeft: Boolean,
    modes: List<Pair<TonightMode, String>>,
    onOpenMode: (TonightMode) -> Unit,
    onReshuffle: () -> Unit,
    onPlay: (TonightCard) -> Unit,
    onDetails: (TonightCard) -> Unit,
    onClose: () -> Unit,
) {
    val tabs = remember(modes) {
        val names = modes.toMap()
        HomeTonightRules.tabOrder(modes.map { it.first }).map { it to (names[it] ?: it.name) }
    }
    var area by remember { mutableStateOf(HomeTonightArea.Cards) }
    var card by remember(hand) { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var control by remember { mutableIntStateOf(0) }
    var trailerOf by remember(hand) { mutableStateOf<TonightCard?>(null) }
    val focus = rememberScreenFocus(Unit)
    val lit = hand.getOrNull(card)

    fun openTab(index: Int) {
        val mode = tabs.getOrNull(index)?.first ?: return
        if (mode == TonightMode.ThreeCards) area = HomeTonightArea.Cards else onOpenMode(mode)
    }

    fun runControl(index: Int) {
        when (index) {
            0 -> lit?.let(onDetails)
            1 -> if (reshuffleLeft) onReshuffle()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(HomeTonightBackground),
    ) {
        // Everything above and below the cards has a fixed height, so the cards take what is left and nothing moves.
        val artHeight = (maxHeight - HomeTonightFixedHeight).coerceIn(160.dp, 340.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                // Focus router fallback (KeyLayers): an arrow or OK that went to no one puts focus back here.
                .keyLayer("Tonight") { focus.requestFocusLogged() }
                .focusRequester(focus)
                .focusable()
                .tonightKeysWithHold(
                    onHoldOk = { if (area == HomeTonightArea.Cards) trailerOf = hand.getOrNull(card) },
                ) { key ->
                    val showing = trailerOf
                    if (showing != null) {
                        when (key) {
                            TonightKey.Ok -> onPlay(showing)
                            TonightKey.Back -> trailerOf = null
                            else -> Unit
                        }
                        return@tonightKeysWithHold true
                    }
                    if (key == TonightKey.Back) {
                        onClose()
                        return@tonightKeysWithHold true
                    }
                    when (area) {
                        HomeTonightArea.Bed -> when (key) {
                            TonightKey.Left -> TonightSettingsRepository.nudgeBedtime(-1)
                            TonightKey.Right -> TonightSettingsRepository.nudgeBedtime(1)
                            TonightKey.Down -> area = HomeTonightArea.Tabs
                            else -> Unit
                        }
                        HomeTonightArea.Tabs -> when (key) {
                            TonightKey.Left -> if (tab > 0) tab -= 1
                            TonightKey.Right -> if (tab < tabs.lastIndex) tab += 1
                            TonightKey.Up -> area = HomeTonightArea.Bed
                            TonightKey.Down -> area = HomeTonightArea.Cards
                            TonightKey.Ok -> openTab(tab)
                            else -> Unit
                        }
                        HomeTonightArea.Cards -> when (key) {
                            TonightKey.Left -> if (card > 0) card -= 1
                            TonightKey.Right -> if (card < hand.lastIndex) card += 1
                            TonightKey.Up -> { tab = 0; area = HomeTonightArea.Tabs }
                            TonightKey.Down -> area = HomeTonightArea.Controls
                            TonightKey.Ok -> lit?.let(onPlay)
                            else -> Unit
                        }
                        HomeTonightArea.Controls -> when (key) {
                            TonightKey.Left -> control = 0
                            TonightKey.Right -> control = 1
                            TonightKey.Up -> area = HomeTonightArea.Cards
                            TonightKey.Ok -> runControl(control)
                            else -> Unit
                        }
                    }
                    true
                }
                .padding(start = HomeTonightSide, end = HomeTonightSide, top = 52.dp, bottom = 40.dp),
        ) {
            // HOME / WHAT TO WATCH and the clock.
            Row(modifier = Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    TonightCaps("Home", HomeStyle.Soft, 17.sp)
                    Text("/", fontSize = 17.sp, color = HomeStyle.Dim)
                    TonightCaps("What to watch", HomeStyle.Ink, 17.sp)
                }
                ShelfClock(nowMinute = clock.minuteOfDay, hourSize = 44, minuteSize = 34, color = HomeStyle.Ink)
            }
            Text(
                text = "Three for tonight",
                fontSize = 56.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.02).em,
                color = HomeStyle.Ink,
                maxLines = 1,
                modifier = Modifier.padding(top = 20.dp).height(72.dp),
            )
            // The bedtime is the first words of this line; Up from the tabs reaches it, Left and Right move it.
            val bedLit = area == HomeTonightArea.Bed
            Text(
                text = HomeTonightRules.subline(
                    bed = (if (bedLit) "◀ " else "") + clockLabel(settings.bedMinuteOfDay) + (if (bedLit) " ▶" else ""),
                    filtering = bedtimeFilters,
                    answers = answers,
                ),
                fontSize = 17.sp,
                letterSpacing = HomeStyle.CapsSpacing,
                color = if (bedLit) HomeStyle.Ink else HomeStyle.Soft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .height(26.dp)
                    .clickable { area = HomeTonightArea.Bed },
            )
            // Every way of choosing, as tabs.
            Row(
                modifier = Modifier
                    .padding(top = 28.dp)
                    .fillMaxWidth()
                    .height(40.dp)
                    .drawBehind {
                        drawRect(HomeStyle.Rule, topLeft = Offset(0f, size.height - 1f), size = Size(size.width, 1f))
                    },
                horizontalArrangement = Arrangement.spacedBy(40.dp),
                verticalAlignment = Alignment.Top,
            ) {
                tabs.forEachIndexed { index, (mode, name) ->
                    val isHere = mode == TonightMode.ThreeCards
                    val keyed = area == HomeTonightArea.Tabs && tab == index
                    TonightCaps(
                        text = name,
                        color = if (keyed || isHere) HomeStyle.Ink else HomeStyle.Dim,
                        size = 14.sp,
                        modifier = Modifier
                            .height(40.dp)
                            .underline(keyed || (isHere && area != HomeTonightArea.Tabs))
                            .clickable { tab = index; openTab(index) },
                    )
                }
            }
            Spacer(Modifier.height(36.dp))
            // The cards, or the held card's trailer in their place: a fixed box, so the buttons under it never move.
            Box(modifier = Modifier.fillMaxWidth().height(artHeight + HomeTonightCardTextHeight)) {
                val showing = trailerOf
                when {
                    showing != null -> Column {
                        TonightCaps("Trailer · ${showing.title.name}", HomeStyle.Soft, 13.sp, Modifier.height(22.dp))
                        Spacer(Modifier.height(10.dp))
                        TonightTrailerFrame(
                            title = showing.title,
                            modifier = Modifier.fillMaxWidth().height(artHeight + HomeTonightCardTextHeight - 32.dp),
                            onFinished = { trailerOf = null },
                            onReclaimFocus = { focus.requestFocusLogged() },
                        )
                    }
                    hand.isEmpty() -> Text(
                        if (loading) "Still gathering tonight's titles…"
                        else "Nothing fits tonight yet. Add a few films or shows to your library, or move bedtime later.",
                        color = HomeStyle.Soft,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Light,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.align(Alignment.CenterStart),
                    )
                    else -> Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                        for (i in 0..2) {
                            HomeTonightCard(
                                card = hand.getOrNull(i),
                                lit = area == HomeTonightArea.Cards && card == i,
                                chosen = card == i,
                                artHeight = artHeight,
                                facts = hand.getOrNull(i)?.let {
                                    HomeTonightRules.facts(it.slot.label(), it.title, clock.minuteOfDay, minutesUntilBed) { m -> clockLabel(m) }
                                }.orEmpty(),
                                modifier = Modifier.weight(1f),
                                onHover = { card = i; area = HomeTonightArea.Cards },
                                onClick = { hand.getOrNull(i)?.let(onPlay) },
                            )
                        }
                    }
                }
            }
            // The card's other actions, as capital words.
            Row(
                modifier = Modifier.padding(top = 20.dp).height(36.dp),
                horizontalArrangement = Arrangement.spacedBy(40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val onControls = area == HomeTonightArea.Controls
                TonightCaps(
                    text = "Details",
                    color = if (onControls && control == 0) HomeStyle.Ink else HomeStyle.Dim,
                    size = 14.sp,
                    modifier = Modifier.height(36.dp).underline(onControls && control == 0)
                        .clickable(enabled = lit != null) { lit?.let(onDetails) },
                )
                TonightCaps(
                    text = if (reshuffleLeft) "Reshuffle · 1 left tonight" else "No reshuffles left tonight",
                    color = if (onControls && control == 1) HomeStyle.Ink else HomeStyle.Dim,
                    size = 14.sp,
                    modifier = Modifier.height(36.dp).underline(onControls && control == 1)
                        .clickable(enabled = reshuffleLeft) { onReshuffle() },
                )
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(48.dp), modifier = Modifier.height(20.dp)) {
                if (trailerOf != null) {
                    TonightCaps("OK  Play", HomeStyle.Dim, 13.sp)
                    TonightCaps("Back  The cards", HomeStyle.Dim, 13.sp)
                } else {
                    TonightCaps("OK  Play", HomeStyle.Dim, 13.sp)
                    TonightCaps("Hold OK  Trailer", HomeStyle.Dim, 13.sp)
                    TonightCaps("▲  Ways to choose", HomeStyle.Dim, 13.sp)
                    TonightCaps("▼  Details", HomeStyle.Dim, 13.sp)
                    TonightCaps("Back  Close", HomeStyle.Dim, 13.sp)
                }
            }
        }
    }
}

@Composable
private fun HomeTonightCard(
    card: TonightCard?,
    lit: Boolean,
    chosen: Boolean,
    artHeight: Dp,
    facts: String,
    modifier: Modifier,
    onHover: () -> Unit,
    onClick: () -> Unit,
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    LaunchedEffect(hovered) { if (hovered && card != null) onHover() }
    Column(
        modifier = modifier
            .graphicsLayer { alpha = if (card == null) 0.35f else if (chosen) 1f else 0.6f }
            .hoverable(hover)
            .clickable(enabled = card != null, onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(artHeight).background(Color.White.copy(alpha = 0.05f))) {
            val art = card?.title?.let { it.backdrop ?: it.poster }
            if (art != null) {
                NuvioAsyncImage(
                    model = art,
                    contentDescription = card.title.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // The white line under the chosen card (transparent otherwise, so nothing moves).
        Box(Modifier.fillMaxWidth().height(3.dp).background(if (chosen) Color.White else Color.Transparent))
        Text(
            text = card?.title?.name ?: "Nothing else fits tonight",
            fontSize = 34.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.01).em,
            color = HomeStyle.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 18.dp).height(44.dp),
        )
        TonightCaps(facts, if (lit) HomeStyle.Ink else HomeStyle.Soft, 13.sp, Modifier.padding(top = 8.dp).height(20.dp))
        Text(
            text = card?.why.orEmpty(),
            fontSize = 17.sp,
            lineHeight = 24.sp,
            color = HomeStyle.Soft,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** Room for a card's text under its picture: line 3, title 18 + 44, facts 8 + 20, why 10 + 48. */
private val HomeTonightCardTextHeight = 151.dp

/**
 * Everything on the screen but the cards' pictures: padding 52 + 40, header 52, title 20 + 72, line 8 + 26, tabs 28 + 40,
 * gap 36, the card text, buttons 20 + 36, and the hints 20 with room above them.
 */
private val HomeTonightFixedHeight = 52.dp + 40.dp + 52.dp + 92.dp + 34.dp + 68.dp + 36.dp + HomeTonightCardTextHeight + 56.dp + 60.dp

private val HomeTonightSide = 96.dp

private val HomeTonightBackground = androidx.compose.ui.graphics.Brush.horizontalGradient(
    0f to Color.Black,
    1f to Color(0xFF0A0C10),
)

