package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium ticket stubs, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/** fork:auditorium stubs - the box page's grid: three stubs to a row. */
private const val STUB_COLUMNS = 3

private val Cream = Color(0xFFF3E6C8)
private val Faded = Color(0xFFBFAF92)

/** The whole window, from its top left, whatever the anchor. */
private object WholeWindow : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset.Zero
}

/** Where a D-pad key moves the highlight in a grid of [count] stubs, [columns] to a row. */
internal fun stubGridMove(index: Int, key: Key, count: Int, columns: Int): Int {
    if (count <= 0) return 0
    val next = when (key) {
        Key.DirectionLeft -> index - 1
        Key.DirectionRight -> index + 1
        Key.DirectionUp -> index - columns
        Key.DirectionDown -> if (index + columns < count) index + columns else index
        else -> index
    }
    return next.coerceIn(0, count - 1)
}

/**
 * fork:auditorium stubs - the box (Settings > Pre-show > The Auditorium > Your ticket stubs): every stub, newest first,
 * on a velvet tray. The D-pad (or the arrow keys) moves through them, OK brings one up large with its details, Back
 * puts it down again, and Back once more closes the box.
 */
@Composable
fun TicketStubsPage(onClose: () -> Unit) {
    val box by TicketStubsRepository.state.collectAsState()
    val stubs = box.stubs
    var selected by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val grid = rememberLazyGridState()
    val safeSelected = if (stubs.isEmpty()) 0 else selected.coerceIn(0, stubs.lastIndex)

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // Keep the highlighted stub in view.
    LaunchedEffect(safeSelected, stubs.size) {
        if (stubs.isEmpty()) return@LaunchedEffect
        val info = grid.layoutInfo
        val fully = info.visibleItemsInfo.filter { it.offset.y >= 0 && it.offset.y + it.size.height <= info.viewportEndOffset }
        val first = fully.firstOrNull()?.index ?: 0
        val last = fully.lastOrNull()?.index ?: -1
        val rowStart = safeSelected - safeSelected % STUB_COLUMNS
        when {
            safeSelected < first -> grid.animateScrollToItem(rowStart)
            safeSelected > last -> grid.animateScrollToItem((rowStart - STUB_COLUMNS).coerceAtLeast(0))
        }
    }

    fun back() {
        if (detail) detail = false else onClose()
    }

    Popup(
        popupPositionProvider = WholeWindow,
        onDismissRequest = { back() },
        properties = PopupProperties(focusable = true, dismissOnClickOutside = false),
    ) {
        com.nuvio.app.core.ui.KeyRouteLayer("ticket stubs") // the focus router leaves the open box alone
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(listOf(Color(0xFF3A1219), Color(0xFF1A080C), Color(0xFF070305))),
                )
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape, Key.Back, Key.ButtonB, Key.Backspace -> {
                            back()
                            true
                        }
                        Key.DirectionLeft, Key.DirectionRight -> {
                            selected = stubGridMove(safeSelected, event.key, stubs.size, if (detail) 1 else STUB_COLUMNS)
                            true
                        }
                        Key.DirectionUp, Key.DirectionDown -> {
                            if (!detail) selected = stubGridMove(safeSelected, event.key, stubs.size, STUB_COLUMNS)
                            true
                        }
                        Key.Enter, Key.NumPadEnter, Key.DirectionCenter, Key.ButtonA, Key.Spacebar -> {
                            if (stubs.isNotEmpty()) detail = !detail
                            true
                        }
                        else -> false
                    }
                },
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 40.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Ticket stubs",
                            color = Cream,
                            fontSize = 40.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            TicketStubRules.header(stubs),
                            color = Faded,
                            fontSize = 18.sp,
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                        )
                    }
                    Text(
                        if (stubs.isEmpty()) "Back to close" else "OK to look closer  ·  Back to close",
                        color = Faded,
                        fontSize = 15.sp,
                    )
                }
                Spacer(Modifier.height(28.dp))
                if (stubs.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No stubs yet. Every film you watch in the Auditorium leaves one here.",
                            color = Faded,
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Serif,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(STUB_COLUMNS),
                        state = grid,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 24.dp, horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(40.dp),
                        horizontalArrangement = Arrangement.spacedBy(40.dp),
                    ) {
                        items(count = stubs.size, key = { i -> stubs[i].number }) { i ->
                            val stub = stubs[i]
                            val on = i == safeSelected
                            // Each stub lies a little askew, the same way every time.
                            val tilt = (TicketStubRules.noise(stub.number, 11) - 0.5f) * 5f
                            TicketStubArt(
                                stub = stub,
                                kept = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        rotationZ = if (on) 0f else tilt
                                        scaleX = if (on) 1.08f else 1f
                                        scaleY = if (on) 1.08f else 1f
                                        alpha = if (on) 1f else 0.78f
                                    }
                                    .clickable {
                                        selected = i
                                        detail = true
                                    },
                            )
                        }
                    }
                }
            }
            if (detail && stubs.isNotEmpty()) {
                StubDetail(stub = stubs[safeSelected], index = safeSelected, count = stubs.size, onClose = { detail = false })
            }
        }
    }
}

/** One stub brought up large, with everything it remembers. */
@Composable
private fun StubDetail(stub: TicketStub, index: Int, count: Int, onClose: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth(0.62f)) {
            TicketStubArt(stub = stub, kept = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(32.dp))
            Text(
                stub.title + (stub.year?.let { " ($it)" } ?: ""),
                color = Cream,
                fontSize = 30.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            val lines = listOfNotNull(
                TicketStubRules.longDateText(stub),
                listOf(
                    TicketStubRules.venue(stub.theme),
                    TicketStubRules.screenText(stub.theme),
                    TicketStubRules.price(stub.theme),
                ).joinToString("  ·  "),
                TicketStubRules.seatText(stub),
                TicketStubRules.sizeText(stub.size),
                if (stub.finished) "Watched to the end" else "Not watched to the end",
                "Ticket No. " + TicketStubRules.numberText(stub.number),
            )
            for (line in lines) {
                Text(line, color = Faded, fontSize = 18.sp, fontFamily = FontFamily.Serif)
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(18.dp))
            Row {
                Text("${index + 1} of $count", color = Faded.copy(alpha = 0.7f), fontSize = 14.sp)
                Spacer(Modifier.width(24.dp))
                Text("Left and Right for the next stub  ·  Back to put it down", color = Faded.copy(alpha = 0.7f), fontSize = 14.sp)
            }
        }
    }
}
