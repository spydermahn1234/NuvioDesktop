package com.nuvio.app.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.home.shelves.ShelfClock
import com.nuvio.app.features.tonight.TonightClock
import kotlinx.coroutines.delay

// fork:home-style frame - one frame for every screen in the home look (Nick, Dec 17: "I love symmetry"). The
// same margins, the same header in the same place (breadcrumb and clock, a 56 heavy title, a line in spaced
// capitals) and the same key-hint line pinned to the bottom edge, so moving between screens nothing jumps.

/** The home frame's measures, shared by every home-look screen. */
object HomeFrame {
    /** Left and right margin. */
    val Side = 96.dp
    /** Space above the breadcrumb row. */
    val Top = 52.dp
    /** Space under the key-hint line. */
    val Bottom = 40.dp
    /** The breadcrumb and clock row. */
    val CrumbRow = 52.dp
    /** The whole header: crumb row 52, title 20 + 72, line 8 + 26. */
    val HeaderHeight = 178.dp
    /** Space between the header and what follows it. */
    val UnderHeader = 30.dp
    /** The key-hint line and the space above it. */
    val HintLine = 20.dp
    val AboveHints = 30.dp
}

/** The rules behind the frame's words. */
object HomeFrameRules {
    private val keyGlyphs = setOf('▲', '▼', '◀', '▶')

    /** True for the arrow glyphs that are drawn a little smaller and lower, so they sit on the words' line. */
    fun isKeyGlyph(c: Char): Boolean = c in keyGlyphs

    /**
     * A button's words without the key in front of it ("OK That one" -> "That one", "▼ Either is fine" -> "Either
     * is fine", "Esc  Back" -> "Back", "Next channel ▶" -> "Next channel"): the keys are said once, in the hint line.
     */
    fun buttonWords(text: String): String {
        var t = text.trim()
        while (true) {
            val next = t.replace(Regex("^(OK|Esc|▲|▼|◀|▶|·)\\s+"), "").trim()
            if (next == t) break
            t = next
        }
        t = t.replace(Regex("\\s+(▲|▼|◀|▶)$"), "").trim()
        return t.ifEmpty { text.trim() }
    }

    /** A hint written as one sentence with " · " between its parts, as the separate hints of the hint line. */
    fun hints(text: String): List<String> = text.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
}

/** Capitals with the home screen's spacing; arrows drawn smaller and lower so they sit on the line. */
fun homeCapsText(text: String, size: TextUnit): AnnotatedString = buildAnnotatedString {
    for (c in text.uppercase()) {
        if (HomeFrameRules.isKeyGlyph(c)) {
            withStyle(SpanStyle(fontSize = size * 0.78f, baselineShift = BaselineShift(-0.04f))) { append(c) }
        } else {
            append(c)
        }
    }
}

@Composable
fun HomeCaps(text: String, color: Color, size: TextUnit, modifier: Modifier = Modifier) {
    Text(
        text = homeCapsText(text, size),
        fontSize = size,
        letterSpacing = HomeStyle.CapsSpacing,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
fun rememberHomeNowMinute(): Int {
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
 * The header of every home-look screen, always [HomeFrame.HeaderHeight] tall whatever it holds: [crumbs] with the
 * last one white, [beside] (a search box) and the clock on the right; then [title] in 56 heavy type and [line] in
 * spaced capitals. [titleContent] / [lineContent] stand in for the plain words where a screen needs more (a
 * search field, a bedtime that moves).
 */
@Composable
fun HomeFrameHeader(
    crumbs: List<String>,
    title: String?,
    line: String?,
    modifier: Modifier = Modifier,
    beside: (@Composable () -> Unit)? = null,
    titleContent: (@Composable () -> Unit)? = null,
    lineContent: (@Composable () -> Unit)? = null,
    onCrumb: ((Int) -> Unit)? = null,
) {
    val nowMinute = rememberHomeNowMinute()
    Column(modifier = modifier.fillMaxWidth().height(HomeFrame.HeaderHeight)) {
        Row(modifier = Modifier.fillMaxWidth().height(HomeFrame.CrumbRow), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                crumbs.forEachIndexed { index, crumb ->
                    if (index > 0) Text("/", fontSize = 17.sp, color = HomeStyle.Dim)
                    // A crumb before the last can be clicked to go back to it, when the screen says how.
                    val clickable = onCrumb != null && index < crumbs.lastIndex
                    HomeCaps(
                        crumb,
                        if (index == crumbs.lastIndex) HomeStyle.Ink else HomeStyle.Soft,
                        17.sp,
                        if (clickable) Modifier.clickable { onCrumb?.invoke(index) } else Modifier,
                    )
                }
            }
            if (beside != null) {
                Box(modifier = Modifier.padding(end = 40.dp)) { beside() }
            }
            ShelfClock(nowMinute = nowMinute, hourSize = 44, minuteSize = 34, color = HomeStyle.Ink)
        }
        Box(modifier = Modifier.padding(top = 20.dp).height(72.dp).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            if (titleContent != null) {
                titleContent()
            } else if (title != null) {
                Text(
                    text = title,
                    fontSize = 56.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.02).em,
                    color = HomeStyle.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(modifier = Modifier.padding(top = 8.dp).height(26.dp).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            if (lineContent != null) {
                lineContent()
            } else if (line != null) {
                HomeCaps(line, HomeStyle.Soft, 17.sp)
            }
        }
    }
}

/** The key hints along the bottom of every home-look screen: one line of capitals, the same gap between each. */
@Composable
fun HomeHintLine(hints: List<String>, modifier: Modifier = Modifier, color: Color = HomeStyle.Dim) {
    Row(
        modifier = modifier.fillMaxWidth().height(HomeFrame.HintLine),
        horizontalArrangement = Arrangement.spacedBy(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        hints.forEach { HomeCaps(it, color, 13.sp) }
    }
}
