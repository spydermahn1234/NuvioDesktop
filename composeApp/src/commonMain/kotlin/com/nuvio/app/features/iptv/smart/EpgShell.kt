// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.LocalPlatformContext
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.curator.CURATOR_COLUMN
import com.nuvio.app.features.curator.CURATOR_X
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
import com.nuvio.app.features.home.shelves.ShelfBackdropGrids
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.iptv.FanartTvArt
import com.nuvio.app.features.iptv.FanartTvBackdrop
import com.nuvio.app.features.iptv.FanartTvPictures
import com.nuvio.app.features.iptv.FanartTvRules
import com.nuvio.app.features.tonight.TonightCrumbs
import com.nuvio.app.features.tonight.TonightKey
import com.nuvio.app.features.tonight.room.RoomBig
import com.nuvio.app.features.tonight.room.RoomLines
import com.nuvio.app.features.tonight.room.RoomPage
import com.nuvio.app.features.tonight.room.RoomRows
import com.nuvio.app.features.tonight.tonightKeysWithHold
import com.nuvio.app.features.tonight.wheelSteps
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Where a programme's picture comes from: exactly as on the rest of Live TV. */
internal class EpgPictures(
    val looks: (Airing) -> List<FanartTvRules.Look>,
    val logo: (Airing) -> String?,
    val peek: (List<FanartTvRules.Look>) -> Pair<String?, Boolean>? = { FanartTvPictures.peek(it) },
    val find: suspend (List<FanartTvRules.Look>) -> String? = FanartTvPictures::find,
)

internal object EpgShellRules {
    /** The line that had the keys; when it is gone, the one that stands where it stood, or the last. */
    fun row(ids: List<String>, at: EpgFocus, first: String? = null): Int =
        ids.indexOf(at.row ?: first).takeIf { it >= 0 } ?: at.at.coerceIn(0, (ids.size - 1).coerceAtLeast(0))
}

private val WordAreas = listOf(
    ShelfToneArea(0.03f, 0.12f, 0.56f, 0.8f, 0f), ShelfToneArea(0.03f, 0.04f, 0.5f, 0.11f, 0f), ShelfToneArea(0.03f, 0.84f, 0.8f, 0.96f, 0f), ShelfToneRules.CLOCK,
)
private const val SLOW_MS = 900L

