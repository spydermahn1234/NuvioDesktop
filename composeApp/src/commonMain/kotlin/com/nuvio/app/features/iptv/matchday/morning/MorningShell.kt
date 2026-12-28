// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.TabBackHandler
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.curator.CURATOR_COLUMN
import com.nuvio.app.features.curator.CURATOR_X
import com.nuvio.app.features.curator.CuratorBig
import com.nuvio.app.features.curator.CuratorWords
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.fanart.rememberFanartGlide
import com.nuvio.app.features.iptv.matchday.MatchdayPitch
import com.nuvio.app.features.iptv.matchday.MatchdayStats
import com.nuvio.app.features.iptv.matchday.matchdayPicture
import com.nuvio.app.features.tonight.TonightCrumbs
import com.nuvio.app.features.tonight.TonightKey
import com.nuvio.app.features.tonight.tonightKeysWithHold
import com.nuvio.app.features.tonight.wheelSteps
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.playfair_extrabold
import org.jetbrains.compose.resources.Font

private const val ROW_PITCH = 78
/** What an opened row needs under itself. */
private const val ROW_OPEN = 54

/** The magazine's one exception to the look's type: its large words are set in Playfair Display. All else is Inter. */
@Composable
private fun morningFont(): FontFamily = FontFamily(Font(Res.font.playfair_extrabold, FontWeight.Black))

/** fork:morning-after - one page on the screen: its picture evenly darkened, its words, and the one root that owns every key. */
@Composable
internal fun MorningShell(
    shown: MorningShown, here: MorningHere, modifier: Modifier, onWord: (Int) -> Unit, onRow: (Int) -> Unit, onContents: (Int) -> Unit, onStep: (Int) -> Unit, onBack: () -> Unit, onHome: () -> Unit, onKey: (TonightKey) -> Unit,
) {
    remember { FanartSettingsRepository.ensureLoaded() }
    val settings by FanartSettingsRepository.state.collectAsStateWithLifecycle()
    val page = shown.page
    var art by remember { mutableStateOf<Pair<MorningArt, ImageBitmap>?>(null) }
    LaunchedEffect(page.art) { if (art?.first != page.art) matchdayPicture(page.art.file)?.let { art = page.art to it } }
    val busy = page.pitch != null || page.stats.isNotEmpty() || page.season != null || page.rows.isNotEmpty() || shown.contents.isNotEmpty()
    val bright by animateFloatAsState(if (art == null) 0f else FanartRules.brightness(art?.first?.level, settings.brightness) * (if (busy) 0.45f else 1f), tween(if (here.still) 0 else 500), label = "morningBright")

    val root = remember { FocusRequester() }
    LaunchedEffect(here.covered) {
        if (here.covered) return@LaunchedEffect
        repeat(50) {
            if (root.requestFocusLogged()) return@LaunchedEffect
            delay(40)
        }
    }
    // Back from a mouse or by voice does not come as a key.
    TabBackHandler(enabled = !here.covered, onBack = onBack)

    BoxWithConstraints(
        modifier.fillMaxSize().background(FanartInk.Dark).keyLayer("MorningAfter", active = true) { root.requestFocusLogged() }.focusRequester(root).focusable()
            .wheelSteps(onStep).tonightKeysWithHold(onHoldOk = {}) { key -> onKey(key); true },
    ) {
        val unit = with(LocalDensity.current) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height = (with(LocalDensity.current) { maxHeight.toPx() } / unit).dp
        val serif = morningFont()
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                Crossfade(art, Modifier.fillMaxSize(), tween(if (here.still) 0 else FanartMotion.ART_FADE_MS), label = "morningArt") { a ->
                    if (a != null) Image(a.second, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
                }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))
                // The words of two pages never stand over one another: a page is there at once, and only its picture fades.
                key(shown.id, shown.issue.isEmpty()) { Words(shown, page, serif, here, height.value.toInt(), onRow, onContents) }

                if (shown.help.isNotEmpty()) FanartText(shown.help, 34, FontWeight.Light, FanartInk.Light, Modifier.offset(CURATOR_X.dp, height - 246.dp).width(1_500.dp), shadow = true, maxLines = 2, lineHeight = 1.2f)
                CuratorWords(shown.words.map { it.label }, shown.word, shown.word >= 0, onWord, Modifier.offset(CURATOR_X.dp, height - 142.dp))
                TonightCrumbs(shown.crumb, onWord = { if (it == 0) onHome() })
                Row(Modifier.align(Alignment.TopEnd).padding(top = 60.dp, end = 300.dp)) { FanartFacts(shown.issue, 36, FontWeight.SemiBold, FanartInk.Light, shadow = true) }
                val minute = Instant.ofEpochMilli(here.now).atZone(here.zone).let { it.hour * 60 + it.minute }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) { FanartClock(minute, FanartInk.Light, shadow = true) }
                Column(Modifier.align(Alignment.BottomEnd).padding(end = 60.dp, bottom = 34.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    shown.count?.let { FanartText(it, 32, FontWeight.SemiBold, FanartInk.Light, shadow = true) }
                    page.source?.let { FanartFacts(listOf("Source", it), 26, FontWeight.Light, FanartInk.Light, shadow = true) }
                }
            }
        }
    }
}

