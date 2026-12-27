package com.nuvio.app.features.premiere
// FORK (Spyder): the page of Explore ending, the Director's notebook and Catch-up (fork:film-guide, fork:catch-up). See CLAUDE.md.

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.tonight.TonightClock
import kotlinx.coroutines.delay

/** Where you are: a heavy word, the slash, and the title; and the clock. */
@Composable
internal fun BoxScope.StoryTop(place: String, title: String) {
    Row(Modifier.offset(60.dp, 40.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        FanartText(place, 44, FontWeight.Black, FanartInk.Light, shadow = true)
        FanartText("/", 44, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
        FanartText(title, 44, FontWeight.Light, FanartInk.Light, Modifier.widthIn(max = 1_100.dp), shadow = true)
    }
    var minute by remember { mutableIntStateOf(TonightClock.now().minuteOfDay) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            minute = TonightClock.now().minuteOfDay
        }
    }
    FanartClock(minute, FanartInk.Light, Modifier.align(Alignment.TopEnd).padding(top = 30.dp, end = 60.dp), shadow = true)
}

/** The small line, the one large thing, and the words under it. Its top never moves. */
@Composable
internal fun StoryWords(small: String, facts: List<String>, heading: String, width: Int, top: Int = 250, body: @Composable ColumnScope.() -> Unit) {
    val font = LocalFanartFont.current
    val measurer = rememberTextMeasurer()
    val clock = rememberCardClock(Unit)
    val (size, lines) = remember(heading, width, font) { StoryRules.heading(measurer.heavy(heading, font), width) }
    Column(Modifier.offset(60.dp, top.dp).width(width.dp)) {
        Row(Modifier.rises(clock, 0, dy = 20f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            FanartText(small, 40, FontWeight.Black, FanartInk.Light, shadow = true)
            facts.forEach {
                FanartText("/", 40, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                FanartText(it, 40, FontWeight.Light, FanartInk.Light, shadow = true)
            }
        }
        FanartText(heading, size, FontWeight.Black, FanartInk.Light, Modifier.padding(top = 10.dp, bottom = 22.dp).rises(clock, 60, dy = 40f), shadow = true, maxLines = lines, lineHeight = 1.06f)
        Column(Modifier.rises(clock, 180, dy = 40f), content = body)
    }
}

@Composable
internal fun StoryText(text: String, size: Int, modifier: Modifier = Modifier, maxLines: Int = 4) {
    FanartText(text, size, FontWeight.Light, FanartInk.Light, modifier, shadow = true, maxLines = maxLines, lineHeight = 1.24f)
}

/** What can be done, as words with slashes between them. The one with the keys is heavy; null: none has them. Long ones go on two lines. */
@Composable
internal fun StoryActions(words: List<String>, focus: Int?, onWord: (Int) -> Unit, width: Int, modifier: Modifier = Modifier, most: Int = 58, lead: String? = null) {
    val font = LocalFanartFont.current
    val measurer = rememberTextMeasurer()
    val pick by rememberUpdatedState(onWord)
    val (size, rows) = remember(words, width, font, most) { StoryRules.actions(words.map { measurer.heavy(it, font) }, if (lead == null) width else width - most, most) }
    Column(modifier.width(width.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy((size * StoryRules.GAP).dp)) {
                if (lead != null && row.first() == 0) FanartText(lead, (size * 0.9f).toInt(), FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
                row.forEach { i ->
                    if (i != row.first()) FanartText("/", size, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                    val on = i == focus
                    Box(Modifier.alignByBaseline().pointerInput(i, words) { detectTapGestures { pick(i) } }) {
                        FanartText(words[i], if (on) size else (size * 0.9f).toInt(), if (on) FontWeight.Black else FontWeight.Light, FanartInk.Light, shadow = true)
                    }
                }
            }
        }
    }
}

/** How wide [text] is in the heavy weight at 100. */
private fun TextMeasurer.heavy(text: String, font: FontFamily): Float =
    measure(text, TextStyle(fontFamily = font, fontWeight = FontWeight.Black, fontSize = 100.sp, letterSpacing = (-2.2f).sp), maxLines = 1, softWrap = false).size.width.toFloat()

internal object StoryRules {
    const val GAP = 0.36f
    private const val SMALLEST = 42
    /** A thin word at nine tenths, against the same one heavy. */
    private const val THIN = 0.86f
    private const val HEADING = 124
    private const val HEADING_ONE_LINE = 84

    /** Size and lines of a heading that is [wide] at 100: one line as long as that is large enough. */
    fun heading(wide: Float, width: Int): Pair<Int, Int> {
        val one = (width / wide.coerceAtLeast(1f) * 100f).toInt()
        if (one >= HEADING_ONE_LINE) return one.coerceAtMost(HEADING) to 1
        // Two lines break at a word, so they are never quite full.
        return (one * 1.6f).toInt().coerceIn(44, HEADING_ONE_LINE) to 2
    }

    /** Size and lines for words as wide as [wide] at 100, whichever of them is heavy. */
    fun actions(wide: List<Float>, width: Int, most: Int): Pair<Int, List<List<Int>>> {
        // One word is heavy, the rest are thin and a little smaller; a slash and its two gaps stand between them.
        fun need(size: Int, of: List<Int>) = (of.sumOf { wide[it] * THIN.toDouble() } + of.maxOf { wide[it] } * (1 - THIN)) * size / 100 + (of.size - 1) * size * (2 * GAP + 0.38)
        val all = wide.indices.toList()
        if (all.isEmpty()) return most to emptyList()
        (most downTo SMALLEST).firstOrNull { need(it, all) <= width }?.let { return it to listOf(all) }
        val rows = mutableListOf(mutableListOf<Int>())
        for (i in all) {
            if (rows.last().isNotEmpty() && need(SMALLEST, rows.last() + i) > width) rows += mutableListOf<Int>()
            rows.last() += i
        }
        return SMALLEST to rows
    }

    /** Four short lines at most, whatever there is to say. */
    fun textSize(length: Int, width: Int): Int = listOf(52, 48, 44, 40).firstOrNull { length * it * 0.52f <= width * 3.5f } ?: 36
}
