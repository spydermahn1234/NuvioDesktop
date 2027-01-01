// FORK UI (Spyder): Colour Press, the album browser.
package com.nuvio.app.features.music.fanart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.shelves.rememberShelfAccent
import kotlin.math.roundToInt

/** Coordinates on Music's 1920-wide page. The same window drives visible sleeves and the focus frame. */
internal data class ColourPressLayout(
    val height: Float,
    val count: Int,
    val focus: Int,
    val first: Int,
    val shown: Int,
    val fieldTop: Float,
    val fieldBottom: Float,
    val stripY: Float,
    val thumb: Float,
    val footerY: Float,
    val hero: MusicSquare,
    val textWidth: Float,
    val titleY: Float,
    val titleHeight: Float,
    val metaY: Float,
    val metaHeight: Float,
) {
    val visible: IntRange get() = first until first + shown
    val headerY: Float get() = minOf(48f, (fieldTop - 52f).coerceAtLeast(0f))
    val clockY: Float get() = minOf(50f, (fieldTop - 74f).coerceAtLeast(0f))
    fun sleeve(i: Int): MusicSquare {
        val step = 180f
        val left = (1920f - (shown - 1).coerceAtLeast(0) * step - thumb) / 2f
        return MusicSquare(left + (i - first) * step, stripY, thumb)
    }

    companion object {
        const val WINDOW = 10
        const val MARGIN = 60f
        fun of(height: Float, count: Int, index: Int): ColourPressLayout {
            val h = height.coerceAtLeast(1f)
            val n = count.coerceAtLeast(0)
            val focus = index.coerceIn(0, (n - 1).coerceAtLeast(0))
            val shown = minOf(WINDOW, n)
            val first = (focus - WINDOW / 2).coerceIn(0, (n - WINDOW).coerceAtLeast(0))
            val footer = (h - minOf(140f, h * .25f)).coerceAtLeast(0f)
            val thumb = minOf(140f, h * .135f)
            val stripY = footer - thumb - minOf(24f, h * .025f)
            val top = minOf(120f, h * .16f)
            val bottom = (stripY - minOf(16f, h * .018f)).coerceAtLeast(top)
            val field = bottom - top
            val side = minOf(760f, (field - minOf(36f, field * .08f)).coerceAtLeast(1f))
            val hero = MusicSquare(1920f - MARGIN - side, top + (field - side) / 2f, side)
            val metaHeight = minOf(132f, field * .27f)
            val titleY = top + minOf(82f, field * .17f)
            val metaY = bottom - metaHeight
            return ColourPressLayout(h, n, focus, first, shown, top, bottom, stripY, thumb, footer, hero,
                hero.x - MARGIN * 2f, titleY, (metaY - titleY - 8f).coerceAtLeast(1f), metaY, metaHeight)
        }
    }
}

/** The hero retains the album's original shared key, so opening it still flies into the existing album detail. */
internal fun colourPressSpots(albums: List<MusicCoverAlbum>, layout: ColourPressLayout): List<MusicCoverSpot> {
    if (albums.isEmpty()) return emptyList()
    val selected = albums.getOrNull(layout.focus) ?: return emptyList()
    return buildList {
        for (i in layout.visible) {
            val album = albums.getOrNull(i) ?: continue
            // The selected sleeve is repeated in the filmstrip but must never steal the hero's identity.
            val key = if (i == layout.focus) "press:${album.id}" else "a:${album.id}"
            add(MusicCoverSpot(key, album.cover, album.title, layout.sleeve(i), fit = true))
        }
        add(MusicCoverSpot("a:${selected.id}", selected.cover, selected.title, layout.hero, front = true, fit = true))
    }
}

internal fun colourPressAlbumIndex(albums: List<MusicCoverAlbum>, key: String): Int =
    albums.indexOfFirst { key == "a:${it.id}" || key == "press:${it.id}" }

/** Black or white, chosen against the actual interpolated colour; contrast never depends on the prior sleeve. */
internal fun colourPressInk(background: Color): Color =
    if (background.luminance() >= .179f) Color.Black else Color.White

@Composable
internal fun rememberColourPressColour(album: MusicCoverAlbum?, active: Boolean): Color {
    val colour by rememberShelfAccent(
        album?.cover?.let { FanartMusicRules.sized(it, 320f) }, enabled = active, fallback = FanartInk.Accent,
    )
    return colour
}

