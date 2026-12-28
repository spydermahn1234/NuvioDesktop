// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.tonight.TonightCrumbs
import com.nuvio.app.features.tonight.TonightKey
import com.nuvio.app.features.tonight.room.RoomRows
import com.nuvio.app.features.tonight.tonightKeysWithHold
import com.nuvio.app.features.tonight.wheelSteps
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * The three pictures of the design. They are of nobody in particular; Old Trafford is only behind a match that is played at home. [level]: how bright each is under
 * the words, as [ShelfToneRules] reads it; they never change, so it is not read again. They are read from the app itself and not by the image loader: that one opens
 * nothing inside a jar on Windows, so the pages were black in the installed app and right in every test.
 */
internal enum class MatchdayArt(private val file: String, val level: Float) {
    Stadium("stadium", 0.013f), Player("player", 0.017f), Duel("duel", 0.087f);

    suspend fun load(): ImageBitmap? = matchdayPicture("matchday/$file")
}

/** One of the app's own pictures, by its name under files/. Also The Morning After's. */
internal suspend fun matchdayPicture(name: String): ImageBitmap? = try {
    withContext(Dispatchers.Default) { Res.readBytes("files/$name.jpg").decodeToImageBitmap() }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Throwable) {
    null
}

/** How far down the first line of a page with rows stands. */
private const val ROWS_TOP = 400

/** fork:matchday - one page on the screen: its picture, its words, and the one root that owns every key. */
@Composable
internal fun MatchdayShell(
    shown: MatchdayPage, crumb: String, header: List<String>, row: Int, word: Int, foot: Boolean, help: String, place: MatchdayPlace, now: Long, zone: ZoneId, still: Boolean, covered: Boolean, modifier: Modifier,
    onRow: (Int) -> Unit, onWord: (Int) -> Unit, onStep: (Int) -> Unit, onHome: () -> Unit, onKey: (TonightKey) -> Unit,
) {
    remember { FanartSettingsRepository.ensureLoaded() }
    val settings by FanartSettingsRepository.state.collectAsStateWithLifecycle()
    val page = shown.page
    // The last picture stays until the next one is there.
    var art by remember { mutableStateOf<Pair<MatchdayArt, ImageBitmap>?>(null) }
    LaunchedEffect(shown.art) { if (art?.first != shown.art) shown.art.load()?.let { art = shown.art to it } }
    val drawn = shown.pitch != null || shown.stats.isNotEmpty()
    val bright by animateFloatAsState(
        if (art == null) 0f else FanartRules.brightness(art?.first?.level, settings.brightness) * (if (drawn || page.rows.isNotEmpty()) 0.45f else 1f), tween(if (still) 0 else 500), label = "matchdayBright",
    )

    val root = remember { FocusRequester() }
    LaunchedEffect(covered) {
        if (covered) return@LaunchedEffect
        repeat(20) {
            if (root.requestFocusLogged()) return@LaunchedEffect
            delay(40)
        }
    }

    BoxWithConstraints(
        modifier.fillMaxSize().background(FanartInk.Dark)
            .keyLayer("Matchday", active = true) { root.requestFocusLogged() }
            .focusRequester(root).focusable()
            .wheelSteps(onStep)
            .tonightKeysWithHold(onHoldOk = {}) { key -> onKey(key); true },
    ) {
        val unit = with(LocalDensity.current) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height = (with(LocalDensity.current) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                Crossfade(art, Modifier.fillMaxSize(), tween(if (still) 0 else FanartMotion.ART_FADE_MS), label = "matchdayArt") { a ->
                    if (a != null) Image(a.second, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
                }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))

                Column(Modifier.offset(CURATOR_X.dp, (if (page.rows.isEmpty()) 200 else 160).dp).width(CURATOR_COLUMN.dp)) {
                    if (page.over.isNotEmpty()) FanartFacts(page.over, 38, FontWeight.SemiBold, FanartInk.Light, shadow = true)
                    CuratorBig(page.big, shown.large, CURATOR_COLUMN, Modifier.padding(top = 10.dp))
                    if (page.facts.size == 1) FanartText(page.facts.first(), 46, FontWeight.SemiBold, FanartInk.Light, Modifier.padding(top = 14.dp), shadow = true, maxLines = 3)
                    else if (page.facts.isNotEmpty()) FanartFacts(page.facts, 46, FontWeight.SemiBold, FanartInk.Light, Modifier.padding(top = 14.dp), shadow = true)
                    if (page.text.isNotEmpty()) FanartText(page.text, 40, FontWeight.Light, FanartInk.Light, Modifier.padding(top = 18.dp).width((CURATOR_COLUMN - 60).dp), shadow = true, maxLines = 8, lineHeight = 1.25f)
                    if (page.lines.isNotEmpty()) Column(Modifier.padding(top = 26.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        page.lines.forEach { (label, value) ->
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                FanartText(label, 38, FontWeight.SemiBold, FanartInk.Light, Modifier.widthIn(max = 640.dp), shadow = true)
                                FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                                FanartText(value, 38, FontWeight.Light, FanartInk.Light, Modifier.widthIn(max = 700.dp), shadow = true)
                            }
                        }
                    }
                }
                if (page.rows.isNotEmpty()) {
                    val glide = rememberFanartPosition(row, place)
                    val jump: State<Float> = rememberUpdatedState(row.toFloat())
                    val seen = ((height.value.toInt() - 262 - ROWS_TOP) / 88).coerceIn(2, 9)
                    RoomRows(page.rows, row, if (still) jump else glide, lit = !foot, titles = false, seen = seen, resetKey = place, still = still, onRow = onRow, onHold = onRow, modifier = Modifier.offset(y = ROWS_TOP.dp))
                }
                shown.pitch?.let { MatchdayPitch(it, Modifier.offset(1230.dp, 190.dp).size(590.dp, 650.dp)) }
                if (shown.pitch == null && shown.stats.isNotEmpty()) MatchdayStats(shown.stats, shown.statSides, Modifier.offset(1160.dp, 280.dp).width(640.dp))

                if (help.isNotEmpty()) FanartText(help, 34, FontWeight.Light, FanartInk.Light, Modifier.offset(CURATOR_X.dp, height - 246.dp).width(1_700.dp), shadow = true, maxLines = 2, lineHeight = 1.2f)
                CuratorWords(page.words.map { it.label }, word, foot, onWord, Modifier.offset(CURATOR_X.dp, height - 142.dp))
                TonightCrumbs(listOf("Sport", crumb), onWord = { if (it == 0) onHome() })
                // The score is on every page, in one place, and never where the clock is.
                Row(Modifier.align(Alignment.TopEnd).padding(top = 60.dp, end = 300.dp).widthIn(max = 860.dp)) { FanartFacts(header, 36, FontWeight.SemiBold, FanartInk.Light, shadow = true) }
                val minute = Instant.ofEpochMilli(now).atZone(zone).let { it.hour * 60 + it.minute }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) { FanartClock(minute, FanartInk.Light, shadow = true) }
                // Whose words and numbers these are.
                shown.source?.let { Box(Modifier.align(Alignment.BottomEnd).padding(end = 60.dp, bottom = 34.dp)) { FanartFacts(listOf("Source", it), 26, FontWeight.Light, FanartInk.Light, shadow = true) } }
            }
        }
    }
}

