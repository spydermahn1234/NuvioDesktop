package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium ticket stubs, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.nuvio.app.features.home.fanart.FanartCutHost
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutLines
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.premiere.PremiereArt
import com.nuvio.app.features.premiere.PremiereCanvas
import com.nuvio.app.features.premiere.PremiereList
import com.nuvio.app.features.premiere.PremiereListLine

/** The whole window, from its top left, whatever the anchor. */
private object WholeWindow : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset.Zero
}

/** Where a key moves the focus in a list of [count] tickets: a line, or a page of them. */
internal fun ticketMove(index: Int, key: Key, count: Int): Int {
    if (count <= 0) return 0
    val next = when (key) {
        Key.DirectionUp -> index - 1
        Key.DirectionDown -> index + 1
        Key.DirectionLeft, Key.PageUp -> index - 5
        Key.DirectionRight, Key.PageDown -> index + 5
        else -> index
    }
    return next.coerceIn(0, count - 1)
}

/**
 * fork:auditorium stubs - your tickets (Settings > Pre-show > Premiere > Your tickets) in the look: the films down the left,
 * newest first, over the art of the one in focus, with its ticket at the right. Back closes it.
 */
@Composable
fun TicketStubsPage(onClose: () -> Unit) {
    val box by TicketStubsRepository.state.collectAsState()
    val stubs = box.stubs
    var selected by remember { mutableIntStateOf(0) }
    val at = selected.coerceIn(0, (stubs.size - 1).coerceAtLeast(0))
    val focus = remember { FocusRequester() }
    val cutter = remember { FanartCutter() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun go(to: Int) {
        if (to == at) return
        cutter.start(scope, FanartCutKind.Slash, if (to > at) 1 else -1)
        selected = to
    }

    Popup(
        popupPositionProvider = WholeWindow,
        onDismissRequest = onClose,
        properties = PopupProperties(focusable = true, dismissOnClickOutside = false),
    ) {
        com.nuvio.app.core.ui.KeyRouteLayer("ticket stubs") // the focus router leaves the open box alone
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape, Key.Back, Key.ButtonB, Key.Backspace -> onClose()
                        else -> go(ticketMove(at, event.key, stubs.size))
                    }
                    true
                },
        ) {
            TicketsPage(stubs, at, cutter, ::go)
        }
    }
}

/** The page without its keys. */
@Composable
internal fun TicketsPage(stubs: List<TicketStub>, at: Int, cutter: FanartCutter, onLine: (Int) -> Unit) {
    val stub = stubs.getOrNull(at)
    val lines = remember(stubs) { stubs.map { PremiereListLine("${it.number}", it.title, it.year?.toString()) } }
    Box(Modifier.fillMaxSize()) {
        PremiereArt(stub?.backdropUrl ?: stub?.posterUrl, dark = 0.55f, cuts = cutter)
        PremiereCanvas {
            Row(Modifier.offset(60.dp, 56.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                FanartText("Tickets", 48, FontWeight.Black, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
                if (stubs.isNotEmpty()) FanartFacts(TicketStubRules.header(stubs).split(" \u00B7 "), 40, FontWeight.ExtraLight, FanartInk.Light, Modifier.alignByBaseline(), lead = true, shadow = true)
            }
            if (stub == null) {
                FanartText(
                    "Every premiere you watch leaves its ticket here", 72, FontWeight.ExtraLight, FanartInk.Light,
                    Modifier.offset(60.dp, 480.dp).width(1800.dp), maxLines = 2, align = TextAlign.Center,
                )
                return@PremiereCanvas
            }
            PremiereList(lines, at, onLine, width = 820)
        }
        if (stub != null) {
            FanartCutHost(stub, stub.number, cutter, Modifier.fillMaxSize()) { shown ->
                PremiereCanvas {
                    TicketStubArt(shown, Modifier.offset(1_010.dp, 372.dp).width(850.dp), kept = true)
                    FanartFacts(
                        listOfNotNull(TicketStubRules.sizeText(shown.size), if (shown.finished) "Watched to the end" else null, TicketStubRules.weekday(shown)),
                        34, FontWeight.Light, FanartInk.Light, Modifier.offset(1_010.dp, 710.dp), shadow = true,
                    )
                }
            }
            FanartCutLines(cutter)
        }
    }
}