@Composable
private fun Words(shown: MorningShown, page: MorningPage, serif: FontFamily, here: MorningHere, height: Int, onRow: (Int) -> Unit, onContents: (Int) -> Unit) {
    val listed = page.rows.isNotEmpty() || shown.contents.isNotEmpty()
    Column(Modifier.offset(CURATOR_X.dp, (if (listed) 150 else 200).dp).width(CURATOR_COLUMN.dp)) {
        if (page.over.isNotEmpty()) FanartFacts(page.over, 38, FontWeight.SemiBold, FanartInk.Light, shadow = true)
        CompositionLocalProvider(LocalFanartFont provides serif) { CuratorBig(page.big, page.large, CURATOR_COLUMN, Modifier.padding(top = 6.dp)) }
        if (page.facts.isNotEmpty()) FanartFacts(page.facts, 46, FontWeight.SemiBold, FanartInk.Light, Modifier.padding(top = 18.dp), shadow = true)
        if (page.text.isNotEmpty()) FanartText(page.text, 40, FontWeight.Light, FanartInk.Light, Modifier.padding(top = 20.dp).width((CURATOR_COLUMN - 60).dp), shadow = true, maxLines = 8, lineHeight = 1.28f)
        if (page.lines.isNotEmpty()) Column(Modifier.padding(top = 26.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            page.lines.forEach { (label, value) ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    FanartText(label, 38, FontWeight.SemiBold, FanartInk.Light, Modifier.widthIn(max = 600.dp), shadow = true)
                    FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                    FanartText(value, 38, FontWeight.Light, FanartInk.Light, Modifier.widthIn(max = 800.dp), shadow = true, maxLines = 3, lineHeight = 1.2f)
                }
            }
        }
        if (page.end.isNotEmpty()) FanartFacts(page.end, 38, FontWeight.SemiBold, FanartInk.Light, Modifier.padding(top = 30.dp), shadow = true)
    }
    val top = 390
    if (shown.contents.isNotEmpty()) Contents(shown.contents, shown.at, onContents, Modifier.offset(y = top.dp))
    if (page.rows.isNotEmpty()) Rows(shown, page.rows, ((height - 240 - top) / ROW_PITCH).coerceIn(2, 9), here.still, onRow, Modifier.offset(CURATOR_X.dp, top.dp))
    page.pitch?.let { MatchdayPitch(it, Modifier.offset(1230.dp, 190.dp).size(590.dp, 650.dp)) }
    if (page.pitch == null && page.stats.isNotEmpty()) MatchdayStats(page.stats, page.sides, Modifier.offset(1160.dp, 260.dp).width(640.dp))
    page.season?.let { Points(it, here, Modifier.offset(1160.dp, 300.dp).size(640.dp, 460.dp)) }
}

