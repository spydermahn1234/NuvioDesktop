package com.nuvio.app.features.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.features.home.shelves.ShelfClock
import com.nuvio.app.features.tonight.TonightClock
import com.nuvio.app.features.tonight.clockLabel
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// fork:home-style browse - Library and Search in the home screen's look, with the Shelf home on (mockup
// "Nuvio home-style screens", Dec 17 2026): a breadcrumb and the home clock, capital tabs with a white
// underline, Library as a grid of 16:9 cards with progress and time left, Search as the query in large
// light type, a top result and a grid of posters. HomeScreen shows these instead of its classic rows.

private object HomeStyleInk {
    val Page = Color.Black
    val Ink = Color.White
    val Soft = Color.White.copy(alpha = 0.8f)
    val Dim = Color.White.copy(alpha = 0.62f)
    val Rule = Color.White.copy(alpha = 0.14f)
    val Track = Color.White.copy(alpha = 0.2f)
    val Tile = Color(0xFF1C1D22)
}

/** The wording of the home-style Library and Search, kept apart so it can be tested. */
internal object HomeStyleBrowseRules {
    /** "29M LEFT" or "1H 5M LEFT"; null when nothing is left to watch. */
    fun leftLabel(remainingMs: Long): String? {
        val minutes = ((remainingMs + 30_000) / 60_000).toInt()
        if (minutes <= 0) return null
        return if (minutes >= 60) "${minutes / 60}H ${minutes % 60}M LEFT" else "${minutes}M LEFT"
    }

    /** "S1 E4 · 18M LEFT" for an episode, "29M LEFT · FINISH BY 12:43" for a film. */
    fun continueFacts(
        season: Int?,
        episode: Int?,
        positionMs: Long,
        durationMs: Long,
        isNextUp: Boolean,
        nowMinute: Int,
        clock: (Int) -> String,
    ): String {
        val remaining = (durationMs - positionMs).coerceAtLeast(0)
        val left = if (isNextUp || durationMs <= 0) null else leftLabel(remaining)
        val episodeLabel = if (season != null && episode != null) "S$season E$episode" else null
        return if (episodeLabel != null) {
            listOfNotNull(episodeLabel, if (isNextUp) "UP NEXT" else left).joinToString(" · ")
        } else {
            val finish = left?.let {
                val leftMinutes = ((remaining + 30_000) / 60_000).toInt()
                "FINISH BY ${clock(nowMinute + leftMinutes)}"
            }
            listOfNotNull(left, finish).joinToString(" · ")
        }
    }

    /** Up to two initials of a name, for a tile with no picture: "ITV1 London" -> "IL", "Channel 4" -> "C4". */
    fun initials(name: String): String =
        name.split(Regex("[\\s_\\-]+")).filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "·" }

    /** A row's name as a tab: a single kind in the plural ("Movie" -> "Movies", "Show" -> "Shows"). */
    fun tabLabel(title: String): String = when (title.trim().lowercase()) {
        "movie" -> "Movies"
        "show", "tv show" -> "Shows"
        "film" -> "Films"
        "channel" -> "Channels"
        else -> title
    }

    fun typeLabel(type: String): String = when (type.lowercase()) {
        "movie" -> "FILM"
        "series", "tv" -> "SHOW"
        "anime" -> "ANIME"
        "channel", "tv_channel" -> "CHANNEL"
        "live_tv_channel", "live_tv" -> "LIVE TV"
        else -> type.replace('_', ' ').uppercase()
    }

    /** "1999 · FILM". */
    fun metaFacts(releaseInfo: String?, type: String): String =
        listOfNotNull(releaseInfo?.trim()?.takeIf { it.isNotEmpty() }, typeLabel(type).takeIf { it.isNotEmpty() })
            .joinToString(" · ")
            .uppercase()

    /** Every title in [sections] once, in order: the All tab of Search. */
    fun allItems(sections: List<HomeCatalogSection>): List<MetaPreview> {
        val seen = HashSet<String>()
        return sections.flatMap { it.items }.filter { seen.add("${it.type}:${it.id}") }
    }

    /** "3 OF 27", or blank before anything is focused. */
    fun position(index: Int, count: Int): String = if (index < 0 || count <= 0) "" else "${index + 1} OF $count"
}

