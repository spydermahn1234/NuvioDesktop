// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioAlertDialog
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.TextButton
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPalette
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.music.PinEditField
import com.nuvio.app.features.music.booklet.cutAtSentence
import com.nuvio.app.features.music.library.cutLength
import com.nuvio.app.features.music.library.isPinChange

/*
 * fork:fanart-look - "All the details" of an album or an artist (Nick, Dec 23 2026: "do all details in music"): what the
 * page of before had in three panels of cards and tabs. One flat page: a line of words, the name, a list at the left and
 * what the row in focus is about at the right. Left and Right go along the words, Up and Down along the rows, OK does the
 * row, OK held is its menu. Nothing here changes size or place with what is in it. The words of an album are in
 * FanartMusicAlbumDetails.kt, those of an artist in FanartMusicArtistDetails.kt.
 */

/** One row: OK is [run], OK held is [hold] (the page's own menu when it has none). */
internal class DetailRow(val line: MusicLine, val hold: (() -> Unit)? = null, val run: () -> Unit)

/** What the page that is open can do; the page fills it in, the keys read it. */
internal class MusicDetailPage {
    var words = 0
    var rows: List<DetailRow> = emptyList()
    var retry: (() -> Unit)? = null
}

/** Text the person writes over what the AI or Wikipedia wrote. */
internal class MusicWriting(val title: String, val text: String, val onSave: (String) -> Unit)

/** The place of a details page, and what draws it. */
internal class DetailUi(val place: MusicPlace.Details, val state: FanartMusicState, val page: MusicDetailPage, val palette: FanartPalette, val lit: Boolean) {
    val lens: Int get() = state.detailLens(place)
    fun index(rows: Int): Int = FanartRules.clamp(state.detailRow(place), rows)
}

/** The pure part of the details pages; tested in FanartMusicDetailsTest. */
internal object FanartDetailRules {
    val ALBUM = listOf("Record", "Songs", "You", "Cut to fit", "Sound", "Lineage", "People")
    val ARTIST = listOf("About", "Songs", "Records", "Career", "Similar")

    const val RECORD = 0
    const val SONGS = 1
    const val YOU = 2
    const val CUT = 3
    const val SOUND = 4
    const val LINEAGE = 5
    const val PEOPLE = 6

    /**
     * [text] in pages of at most [max] characters, each ending at a sentence where one ends in its second half. Nothing is
     * left out: a very long text is only more pages.
     */
    fun pages(text: String, max: Int = PAGE): List<String> {
        val out = ArrayList<String>()
        var page = StringBuilder()
        fun turn() {
            if (page.isNotBlank()) out += page.toString().trim()
            page = StringBuilder()
        }
        for (paragraph in text.split(Regex("""\n\s*\n|\n""")).map { it.replace(Regex("""\s+"""), " ").trim() }.filter { it.isNotEmpty() }) {
            var rest = paragraph
            while (rest.isNotEmpty()) {
                // A paragraph break costs about a line.
                val room = max - page.length - if (page.isEmpty()) 0 else BREAK
                if (rest.length <= room) {
                    if (page.isNotEmpty()) page.append("\n\n")
                    page.append(rest)
                    rest = ""
                } else {
                    val at = if (room <= 0) 0 else sentenceEnd(rest, room)
                    // Too little fits to be worth starting here: it goes to a page of its own.
                    if (at == 0 && page.isNotEmpty()) turn() else {
                        val cut = if (at > 0) at else rest.lastIndexOf(' ', max).takeIf { it > 0 } ?: max
                        if (page.isNotEmpty()) page.append("\n\n")
                        page.append(rest.take(cut).trim())
                        rest = rest.drop(cut).trim()
                        turn()
                    }
                }
            }
        }
        turn()
        return out
    }

    /** Where the last sentence that fits in [room] ends; 0 when that is in the first half. */
    private fun sentenceEnd(text: String, room: Int): Int {
        for (i in minOf(room, text.length) - 1 downTo room / 2) {
            if (text[i] in ".!?" && (i + 1 >= text.length || text[i + 1] == ' ')) return i + 1
        }
        return 0
    }

    const val PAGE = 640
    private const val BREAK = 50

    /** "1 song", "4 songs" and the like, "none" for nothing. */
    fun songs(n: Int): String = if (n == 0) "none" else FanartMusicRules.count(n, "song")

    /** A length as the look writes it: "34.17", "1.02.30". */
    fun length(seconds: Int): String = cutLength(seconds).replace(':', '.')

    /** How far a record is from the album: "18 years before", "1 year after". */
    fun gap(album: Int, record: Int): String = when {
        record == album -> "the same year"
        record < album -> "${FanartMusicRules.count(album - record, "year")} before"
        else -> "${FanartMusicRules.count(record - album, "year")} after"
    }

    /**
     * Where the names on the sound map go: beside their dot, on the side with room, and not over a name already placed.
     * [points] are (x, y) in 0..1 with y down; the result is each name's side (true: right of its dot), null: no room, so
     * no name until it is in focus. [order] is who goes first.
     */
    fun mapNames(points: List<Pair<Float, Float>?>, order: List<Int>, width: Float, height: Float, name: Float, line: Float): List<Boolean?> {
        class Taken(val left: Float, val top: Float)
        val taken = ArrayList<Taken>()
        val out = arrayOfNulls<Boolean>(points.size)
        for (i in (order + points.indices).distinct()) {
            val (px, py) = points.getOrNull(i) ?: continue
            val x = px * width
            val y = py * height
            for (right in if (x < width * 0.6f) listOf(true, false) else listOf(false, true)) {
                val left = if (right) x + GAP else x - GAP - name
                if (left < 0f || left + name > width) continue
                if (taken.any { left < it.left + name && it.left < left + name && kotlin.math.abs(it.top - y) < line }) continue
                taken += Taken(left, y)
                out[i] = right
                break
            }
        }
        return out.toList()
    }