/** fork:smart-guide - one page on the screen: its picture, its words, and the one root that owns every key. */
@Composable
internal fun EpgShell(
    page: RoomPage, place: EpgPlace, row: Int, word: Int, foot: Boolean, help: String, shown: Airing?, pictures: EpgPictures, now: Long, zone: ZoneId, still: Boolean, covered: Boolean, modifier: Modifier,
    onRow: (Int) -> Unit, onWord: (Int) -> Unit, onStep: (Int) -> Unit, onHome: () -> Unit, onHold: () -> Unit, onKey: (TonightKey) -> Unit,
) {
    remember { FanartSettingsRepository.ensureLoaded() }
    val settings by FanartSettingsRepository.state.collectAsStateWithLifecycle()

    // ---- The picture: what the line in focus is, else its channel's logo. Being on a line asks for a picture and for nothing else. ----
    var art by remember { mutableStateOf<FanartTvArt?>(null) }
    LaunchedEffect(shown?.channelKey, shown?.title, shown?.startMs) {
        val a = shown ?: return@LaunchedEffect
        if (art != null) delay(FanartMotion.ART_WAIT_MS)
        val logo = FanartTvArt.Logo(pictures.logo(a), a.channel)
        val looks = pictures.looks(a)
        val known = if (looks.isEmpty()) null to true else pictures.peek(looks)
        if (known != null) art = known.first?.let { FanartTvArt.Picture(it) } ?: logo else {
            val slow = launch { delay(SLOW_MS); art = logo }
            val found = pictures.find(looks)
            slow.cancel()
            art = found?.let { FanartTvArt.Picture(it) } ?: logo
        }
    }
    val context = LocalPlatformContext.current
    var level by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(art) {
        val of = art
        val url = (of as? FanartTvArt.Picture)?.url ?: (of as? FanartTvArt.Logo)?.url
        val grid = url?.let { ShelfBackdropGrids.cached(it) ?: ShelfBackdropGrids.load(context, it) }
        level = if (of is FanartTvArt.Logo) grid?.let { Color(FanartTvRules.logoStage(it.argb, it.columns).page).luminance() } ?: 0f
        else grid?.let { g -> WordAreas.mapNotNull { ShelfToneRules.level(g, it, 1920f, 1080f, ShelfToneRules.PERCENTILE) }.maxOrNull() }
    }
    val bright by animateFloatAsState(
        if (shown == null || art == null) 0f else FanartRules.brightness(level, if (art is FanartTvArt.Logo) 100 else settings.brightness),
        tween(if (still) 0 else 500), label = "smartGuideBright",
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
            .keyLayer("SmartGuide", active = true) { root.requestFocusLogged() }
            .focusRequester(root).focusable()
            .wheelSteps(onStep)
            .tonightKeysWithHold(onHoldOk = onHold) { key -> onKey(key); true },
    ) {
        val unit = with(LocalDensity.current) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height = (with(LocalDensity.current) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                // The logo is only a hint behind the words: its name is among them.
                FanartTvBackdrop(art, Modifier.fillMaxSize(), logoStrength = { 0.13f }, logoInset = PaddingValues(150.dp))
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))

                var y = 164 + page.drop
                if (page.over.isNotEmpty()) FanartFacts(page.over, 40, FontWeight.Light, FanartInk.Light, Modifier.offset(CURATOR_X.dp, y.dp).widthIn(max = 1_500.dp), shadow = true).also { y += 58 }
                if (page.big.isNotEmpty()) RoomBig(page.big, 124, Modifier.offset(CURATOR_X.dp, y.dp)).also { y += 150 }
                if (page.facts.isNotEmpty()) FanartFacts(page.facts, 46, FontWeight.SemiBold, FanartInk.Light, Modifier.offset(CURATOR_X.dp, y.dp).widthIn(max = 1_700.dp), shadow = true).also { y += 66 }
                if (page.text.isNotEmpty()) {
                    FanartText(page.text, 40, FontWeight.Light, FanartInk.Light, Modifier.offset(CURATOR_X.dp, y.dp).width(CURATOR_COLUMN.dp), shadow = true, maxLines = 8, lineHeight = 1.25f)
                    y += if (page.rows.isEmpty() && page.lines.isEmpty()) 0 else 50 * ((page.text.length + 49) / 50) + 14
                }
                y += 14
                val pitch = if (page.titles) RoomLines.TITLE_PITCH else RoomLines.PITCH
                val room = height.value.toInt() - (if (page.titles) 190 else 262) - y
                val seen = ((room - if (page.titles) RoomLines.opened(page.rows) else 0) / pitch).coerceIn(2, 9)
                if (page.rows.isNotEmpty()) {
                    val glide = rememberFanartPosition(row, place)
                    val jump: State<Float> = rememberUpdatedState(row.toFloat())
                    RoomRows(
                        page.rows, row, if (still) jump else glide, lit = true, titles = page.titles, seen = seen, resetKey = place, still = still,
                        onRow = onRow, onHold = { i -> onRow(i) }, modifier = Modifier.offset(y = y.dp), helpWide = 1_500,
                    )
                }
                if (page.lines.isNotEmpty()) Column(Modifier.offset(CURATOR_X.dp, (y + 22).dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    page.lines.forEach { (label, value) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            FanartText(label, 42, FontWeight.SemiBold, FanartInk.Light, Modifier.widthIn(max = 1_100.dp), shadow = true)
                            FanartText("/", 42, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                            FanartText(value, 42, FontWeight.Light, FanartInk.Light, Modifier.widthIn(max = 620.dp), shadow = true)
                        }
                    }
                }
                if (help.isNotEmpty()) FanartText(help, 34, FontWeight.Light, FanartInk.Light, Modifier.offset(CURATOR_X.dp, height - 230.dp).width(1_500.dp), shadow = true, maxLines = 2, lineHeight = 1.2f)
                CuratorWords(page.words.map { it.label }, word, foot, onWord, Modifier.offset(CURATOR_X.dp, height - 142.dp))
                TonightCrumbs(listOf("Live TV", place.crumb), onWord = { if (it == 0) onHome() })
                val minute = Instant.ofEpochMilli(now).atZone(zone).let { it.hour * 60 + it.minute }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) { FanartClock(minute, FanartInk.Light, shadow = true) }
            }
        }
    }
}
