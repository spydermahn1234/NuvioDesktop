// fork:shelf-details
package com.nuvio.app.features.home.shelves

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage

/*
 * fork:shelf-details - the bottom band of the Shelf details page (mockup "A · Stage & Shelf"): the tab header, the
 * episode stills, the text-first cast and crew, and the Details ledger. Nothing here takes focus: the page owns the
 * keys and passes the focused index in; a click (mouse) reports its index. Every tile keeps the same size focused or
 * not, so nothing moves when the focus does.
 */

private const val FOCUS_MS = 160
private const val DIM_ALPHA = 0.6f

/** "EPISODES · S1   CAST & CREW   MORE LIKE THIS ...", with the counter at the end. */
@Composable
internal fun ShelfDetailsTabHeader(
    labels: List<String>,
    activeIndex: Int,
    counter: String,
    focused: Boolean,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            labels.forEachIndexed { index, label ->
                val active = index == activeIndex
                val alpha by animateFloatAsState(
                    when {
                        active && focused -> 1f
                        active -> 0.75f
                        else -> 0.45f
                    },
                    tween(FOCUS_MS),
                )
                Column(Modifier.width(IntrinsicSize.Max)) {
                    Text(
                        label,
                        fontSize = 15.sp,
                        letterSpacing = 4.2.sp,
                        color = ink.copy(alpha = alpha),
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.height(8.dp))
                    // Always 2 dp high, so the row never moves when the underline shows.
                    Box(
                        Modifier.fillMaxWidth().height(2.dp)
                            .background(if (active && focused) ink else Color.Transparent),
                    )
                }
            }
        }
        if (counter.isNotEmpty()) {
            Text(
                counter,
                fontSize = 15.sp,
                letterSpacing = 4.2.sp,
                color = ink.copy(alpha = 0.55f),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** One episode (or trailer) still in the band. [progress] 0 hides the underline. */
internal data class ShelfStillTile(
    val imageUrl: String?,
    val caption: String,
    val title: String,
    val progress: Float,
    val watched: Boolean,
)

/** 16:9 stills with their caption, title and progress; the focused one keeps its colour and gets a ring. */
@Composable
internal fun ShelfStillsRow(
    tiles: List<ShelfStillTile>,
    focusedIndex: Int,
    onClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tileWidth: Dp = 300.dp,
) {
    val count = tiles.size
    val focused = if (count == 0) 0 else focusedIndex.coerceIn(0, count - 1)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = focused)
    val click by rememberUpdatedState(onClick)
    LaunchedEffect(focused, count) {
        if (count == 0) return@LaunchedEffect
        // Keep one tile of context on the left once the focus has moved past the first.
        listState.animateScrollToItem((focused - 1).coerceAtLeast(0))
    }
    // fork:shelf-details - like the home's logo row: a tile the row's edge would cut is not drawn at all; moving
    // along brings it in whole (ShelfLogoStripRules.fullyInside).
    val whole by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            info.visibleItemsInfo
                .filter { ShelfLogoStripRules.fullyInside(it.offset, it.size, info.viewportStartOffset, info.viewportEndOffset) }
                .mapTo(HashSet()) { it.index }
        }
    }
    LazyRow(
        state = listState,
        userScrollEnabled = false,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.Top,
        modifier = modifier,
    ) {
        itemsIndexed(tiles) { index, tile ->
            val edge by animateFloatAsState(if (index in whole) 1f else 0f, tween(ShelfLogoStripRules.EDGE_FADE_MS))
            StillTile(
                tile = tile,
                focused = index == focused,
                width = tileWidth,
                modifier = Modifier
                    .graphicsLayer { alpha = edge }
                    .pointerInput(index) { detectTapGestures(onTap = { click(index) }) },
            )
        }
    }
}