/** Two columns. The number is where it stands in this issue; the chapter itself is known by its name. */
@Composable
private fun Contents(titles: List<String>, at: Int, onTitle: (Int) -> Unit, modifier: Modifier) {
    val click by rememberUpdatedState(onTitle)
    val half = (titles.size + 1) / 2
    Box(modifier) {
        titles.forEachIndexed { i, title ->
            val on = i == at
            Row(
                Modifier.offset((CURATOR_X + if (i < half) 0 else 880).dp, ((i % half) * 74 - if (on) 8 else 0).dp).pointerInput(i) { detectTapGestures { click(i) } }, horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                FanartText("%02d".format(i + 1), 40, FontWeight.SemiBold, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
                FanartText("/", 40, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                FanartText(title, if (on) 56 else 46, if (on) FontWeight.Black else FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
            }
        }
    }
}

@Composable
private fun Rows(shown: MorningShown, rows: List<MorningRow>, seen: Int, still: Boolean, onRow: (Int) -> Unit, modifier: Modifier) {
    val click by rememberUpdatedState(onRow)
    val wanted = (shown.row - seen + 2).coerceIn(0, (rows.size - seen).coerceAtLeast(0)).toFloat()
    val glide = rememberFanartGlide(wanted)
    val jump = rememberUpdatedState(wanted)
    val top = if (still) jump else glide
    val openAt = rows.indexOfFirst { it.id == shown.opened }
    Box(modifier) {
        rows.forEachIndexed { i, row ->
            key(row.id) {
                val on = shown.inRows && i == shown.row
                val down = if (openAt in 0 until i) ROW_OPEN else 0
                Column(
                    Modifier.graphicsLayer {
                        val out = i - top.value
                        translationY = (out * ROW_PITCH + down).dp.toPx()
                        alpha = (if (out < 0f) 1f + out * 2f else if (out > seen - 1f) 1f - (out - seen + 1f) * 2f else 1f).coerceIn(0f, 1f)
                    }.pointerInput(i) { detectTapGestures { click(i) } },
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        FanartText(row.label, if (on) 52 else 44, if (on) FontWeight.Black else FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline().widthIn(max = 1_300.dp), shadow = true)
                        if (row.value.isNotEmpty()) {
                            FanartText(if (row.step != null) "‹" else "/", 42, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                            FanartText(row.value, 42, if (on) FontWeight.SemiBold else FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline().widthIn(max = 1_100.dp), shadow = true)
                            if (row.step != null) FanartText("›", 42, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                        }
                    }
                    if (i == openAt && row.more != null) FanartText(row.more, 34, FontWeight.Light, FanartInk.Light, Modifier.padding(start = 4.dp, top = 4.dp), shadow = true)
                }
            }
        }
    }
}

/** The points after each match. Every value is printed too, and the page says them in a sentence. */
@Composable
private fun Points(season: MorningSeason, here: MorningHere, modifier: Modifier) {
    val p = season.points
    val most = p.last().total.coerceAtLeast(1)
    val day = remember { DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH) }
    Box(modifier) {
        val step = 640f / p.size
        fun x(i: Int) = step * i + step / 2
        fun y(v: Int) = 60f + 300f * (1f - v / most.toFloat())
        Canvas(Modifier.fillMaxSize()) {
            val s = size.width / 640f
            drawRect(FanartInk.Light.copy(alpha = 0.4f), Offset(0f, 360f * s), Size(size.width, 3f * s))
            p.zipWithNext().forEachIndexed { i, (a, b) -> drawLine(FanartInk.Light.copy(alpha = 0.7f), Offset(x(i) * s, y(a.total) * s), Offset(x(i + 1) * s, y(b.total) * s), 5f * s) }
            p.forEachIndexed { i, v -> drawCircle(FanartInk.Accent, 11f * s, Offset(x(i) * s, y(v.total) * s)) }
        }
        val each = if (p.size <= 5) 1 else (p.size + 4) / 5
        p.forEachIndexed { i, v ->
            if ((p.lastIndex - i) % each != 0) return@forEachIndexed
            Box(Modifier.offset((x(i) - 80).dp, (y(v.total) - 72).dp).width(160.dp), contentAlignment = Alignment.Center) { FanartText("${v.total}", 42, FontWeight.Black, FanartInk.Light, shadow = true) }
            Box(Modifier.offset((x(i) - 90).dp, 376.dp).width(180.dp), contentAlignment = Alignment.Center) { FanartText(Instant.ofEpochMilli(v.start).atZone(here.zone).format(day), 28, FontWeight.Light, FanartInk.Light, shadow = true) }
        }
    }
}
