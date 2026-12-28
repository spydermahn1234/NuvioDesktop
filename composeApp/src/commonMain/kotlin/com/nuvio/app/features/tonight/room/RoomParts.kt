// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight.room

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.secondaryClick
import com.nuvio.app.features.curator.CURATOR_COLUMN
import com.nuvio.app.features.curator.CURATOR_X
import com.nuvio.app.features.curator.rememberFit
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.rememberFanartGlide
import com.nuvio.app.features.tonight.TonightTitle

/** A word at the foot. */
internal class RoomWord(val id: String, val label: String, val run: () -> Unit)

/** A line of a page: a thing to do, a value to change, or (on a page of titles) a title. */
internal class RoomRow(
    val id: String,
    val label: String,
    val value: String? = null,
    val title: TonightTitle? = null,
    val facts: List<String> = emptyList(),
    /** Said at the foot of the page while the row is in focus; under the title on a page of titles. */
    val help: String = "",
    val faint: Boolean = false,
    /** On a page of titles: what is large in focus where that is not the name. The label is not said over it then. */
    val big: String? = null,
    /** Left and Right change it. */
    val step: ((Int) -> Unit)? = null,
    val ok: (() -> Unit)? = null,
)

/** One page, said in words. The same few things are on all of them, each in one place. */
internal class RoomPage(
    val over: List<String> = emptyList(),
    val big: String = "",
    val facts: List<String> = emptyList(),
    val text: String = "",
    val rows: List<RoomRow> = emptyList(),
    /** Lines that are only read. */
    val lines: List<Pair<String, String>> = emptyList(),
    val words: List<RoomWord>,
    /** The rows are titles: the one in focus is open, Up and Down are the titles, and Left and Right always the words. */
    val titles: Boolean = false,
    /** Up and Down are the rows and Left and Right the words, as on a page of titles, but the rows are plain. */
    val both: Boolean = titles,
    /** The words have the keys when it opens. */
    val footFirst: Boolean = rows.isEmpty(),
    /** The row in focus when it opens. */
    val firstRow: String? = null,
    /** What stands behind it. */
    val art: TonightTitle? = null,
    /** How far down it begins. */
    val drop: Int = 0,
)

/** fork:read-the-room - where the rows of a list stand. Pure; tested in RoomScreenRulesTest. */
internal object RoomLines {
    const val PITCH = 88
    const val TITLE_PITCH = 92
    /** The room that the title in focus takes besides its own line. */
    const val OPENED = 232
    /** The same where no line stands under its facts. */
    const val OPENED_SHORT = 186

    fun opened(rows: List<RoomRow>): Int = if (rows.any { it.help.isNotEmpty() }) OPENED else OPENED_SHORT

    /** The row at the top, so that the one in focus and the one after it are in sight. */
    fun top(index: Int, size: Int, seen: Int): Int = (index - seen + 2).coerceIn(0, (size - seen).coerceAtLeast(0))

    /** Room over row [line] with the rows opened as [position] says. */
    fun above(line: Float, position: Float, pitch: Int, opened: Int): Float {
        var y = line * pitch
        if (opened == 0) return y
        val low = position.toInt()
        for (k in low..low + 1) if (k < line) y += FanartRules.focus(k, position) * opened * (line - k).coerceIn(0f, 1f)
        return y
    }
}

/** The large thing of the page on one line; a long name on two smaller ones, in the same room. */
@Composable
internal fun RoomBig(text: String, large: Int, modifier: Modifier = Modifier) {
    val one = rememberFit(text, large, CURATOR_COLUMN, 1)
    val two = one <= large / 2
    Box(modifier.width(CURATOR_COLUMN.dp)) {
        FanartText(text, if (two) large / 2 else one, FontWeight.Black, FanartInk.Light, shadow = true, maxLines = if (two) 2 else 1, lineHeight = if (two) 1.02f else 1.12f)
    }
}

/** The rows. One number moves them all, so a held key is one movement. [still]: nothing glides. */
@Composable
internal fun RoomRows(
    rows: List<RoomRow>, index: Int, position: State<Float>, lit: Boolean, titles: Boolean, seen: Int, resetKey: Any?, still: Boolean,
    onRow: (Int) -> Unit, onHold: (Int) -> Unit, modifier: Modifier = Modifier,
    /** How wide the words under a title may be. */
    helpWide: Int = CURATOR_COLUMN,
) {
    val click by rememberUpdatedState(onRow)
    val second by rememberUpdatedState(onHold)
    val wanted = RoomLines.top(index, rows.size, seen).toFloat()
    val glide = rememberFanartGlide(wanted, resetKey = resetKey)
    val jump = rememberUpdatedState(wanted)
    val top: State<Float> = if (still) jump else glide
    val pitch = if (titles) RoomLines.TITLE_PITCH else RoomLines.PITCH
    val opened = if (titles) RoomLines.opened(rows) else 0
    Box(modifier) {
        rows.forEachIndexed { i, row ->
            key(row.id) {
                val f = { if (lit || titles) FanartRules.focus(i, position.value) else 0f }
                Box(
                    Modifier.offset(x = CURATOR_X.dp).graphicsLayer {
                        val p = position.value
                        translationY = (RoomLines.above(i.toFloat(), p, pitch, opened) - RoomLines.above(top.value, p, pitch, opened)).dp.toPx()
                        val out = i - top.value
                        alpha = (if (out < 0f) 1f + out * 2f else if (out > seen - 1f) 1f - (out - seen + 1f) * 2f else 1f).coerceIn(0f, 1f) * (if (row.faint) 0.5f else 1f)
                    }.secondaryClick { second(i) }.pointerInput(i) { detectTapGestures { click(i) } },
                ) {
                    // At rest: one thin line.
                    Row(Modifier.graphicsLayer { alpha = 1f - FanartRules.swap(f()) }, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        RoomLine(row.label, row.title?.name ?: row.value, 52, FontWeight.Light)
                    }
                    if (titles) Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).graphicsLayer { alpha = FanartRules.swap(f()) }) {
                        FanartText(if (row.big == null) row.label else "", 44, FontWeight.Light, FanartInk.Light, shadow = true)
                        RoomBig(row.big ?: row.title?.name ?: row.value.orEmpty(), 124, Modifier.offset(y = (-4).dp))
                        FanartFacts(row.facts, 38, FontWeight.SemiBold, FanartInk.Light, shadow = true)
                        if (row.help.isNotEmpty()) FanartText(row.help, 34, FontWeight.Light, FanartInk.Light, Modifier.offset(y = 6.dp).width(helpWide.dp), shadow = true)
                    } else Row(Modifier.offset(y = (-12).dp).graphicsLayer { alpha = FanartRules.swap(f()) }, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        FanartText(row.label, if (row.label.length <= 19) 72 else 60, FontWeight.Black, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
                        if (row.value != null) {
                            FanartText(if (row.step != null) "‹" else "/", 52, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                            FanartText(row.value, 52, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline().widthIn(max = 640.dp), shadow = true)
                            if (row.step != null) FanartText("›", 52, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.RoomLine(label: String, value: String?, size: Int, weight: FontWeight) {
    FanartText(label, size, weight, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
    if (value != null) {
        FanartText("/", size, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
        FanartText(value, size, weight, FanartInk.Light, Modifier.alignByBaseline().widthIn(max = 760.dp), shadow = true)
    }
}