    private const val GAP = 24f
}

/** The words, the name and its facts: the same on every details page. */
@Composable
internal fun DetailHead(ui: DetailUi, words: List<String>, title: String, facts: List<String>, onWord: (Int) -> Unit) {
    val ink = ui.palette.text
    MusicWords(words, ui.lens, ink, shadow = false, onWord = onWord, modifier = Modifier.offset(60.dp, 54.dp))
    Row(Modifier.offset(60.dp, 136.dp).width(1800.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        val size = FanartRules.titleSize(title, 104).coerceIn(44, 104)
        FanartText(title, size, FontWeight.Black, ink, Modifier.alignByBaseline().widthIn(max = 1240.dp))
        FanartFacts(facts, 36, FontWeight.Light, ink, Modifier.alignByBaseline(), lead = true)
    }
}

/** The list at the left and [right] at its side; fills in what the keys do. [empty] is said when there are no rows. */
@Composable
internal fun DetailBody(ui: DetailUi, rows: List<DetailRow>, empty: String = "", right: @Composable BoxScope.(Int) -> Unit) {
    val index = ui.index(rows.size)
    SideEffect {
        if (ui.lit) {
            ui.page.rows = rows
            ui.page.retry = null
        }
    }
    MusicLines(
        rows.map { it.line }, index, resetKey = ui.lens, ink = ui.palette.text, width = 1000, rowHeight = 74, rows = 8, thin = 40, heavy = 54,
        onLine = { i -> if (i == index) rows.getOrNull(i)?.run?.invoke() else ui.state.setDetailRow(ui.place, i) },
        onLineSecondary = { i -> ui.state.setDetailRow(ui.place, i); rows.getOrNull(i)?.hold?.invoke() },
        modifier = Modifier.offset(0.dp, 300.dp),
    )
    if (rows.isEmpty()) FanartText(empty, 40, FontWeight.ExtraLight, ui.palette.text, Modifier.offset(60.dp, 314.dp).width(860.dp), maxLines = 4, lineHeight = 1.35f)
    Box(Modifier.offset(1080.dp, 312.dp).size(780.dp, 580.dp).clipToBounds()) { right(index) }
}

/** A text, cut at a sentence to what [lines] hold. */
@Composable
internal fun DetailText(text: String, palette: FanartPalette, modifier: Modifier = Modifier, lines: Int = 7, weight: FontWeight = FontWeight.Light) {
    FanartText(cutAtSentence(text, lines * 44), 34, weight, palette.text, modifier.width(780.dp), maxLines = lines, lineHeight = 1.36f)
}

/** Names and what they are, one under the other: a light name, a heavy value. */
@Composable
internal fun DetailFacts(facts: List<Pair<String, String>>, palette: FanartPalette, modifier: Modifier = Modifier) {
    Column(modifier.width(780.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        facts.forEach { (name, value) ->
            Row {
                FanartText(name, 32, FontWeight.Light, palette.text, Modifier.width(270.dp))
                FanartText(value, 32, FontWeight.Black, palette.text, Modifier.width(510.dp))
            }
        }
    }
}

/** A cover beside the list, always the same square. */
@Composable
internal fun DetailCover(url: String?, palette: FanartPalette, modifier: Modifier = Modifier) {
    Box(modifier.size(320.dp).background(palette.text.copy(alpha = 0.12f))) {
        if (url != null) Crossfade(url, animationSpec = tween(FanartMotion.FADE_MS), label = "detailCover") {
            NuvioAsyncImage(FanartMusicRules.sized(it, 480f), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

/** The person's own words, typed on a keyboard: Escape leaves them, Ctrl and Enter keep them. */
@Composable
internal fun MusicWritingDialog(of: MusicWriting, onDone: () -> Unit) {
    var text by remember(of) { mutableStateOf(of.text) }
    fun save() {
        if (isPinChange(of.text, text)) of.onSave(text)
        onDone()
    }
    NuvioAlertDialog(
        onDismissRequest = onDone,
        title = { Text(of.title) },
        text = { PinEditField(text, { text = it }, FanartInk.Accent, onSave = ::save, onCancel = onDone, modifier = Modifier.fillMaxWidth().height(260.dp)) },
        confirmButton = { TextButton(onClick = ::save) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
        maxWidth = 860.dp,
    )
}

/** A text to read from start to end, a page at a time. */
@Composable
internal fun FanartReader(place: MusicPlace.Read, page: Int, palette: FanartPalette, modifier: Modifier = Modifier) {
    val pages = place.pages
    Box(modifier) {
        MusicHead(place.title, listOfNotNull(place.source, if (pages.size > 1) "${page + 1} of ${pages.size}" else null), palette.text, shadow = false)
        Crossfade(page, animationSpec = tween(FanartMotion.FADE_MS), label = "readerPage") { at ->
            FanartText(
                pages.getOrNull(at).orEmpty(), 42, FontWeight.Light, palette.text,
                Modifier.offset(260.dp, 200.dp).width(1400.dp), maxLines = 12, lineHeight = 1.4f,
            )
        }
    }
}