/** Paint below the shared cover layer; the flat colour never hides artwork or intercepts clicks. */
@Composable
internal fun ColourPressField(layout: ColourPressLayout, colour: Color, modifier: Modifier = Modifier) {
    Box(modifier.offset(y = layout.fieldTop.dp).size(1920.dp, (layout.fieldBottom - layout.fieldTop).dp).background(colour))
}

/** Real font measurement, not character-count guesses: long titles wrap and shrink before they can run into the art. */
@Composable
internal fun colourPressTitleSize(title: String, layout: ColourPressLayout): Int {
    val measure = rememberTextMeasurer()
    val font = LocalFanartFont.current
    val density = LocalDensity.current
    val width = with(density) { layout.textWidth.dp.roundToPx() }.coerceAtLeast(1)
    val height = with(density) { layout.titleHeight.dp.roundToPx() }.coerceAtLeast(1)
    return remember(title, width, height, font, measure, density) {
        var low = 1
        var high = minOf(260, layout.titleHeight.roundToInt().coerceAtLeast(1))
        while (low < high) {
            val middle = (low + high + 1) / 2
            val result = measure.measure(
                text = title,
                style = TextStyle(fontFamily = font, fontWeight = FontWeight.Black, fontSize = middle.sp,
                    lineHeight = (middle * 1.06f).sp, letterSpacing = (middle * -.022f).sp),
                maxLines = 4, overflow = TextOverflow.Clip, constraints = Constraints(maxWidth = width, maxHeight = height),
            )
            if (result.hasVisualOverflow) high = middle - 1 else low = middle
        }
        low
    }
}

@Composable
internal fun ColourPressType(
    album: MusicCoverAlbum, layout: ColourPressLayout, colour: Color, shellInk: Color,
    modifier: Modifier = Modifier,
) {
    val ink = colourPressInk(colour)
    val titleSize = colourPressTitleSize(album.title, layout)
    val field = layout.fieldBottom - layout.fieldTop
    val note = minOf(23f, field * .045f).roundToInt().coerceAtLeast(1)
    val metaSize = minOf(52f, layout.metaHeight * .43f).roundToInt().coerceAtLeast(1)
    Box(modifier.fillMaxSize()) {
        FanartText("Albums / Colour Press", 35, FontWeight.Black, shellInk,
            Modifier.offset(60.dp, layout.headerY.dp).width(1200.dp))
        FanartText(listOfNotNull("Selected record", "${layout.focus + 1} of ${layout.count}", album.kind).joinToString(" / "), note, FontWeight.SemiBold, ink,
            Modifier.offset(60.dp, (layout.fieldTop + minOf(22f, field * .045f)).dp).width(layout.textWidth.dp))
        key(album.id) {
            val arrival = remember { Animatable(0f) }
            LaunchedEffect(Unit) { arrival.animateTo(1f, tween(FanartMotion.FADE_MS)) }
            Box(Modifier.offset(60.dp, layout.titleY.dp).size(layout.textWidth.dp, layout.titleHeight.dp).clipToBounds()) {
                FanartText(album.title, titleSize, FontWeight.Black, ink,
                    Modifier.width(layout.textWidth.dp).graphicsLayer {
                        // A small scale settle, around the top left, never outside the measured title box.
                        scaleX = .98f + .02f * arrival.value
                        scaleY = scaleX
                        transformOrigin = TransformOrigin(0f, 0f)
                    }, maxLines = 4, lineHeight = 1.06f)
            }
        }
        Box(Modifier.offset(60.dp, layout.metaY.dp).size(layout.textWidth.dp, 3.dp).background(ink))
        val baseline = layout.metaY + 10f
        val yearWidth = minOf(230f, layout.textWidth * .25f)
        FanartText(album.artist, metaSize, FontWeight.SemiBold, ink,
            Modifier.offset(60.dp, baseline.dp).width((layout.textWidth - yearWidth - 16f).dp))
        album.year?.let {
            FanartText(it, metaSize, FontWeight.Black, ink,
                Modifier.offset((60f + layout.textWidth - yearWidth).dp, baseline.dp).width(yearWidth.dp),
                align = TextAlign.End)
        }
        FanartText("←  → Browse   /   ↑  ↓ Skip five   /   OK Open album", note, FontWeight.SemiBold, ink,
            Modifier.offset(60.dp, (layout.fieldBottom - note * 1.65f).dp).width(layout.textWidth.dp))
    }
}