@Composable
private fun Caps(text: String, color: Color, size: TextUnit = 15.sp, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        fontSize = size,
        letterSpacing = 0.28.em,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun rememberNowMinute(): Int {
    var nowMinute by remember { mutableIntStateOf(TonightClock.now().minuteOfDay) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            nowMinute = TonightClock.now().minuteOfDay
        }
    }
    return nowMinute
}

/**
 * The arrow keys move focus to the nearest control, as a remote does. Unlike arrowKeyFocusNavigation an
 * arrow with nowhere to go is let through, so Up from the tabs still reaches the top bar.
 */
@Composable
private fun Modifier.homeStyleArrowFocus(): Modifier {
    val focusManager = LocalFocusManager.current
    return onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
        val direction = when (event.key) {
            Key.DirectionUp -> FocusDirection.Up
            Key.DirectionDown -> FocusDirection.Down
            Key.DirectionLeft -> FocusDirection.Left
            Key.DirectionRight -> FocusDirection.Right
            else -> return@onKeyEvent false
        }
        focusManager.moveFocus(direction)
    }
}

@Composable
private fun HomeStyleHeader(crumbs: List<String>, nowMinute: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            crumbs.forEachIndexed { index, crumb ->
                if (index > 0) Text("/", fontSize = 17.sp, color = HomeStyleInk.Dim)
                Caps(crumb, if (index == crumbs.lastIndex) HomeStyleInk.Ink else HomeStyleInk.Soft, 17.sp)
            }
        }
        ShelfClock(nowMinute = nowMinute, hourSize = 44, minuteSize = 34, color = HomeStyleInk.Ink)
    }
}

internal data class HomeStyleTab(val key: String, val label: String, val count: Int?)

