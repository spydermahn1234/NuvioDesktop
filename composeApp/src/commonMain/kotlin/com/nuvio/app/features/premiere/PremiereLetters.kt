package com.nuvio.app.features.premiere
// FORK (Spyder): Nick's premiere, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.LocalFanartFont
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/**
 * The way in: the film's page with its title where it stood, then the camera goes through a letter of the title, with the
 * film's art inside the letters, until that art is all there is. [at]: 0..1, read while drawing.
 */
@Composable
internal fun PremiereLetters(title: String, artUrl: String?, at: () -> Float, modifier: Modifier = Modifier) {
    fun q() = at().coerceIn(0f, 1f)
    Box(modifier.fillMaxSize().background(Color.Black)) {
        PremiereArt(artUrl, dark = 0.55f)
        Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black, alpha = (q() * 2.2f).coerceIn(0f, 1f)) }
        Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            PremiereCanvas { TitleWayIn(title, ::q) }
            if (!artUrl.isNullOrBlank()) PremiereArt(
                artUrl, dark = 0f,
                modifier = Modifier.drawWithContent {
                    val a = (q() * 5f).coerceIn(0f, 1f)
                    if (a <= 0f) return@drawWithContent
                    drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), Paint().apply { blendMode = BlendMode.SrcAtop; alpha = a }) }
                    drawContent()
                    drawIntoCanvas { it.restore() }
                },
            )
        }
        if (!artUrl.isNullOrBlank()) PremiereArt(artUrl, dark = 0f, modifier = Modifier.graphicsLayer { alpha = ((q() - 0.93f) / 0.07f).coerceIn(0f, 1f) })
    }
}

private class WayIn(val layout: TextLayoutResult, val top: Float, val ink: PremiereRules.Ink)

@Composable
private fun TitleWayIn(title: String, at: () -> Float) {
    val measurer = rememberTextMeasurer()
    val font = LocalFanartFont.current
    val way = remember(title, font) {
        // As FanartTitlePage sets it.
        val size = if (title.length <= 24) 108 else if (title.length <= 44) 84 else 64
        val layout = measurer.measure(
            title,
            TextStyle(
                fontFamily = font, fontWeight = FontWeight.Black, fontSize = size.sp, lineHeight = size.sp,
                letterSpacing = (size * -0.022f).sp, textAlign = TextAlign.Center, color = FanartInk.Light,
            ),
            overflow = TextOverflow.Ellipsis, maxLines = 2, constraints = Constraints.fixedWidth(TITLE_WIDTH), density = Density(1f, 1f),
        )
        WayIn(layout, TITLE_FOOT - layout.size.height, inkOf(layout))
    }
    Canvas(Modifier.fillMaxSize()) {
        val q = at()
        // Slow at first, then ever faster; the piece of ink it goes through comes to the middle of the page on the way.
        val s = exp(ln(REACH / way.ink.reach) * q.pow(1.7f))
        val e = q * q * (3f - 2f * q)
        val x = TITLE_LEFT + way.ink.x
        val y = way.top + way.ink.y
        withTransform({
            translate(x + (size.width / 2f - x) * e, y + (size.height / 2f - y) * e)
            scale(s, s, Offset.Zero)
            translate(-way.ink.x, -way.ink.y)
        }) { drawText(way.layout) }
    }
}

private fun inkOf(layout: TextLayoutResult): PremiereRules.Ink {
    val w = layout.size.width.coerceAtLeast(1)
    val h = layout.size.height.coerceAtLeast(1)
    val picture = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(1f, 1f), LayoutDirection.Ltr, Canvas(picture), Size(w.toFloat(), h.toFloat())) { drawText(layout) }
    val map = picture.toPixelMap()
    return PremiereRules.deepest(w, h) { x, y -> map[x, y].alpha > 0.78f }
}

private const val TITLE_WIDTH = 1600
private const val TITLE_LEFT = 160f
private const val TITLE_FOOT = 460f
/** The piece of ink as wide as this fills the page. */
private const val REACH = 2_250f