/** The eleven from above, attacking upwards. The names are in the list at the left. */
@Composable
internal fun MatchdayPitch(lines: List<List<MatchdayPlayer>>, modifier: Modifier) {
    Box(modifier) {
        val ink = FanartInk.Light.copy(alpha = 0.55f)
        Canvas(Modifier.fillMaxSize()) {
            val s = Stroke(3f)
            fun box(x: Float, y: Float, w: Float, h: Float) = drawRect(ink, Offset(x * size.width, y * size.height), Size(w * size.width, h * size.height), style = s)
            box(0f, 0f, 1f, 1f)
            box(0.235f, 0f, 0.53f, 0.17f); box(0.38f, 0f, 0.24f, 0.065f)
            box(0.235f, 0.83f, 0.53f, 0.17f); box(0.38f, 0.935f, 0.24f, 0.065f)
            drawLine(ink, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3f)
            drawCircle(ink, size.width * 0.135f, Offset(size.width / 2, size.height / 2), style = s)
        }
        lines.forEachIndexed { i, line ->
            // The keeper on his line, and the others spread between their own box and the other one.
            val y = if (i == 0) 0.91f else 0.745f - (0.64f / (lines.size - 2).coerceAtLeast(1)) * (i - 1)
            line.forEachIndexed { k, p ->
                val x = if (line.size == 1) 0.5f else if (line.size == 2) 0.38f + 0.24f * k else if (line.size == 3) 0.26f + 0.24f * k else 0.14f + 0.72f / (line.size - 1) * k
                Box(
                    Modifier.offset((590 * x - 30).dp, (650 * y - 30).dp).size(60.dp).background(if (i == 0) FanartInk.Dark else FanartInk.Accent, CircleShape).border(4.dp, if (i == 0) FanartInk.Light else FanartInk.Accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { FanartText(p.number, 28, FontWeight.Black, if (i == 0) FanartInk.Light else FanartInk.Dark) }
            }
        }
    }
}

/** The two sides of each number, and a line cut where one ends. */
@Composable
internal fun MatchdayStats(stats: List<MatchdayStat>, sides: Pair<String, String>?, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(38.dp)) {
    sides?.let { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { FanartText(it.first, 36, FontWeight.SemiBold, FanartInk.Light, shadow = true); FanartText(it.second, 36, FontWeight.SemiBold, FanartInk.Light, shadow = true) } }
    stats.forEach { s ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth()) {
                FanartText(MatchdayNotesRules.number(s.home), 42, FontWeight.Black, FanartInk.Light, Modifier.align(Alignment.CenterStart), shadow = true)
                FanartText(s.label, 38, FontWeight.Light, FanartInk.Light, Modifier.align(Alignment.Center), shadow = true)
                FanartText(MatchdayNotesRules.number(s.away), 42, FontWeight.Black, FanartInk.Light, Modifier.align(Alignment.CenterEnd), shadow = true)
            }
            val sum = s.home + s.away
            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                val cut = if (sum > 0) (s.home / sum).toFloat() * size.width else 0f
                // The accent can be white: the other side is dimmer, and there is a real gap, so the cut is seen with any colour.
                val gap = if (cut > 0f && cut < size.width) 8f else 0f
                drawRect(FanartInk.Light.copy(alpha = 0.4f), Offset(cut + gap, 0f), Size((size.width - cut - gap).coerceAtLeast(0f), size.height))
                if (cut > 0f) drawRect(FanartInk.Accent, size = Size(cut, size.height))
            }
        }
    }
}