@Composable
private fun HomeStyleTabs(
    tabs: List<HomeStyleTab>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    trailing: String? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            // The row fades out at an edge where more tabs wait, rather than cutting a word in half.
            val tabScroll = rememberScrollState()
            Row(
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        val fade = 96.dp.toPx()
                        if (tabScroll.canScrollForward) {
                            drawRect(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    listOf(Color.Black, Color.Transparent),
                                    startX = size.width - fade,
                                    endX = size.width,
                                ),
                                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                            )
                        }
                        if (tabScroll.canScrollBackward) {
                            drawRect(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    listOf(Color.Transparent, Color.Black),
                                    startX = 0f,
                                    endX = fade,
                                ),
                                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                            )
                        }
                    }
                    .horizontalScroll(tabScroll),
                horizontalArrangement = Arrangement.spacedBy(40.dp),
            ) {
                tabs.forEach { tab ->
                    val interaction = remember { MutableInteractionSource() }
                    val focused by interaction.collectIsFocusedAsState()
                    val hovered by interaction.collectIsHoveredAsState()
                    val selected = tab.key == selectedKey
                    Column(
                        modifier = Modifier
                            .width(IntrinsicSize.Max)
                            .clickable(interactionSource = interaction, indication = null) { onSelect(tab.key) },
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Caps(tab.label, if (selected || focused || hovered) HomeStyleInk.Ink else HomeStyleInk.Dim, 14.sp)
                            tab.count?.let { Caps(it.toString(), HomeStyleInk.Dim, 14.sp) }
                        }
                        Spacer(Modifier.height(14.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(
                                    when {
                                        selected -> HomeStyleInk.Ink
                                        focused -> HomeStyleInk.Soft.copy(alpha = 0.5f)
                                        else -> Color.Transparent
                                    },
                                ),
                        )
                    }
                }
            }
            trailing?.let { Caps(it, HomeStyleInk.Dim, 14.sp, Modifier.padding(bottom = 16.dp, start = 24.dp)) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HomeStyleInk.Rule))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeStyleLandscapeCard(
    title: String,
    image: String?,
    showTitle: Boolean,
    progress: Float?,
    facts: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    LaunchedEffect(focused) { if (focused) onFocused() }
    val lit = focused || hovered
    Column(
        modifier = modifier
            .graphicsLayer { alpha = if (lit) 1f else 0.78f }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(HomeStyleInk.Tile)
                // fork:home-style frame - marked as everywhere else in the home look: a white line along the
                // picture's foot (drawn over it), not a box round it that shrank the picture (Nick, Dec 17).
                .drawWithContent {
                    drawContent()
                    if (lit) {
                        drawRect(
                            HomeStyleInk.Ink,
                            topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 4.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(size.width, 4.dp.toPx()),
                        )
                    }
                },
        ) {
            if (!image.isNullOrBlank()) {
                NuvioAsyncImage(
                    model = image,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            if (showTitle) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            // Blended properly (eased, pure black, many steps): a two-stop ramp banded.
                            Brush.verticalGradient(*com.nuvio.app.core.ui.homeShadeStops(0.78f, from = 0.4f)),
                        ),
                )
                Text(
                    text = title,
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = HomeStyleInk.Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                )
            }
        }
        if (progress != null) {
            Box(Modifier.fillMaxWidth().height(3.dp).background(HomeStyleInk.Track)) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).height(3.dp).background(HomeStyleInk.Ink))
            }
        }
        if (facts.isNotEmpty()) Caps(facts, HomeStyleInk.Soft, 12.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeStylePosterTile(
    item: MetaPreview,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    LaunchedEffect(focused) { if (focused) onFocused() }
    val lit = focused || hovered
    Column(
        modifier = modifier
            .graphicsLayer { alpha = if (lit) 1f else 0.72f }
            .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick, onLongClick = onLongClick),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(HomeStyleInk.Tile)) {
            val poster = item.poster ?: item.posterFallback
            if (!poster.isNullOrBlank()) {
                NuvioAsyncImage(
                    model = poster,
                    contentDescription = item.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else if (!item.logo.isNullOrBlank()) {
                // A channel or title with only a logo: the logo centred on the tile.
                NuvioAsyncImage(
                    model = item.logo,
                    contentDescription = item.name,
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    contentScale = ContentScale.Fit,
                )
            } else {
                // No art: its initials, centred; the name is said once, under the tile.
                HomeStyleMonogram(item.name, Modifier.align(Alignment.Center))
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(if (lit) HomeStyleInk.Ink else Color.Transparent))
        Text(
            text = item.name,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = HomeStyleInk.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Caps(HomeStyleBrowseRules.metaFacts(item.releaseInfo, item.type), HomeStyleInk.Dim, 11.sp)
    }
}

/** A title's initials, large and light, for a tile with no picture. */
@Composable
private fun HomeStyleMonogram(name: String, modifier: Modifier = Modifier) {
    Text(
        text = HomeStyleBrowseRules.initials(name),
        fontSize = 40.sp,
        fontWeight = FontWeight.Light,
        color = HomeStyleInk.Dim,
        modifier = modifier,
    )
}

@Composable
private fun HomeStyleHints(hints: List<String>, position: String) {
    // The shared frame's hint line, with the position mirrored at the right.
    Row(
        Modifier.fillMaxWidth().padding(top = com.nuvio.app.core.ui.HomeFrame.AboveHints).height(com.nuvio.app.core.ui.HomeFrame.HintLine),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            hints.forEach { com.nuvio.app.core.ui.HomeCaps(it, HomeStyleInk.Dim, 13.sp) }
        }
        com.nuvio.app.core.ui.HomeCaps(position, HomeStyleInk.Dim, 13.sp)
    }
}

@Composable
private fun HomeStyleMessage(title: String, line: String?) {
    Column(Modifier.padding(top = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Caps(title, HomeStyleInk.Soft, 15.sp)
        line?.let { Text(it, fontSize = 17.sp, color = HomeStyleInk.Dim) }
    }
}

private const val CONTINUE_TAB = "fork:continue"

/** Library: tabs for Continue watching and each library row, a grid of 16:9 cards. */
@Composable
internal fun HomeStyleLibrary(
    sections: List<HomeCatalogSection>,
    continueWatching: List<ContinueWatchingItem>,
    isLoading: Boolean,
    topPadding: Dp,
    onPosterClick: ((MetaPreview) -> Unit)?,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
    onContinueWatchingClick: ((ContinueWatchingItem) -> Unit)?,
    onContinueWatchingLongPress: ((ContinueWatchingItem) -> Unit)?,
    modifier: Modifier = Modifier,
    /** The Library's sort and filter bar (LibraryFilterBar), under the header. */
    filterBar: (@Composable () -> Unit)? = null,
    /** True while filters are set, so an empty grid says so instead of "empty". */
    filtersActive: Boolean = false,
) {
    val nowMinute = rememberNowMinute()
    val shownSections = sections.filter { it.items.isNotEmpty() }
    val tabs = buildList {
        if (continueWatching.isNotEmpty() && onContinueWatchingClick != null) {
            add(HomeStyleTab(CONTINUE_TAB, "Continue watching", continueWatching.size))
        }
        shownSections.forEach { add(HomeStyleTab(it.key, HomeStyleBrowseRules.tabLabel(it.title), it.items.size)) }
    }
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = tabs.firstOrNull { it.key == selectedKey } ?: tabs.firstOrNull()
    var focusedIndex by remember(selected?.key) { mutableIntStateOf(-1) }
    val firstCard = remember { FocusRequester() }
    LaunchedEffect(selected?.key) {
        if (selected != null) runCatching { firstCard.requestFocus() }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HomeStyleInk.Page)
            .homeStyleArrowFocus()
            .padding(start = com.nuvio.app.core.ui.HomeFrame.Side, end = com.nuvio.app.core.ui.HomeFrame.Side, top = com.nuvio.app.core.ui.HomeFrame.Top, bottom = com.nuvio.app.core.ui.HomeFrame.Bottom),
    ) {
        // fork:home-style frame - the shared header in the same place as every other home-look screen.
        com.nuvio.app.core.ui.HomeFrameHeader(
            crumbs = listOf("Library"),
            title = selected?.label ?: "Library",
            line = when {
                isLoading -> "Loading"
                selected?.key == CONTINUE_TAB -> "${continueWatching.size} to carry on with"
                else -> "${shownSections.firstOrNull { it.key == selected?.key }?.items?.size ?: 0} titles"
            },
        )
        Spacer(Modifier.height(com.nuvio.app.core.ui.HomeFrame.UnderHeader))
        if (filterBar != null) {
            // fork:home-style frame - the filters as words in spaced capitals, not icons (Nick, Dec 17).
            androidx.compose.runtime.CompositionLocalProvider(
                com.nuvio.app.features.discover.LocalBrowseFilterWords provides true,
            ) { filterBar() }
            Spacer(Modifier.height(20.dp))
        }
        if (tabs.isEmpty()) {
            HomeStyleMessage(
                title = when {
                    isLoading -> "Loading your library"
                    filtersActive -> "Nothing matches these filters"
                    else -> "Your library is empty"
                },
                line = when {
                    isLoading -> null
                    filtersActive -> "Change or clear the filters above."
                    else -> "Titles you save appear here."
                },
            )
        } else {
        HomeStyleTabs(tabs, selected?.key, onSelect = { selectedKey = it })
        Spacer(Modifier.height(32.dp))
        val count = if (selected?.key == CONTINUE_TAB) continueWatching.size else shownSections.firstOrNull { it.key == selected?.key }?.items?.size ?: 0
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
            verticalArrangement = Arrangement.spacedBy(36.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
        ) {
            if (selected?.key == CONTINUE_TAB) {
                itemsIndexed(continueWatching, key = { i, it -> "$i:${it.parentMetaId}:${it.videoId}" }) { index, item ->
                    HomeStyleLandscapeCard(
                        title = item.title,
                        image = item.customLandscape ?: item.background ?: item.episodeThumbnail ?: item.imageUrl ?: item.poster,
                        showTitle = true,
                        progress = item.progressFraction.takeIf { !item.isNextUp && it > 0f },
                        facts = HomeStyleBrowseRules.continueFacts(
                            season = item.seasonNumber,
                            episode = item.episodeNumber,
                            positionMs = item.resumePositionMs,
                            durationMs = item.durationMs,
                            isNextUp = item.isNextUp,
                            nowMinute = nowMinute,
                        ) { clockLabel(it) },
                        onClick = { onContinueWatchingClick?.invoke(item) },
                        onLongClick = onContinueWatchingLongPress?.let { { it(item) } },
                        onFocused = { focusedIndex = index },
                        modifier = if (index == 0) Modifier.focusRequester(firstCard) else Modifier,
                    )
                }
            } else {
                val items = shownSections.firstOrNull { it.key == selected?.key }?.items.orEmpty()
                itemsIndexed(items, key = { i, it -> "$i:${it.type}:${it.id}" }) { index, item ->
                    HomeStyleLandscapeCard(
                        title = item.name,
                        image = item.landscapePoster ?: item.banner ?: item.poster,
                        showTitle = item.landscapePoster.isNullOrBlank(),
                        progress = null,
                        facts = HomeStyleBrowseRules.metaFacts(item.releaseInfo, item.type),
                        onClick = { onPosterClick?.invoke(item) },
                        onLongClick = onPosterLongClick?.let { { it(item) } },
                        onFocused = { focusedIndex = index },
                        modifier = if (index == 0) Modifier.focusRequester(firstCard) else Modifier,
                    )
                }
            }
        }
        HomeStyleHints(
            hints = listOf("OK  Play", "Back  Home"),
            position = HomeStyleBrowseRules.position(focusedIndex, count),
        )
        }
    }
}

/** Search: the submitted query, tabs for All and each result row, a top result and a poster grid. */
@Composable
internal fun HomeStyleSearch(
    query: String,
    sections: List<HomeCatalogSection>,
    isLoading: Boolean,
    topPadding: Dp,
    onPosterClick: ((MetaPreview) -> Unit)?,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val nowMinute = rememberNowMinute()
    val shownSections = sections.filter { it.items.isNotEmpty() }
    val allKey = "fork:all"
    val tabs = buildList {
        add(HomeStyleTab(allKey, "All", HomeStyleBrowseRules.allItems(shownSections).size))
        shownSections.forEach { add(HomeStyleTab(it.key, HomeStyleBrowseRules.tabLabel(it.title), it.items.size)) }
    }
    var selectedKey by remember(query) { mutableStateOf(allKey) }
    val items = if (selectedKey == allKey) {
        HomeStyleBrowseRules.allItems(shownSections)
    } else {
        shownSections.firstOrNull { it.key == selectedKey }?.items.orEmpty()
    }
    val top = items.firstOrNull()
    var focusedIndex by remember(query, selectedKey) { mutableIntStateOf(-1) }
    val topButton = remember { FocusRequester() }
    LaunchedEffect(query, top?.id) {
        if (top != null) runCatching { topButton.requestFocus() }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HomeStyleInk.Page)
            .homeStyleArrowFocus()
            .padding(start = com.nuvio.app.core.ui.HomeFrame.Side, end = com.nuvio.app.core.ui.HomeFrame.Side, top = com.nuvio.app.core.ui.HomeFrame.Top, bottom = com.nuvio.app.core.ui.HomeFrame.Bottom),
    ) {
        // fork:home-style frame - the query is the title of the shared header.
        com.nuvio.app.core.ui.HomeFrameHeader(
            crumbs = listOf("Search"),
            title = query,
            line = if (isLoading && top == null) "Searching" else "${HomeStyleBrowseRules.allItems(shownSections).size} results",
        )
        Spacer(Modifier.height(com.nuvio.app.core.ui.HomeFrame.UnderHeader))
        if (top == null) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(HomeStyleInk.Rule))
            HomeStyleMessage(
                title = if (isLoading) "Searching" else "No results",
                line = if (isLoading) null else "Try other words, or check that your addons are on.",
            )
        } else {
        HomeStyleTabs(tabs, selectedKey, onSelect = { selectedKey = it }, trailing = if (isLoading) "Searching" else null)
        Spacer(Modifier.height(32.dp))
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(56.dp)) {
            Column(Modifier.width(440.dp)) {
                Caps("Top result", HomeStyleInk.Dim, 13.sp)
                Spacer(Modifier.height(14.dp))
                // The top result's picture, 16:9, so the column is not a few words over an empty space.
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(HomeStyleInk.Tile)) {
                    val art = top.banner ?: top.landscapePoster ?: top.poster ?: top.logo
                    if (!art.isNullOrBlank()) {
                        NuvioAsyncImage(
                            model = art,
                            contentDescription = top.name,
                            modifier = Modifier.fillMaxSize().then(if (art == top.logo) Modifier.padding(32.dp) else Modifier),
                            contentScale = if (art == top.logo) ContentScale.Fit else ContentScale.Crop,
                        )
                    } else {
                        HomeStyleMonogram(top.name, Modifier.align(Alignment.Center))
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = top.name,
                    fontSize = 44.sp,
                    lineHeight = 48.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.02).em,
                    color = HomeStyleInk.Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                Caps(HomeStyleBrowseRules.metaFacts(top.releaseInfo, top.type), HomeStyleInk.Soft, 14.sp)
                top.description?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = it,
                        fontSize = 17.sp,
                        lineHeight = 25.sp,
                        color = HomeStyleInk.Soft,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(22.dp))
                val interaction = remember { MutableInteractionSource() }
                val focused by interaction.collectIsFocusedAsState()
                val hovered by interaction.collectIsHoveredAsState()
                Column(
                    modifier = Modifier
                        .width(IntrinsicSize.Max)
                        .focusRequester(topButton)
                        .onFocusChanged { if (it.isFocused) focusedIndex = 0 }
                        .clickable(interactionSource = interaction, indication = null) { onPosterClick?.invoke(top) },
                ) {
                    Caps("Details", if (focused || hovered) HomeStyleInk.Ink else HomeStyleInk.Soft, 14.sp)
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (focused || hovered) HomeStyleInk.Ink else HomeStyleInk.Soft.copy(alpha = 0.5f)))
                }
            }
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth()) {
                    Caps(if (selectedKey == allKey) "Films and shows" else tabs.firstOrNull { it.key == selectedKey }?.label.orEmpty(), HomeStyleInk.Dim, 13.sp, Modifier.weight(1f))
                    Caps(HomeStyleBrowseRules.position(focusedIndex, items.size), HomeStyleInk.Dim, 13.sp)
                }
                Spacer(Modifier.height(14.dp))
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    itemsIndexed(items, key = { i, it -> "$i:${it.type}:${it.id}" }) { index, item ->
                        HomeStylePosterTile(
                            item = item,
                            onClick = { onPosterClick?.invoke(item) },
                            onLongClick = onPosterLongClick?.let { { it(item) } },
                            onFocused = { focusedIndex = index },
                        )
                    }
                }
            }
        }
        HomeStyleHints(hints = listOf("OK  Open", "Back  Home"), position = "")
        }
    }
}