@Composable
private fun StillTile(tile: ShelfStillTile, focused: Boolean, width: Dp, modifier: Modifier = Modifier) {
    val palette = LocalShelfPalette.current
    val ink = palette.ink
    val alpha by animateFloatAsState(if (focused) 1f else DIM_ALPHA, tween(FOCUS_MS))
    val grey = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    Column(modifier.width(width).alpha(alpha)) {
        // The ring's room is kept on every tile (6 dp gap, 3 dp ring), so focusing one moves nothing.
        Box(
            Modifier.fillMaxWidth()
                .border(3.dp, if (focused) palette.ring else Color.Transparent)
                .padding(6.dp),
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(palette.tile)) {
                if (!tile.imageUrl.isNullOrBlank()) {
                    NuvioAsyncImage(
                        model = tile.imageUrl,
                        contentDescription = tile.title,
                        contentScale = ContentScale.Crop,
                        colorFilter = if (focused) null else grey,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(3.dp)) {
            if (tile.progress > 0f) {
                Box(Modifier.fillMaxSize().background(ink.copy(alpha = 0.22f)))
                Box(Modifier.fillMaxWidth(tile.progress.coerceIn(0f, 1f)).fillMaxHeight().background(ink))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (tile.watched) "${tile.caption}  ✓" else tile.caption,
            fontSize = 14.sp,
            letterSpacing = 3.64.sp,
            color = ink.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            tile.title,
            fontSize = 20.sp,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A cast member (name, character) or crew member (name, job). */
internal data class ShelfCreditTile(
    val name: String,
    val role: String,
    val photoUrl: String?,
    val crew: Boolean,
)

private val CREDIT_WIDTH = 210.dp
private val PORTRAIT_W = 112.dp
private val PORTRAIT_H = 150.dp

/** Text-first credits: names and roles, the focused person's portrait fading in above their name. */
@Composable
internal fun ShelfCreditsRow(
    people: List<ShelfCreditTile>,
    focusedIndex: Int,
    onClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = people.size
    val focused = if (count == 0) 0 else focusedIndex.coerceIn(0, count - 1)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = focused)
    val click by rememberUpdatedState(onClick)
    val firstCrew = people.indexOfFirst { it.crew }
    LaunchedEffect(focused, count) {
        if (count == 0) return@LaunchedEffect
        listState.animateScrollToItem((focused - 1).coerceAtLeast(0))
    }
    val ink = LocalShelfPalette.current.ink
    // fork:shelf-details - like the home's logo row: a tile the row's edge would cut is not drawn at all; moving
    // along brings it in whole (ShelfLogoStripRules.fullyInside).
    val whole by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            info.visibleItemsInfo
                .filter { ShelfLogoStripRules.fullyInside(it.offset, it.size, info.viewportStartOffset, info.viewportEndOffset) }
                .mapTo(HashSet()) { it.index }
        }
    }
    LazyRow(
        state = listState,
        userScrollEnabled = false,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = modifier,
    ) {
        itemsIndexed(people) { index, person ->
            val edge by animateFloatAsState(if (index in whole) 1f else 0f, tween(ShelfLogoStripRules.EDGE_FADE_MS))
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.graphicsLayer { alpha = edge }) {
                if (index == firstCrew && index > 0) {
                    Box(Modifier.width(2.dp).height(64.dp).background(ink.copy(alpha = 0.18f)))
                    Spacer(Modifier.width(28.dp))
                }
                CreditTile(
                    person = person,
                    focused = index == focused,
                    modifier = Modifier.pointerInput(index) { detectTapGestures(onTap = { click(index) }) },
                )
            }
        }
    }
}

@Composable
private fun CreditTile(person: ShelfCreditTile, focused: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalShelfPalette.current
    val ink = palette.ink
    val alpha by animateFloatAsState(if (focused) 1f else DIM_ALPHA, tween(FOCUS_MS))
    val grey = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    Column(modifier.width(CREDIT_WIDTH)) {
        // Every tile shows its portrait (Nick, Nov 29): the focused one in colour, the rest dimmed in black and
        // white, as the episode stills are. Same size on every tile, so the row never moves.
        Box(Modifier.size(PORTRAIT_W, PORTRAIT_H).alpha(alpha).background(palette.tile)) {
            if (!person.photoUrl.isNullOrBlank()) {
                NuvioAsyncImage(
                    model = person.photoUrl,
                    contentDescription = person.name,
                    contentScale = ContentScale.Crop,
                    colorFilter = if (focused) null else grey,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    initials(person.name),
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Light,
                    color = ink.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.alpha(alpha)) {
            Box(Modifier.width(40.dp).height(3.dp).background(if (focused) ink else ink.copy(alpha = 0.22f)))
            Spacer(Modifier.height(10.dp))
            Text(
                person.name,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                person.role.uppercase(),
                fontSize = 13.sp,
                letterSpacing = 3.6.sp,
                color = ink.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun initials(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

/** The Details tab: every rating source, studios, country, language, awards, in two quiet columns. */
@Composable
internal fun ShelfDetailsLedger(rows: List<ShelfLedgerRow>, modifier: Modifier = Modifier) {
    val ink = LocalShelfPalette.current.ink
    val columns = rows.chunked(LEDGER_ROWS).take(2)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(96.dp)) {
        columns.forEach { column ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                column.forEach { row ->
                    Column {
                        Text(
                            row.label.uppercase(),
                            fontSize = 13.sp,
                            letterSpacing = 3.6.sp,
                            color = ink.copy(alpha = 0.6f),
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            row.value,
                            fontSize = 20.sp,
                            color = ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (columns.size < 2) Spacer(Modifier.weight(1f))
    }
}

private const val LEDGER_ROWS = 3
