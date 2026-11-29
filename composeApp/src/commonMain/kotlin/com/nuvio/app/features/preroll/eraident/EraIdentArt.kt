// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import com.nuvio.app.features.auditorium.auditoriumGrainBrush
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * fork:era-ident - one stateless frame of [ident] at [elapsedMs]. It fills its box and scales by px = height / 1080,
 * so it fits full screen and the Auditorium hall's screen alike. Original drawing only: shapes and plain type.
 */
@Composable
internal fun EraIdentFrame(ident: EraIdent, elapsedMs: Long, title: String, year: Int, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Box(modifier.fillMaxSize().clipToBounds()) {
        when (ident) {
            EraIdent.Technicolor -> TechnicolorIdent(measurer, elapsedMs, title, year)
            EraIdent.Leader -> LeaderIdent(measurer, elapsedMs, title, year)
            // Phase 4 replaces these with their own looks.
            EraIdent.Vhs, EraIdent.Digital, EraIdent.LightLeak -> PlainIdent(measurer, title, year)
        }
        val fade = EraIdentRules.fade(ident, elapsedMs)
        if (fade < 1f) Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black, alpha = 1f - fade) }
    }
}

/** fork:era-ident - plays [ident] from its first frame and calls [onFinished] once when it has run its length. */
@Composable
internal fun EraIdentPlayer(ident: EraIdent, title: String, year: Int, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    var elapsedMs by remember(ident) { mutableLongStateOf(0L) }
    val finished by rememberUpdatedState(onFinished)
    LaunchedEffect(ident) {
        var start = -1L
        while (elapsedMs < ident.durationMs) {
            withFrameMillis { now ->
                if (start < 0L) start = now
                elapsedMs = now - start
            }
        }
        finished()
    }
    EraIdentFrame(ident, elapsedMs.coerceAtMost(ident.durationMs), title, year, modifier)
}

private const val RAYS = 28
private val Cream = Color(0xFFFFF3D2)
private val Gold = Color(0xFFD9A431)
private val Ink = Color(0xFF1E1E1C)

/** 50s-60s (and older): deep red to gold, a slowly turning starburst, FEATURE PRESENTATION scaling in over a second. */
@Composable
private fun TechnicolorIdent(measurer: TextMeasurer, elapsedMs: Long, title: String, year: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val c = center
        drawRect(Brush.verticalGradient(listOf(Color(0xFF5A0607), Color(0xFFA0130F), Color(0xFFC8521A), Color(0xFFE3AA3C))))
        val reach = hypot(w, h)
        rotate(degrees = elapsedMs / 1000f * 6f, pivot = c) {
            val step = (2 * PI / RAYS).toFloat()
            val rays = Path()
            for (i in 0 until RAYS step 2) {
                val a0 = i * step
                val a1 = a0 + step
                rays.moveTo(c.x, c.y)
                rays.lineTo(c.x + reach * cos(a0), c.y + reach * sin(a0))
                rays.lineTo(c.x + reach * cos(a1), c.y + reach * sin(a1))
                rays.close()
            }
            drawPath(rays, Color(0xFFFFD36B), alpha = 0.26f)
        }
        drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0xB0300000)), center = c, radius = reach / 2f))
        val grow = (elapsedMs / 1000f).coerceIn(0f, 1f)
        val eased = 1f - (1f - grow) * (1f - grow) * (1f - grow)
        scale(scale = 0.55f + 0.45f * eased, pivot = c) {
            val headline = TextStyle(
                fontSize = (h * 0.095f).toSp(),
                letterSpacing = (h * 0.004f).toSp(),
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold,
            )
            var top = c.y - h * 0.17f
            val shadow = h * 0.006f
            centredText(measurer, "FEATURE PRESENTATION", headline, top + shadow, Color(0xFF8A5A0C), w * 0.94f, dx = shadow)
            top += centredText(measurer, "FEATURE PRESENTATION", headline, top, Cream, w * 0.94f) + h * 0.05f
            if (title.isNotBlank()) {
                val style = TextStyle(fontSize = (h * 0.05f).toSp(), fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold)
                top += centredText(measurer, title, style, top, Cream, w * 0.8f) + h * 0.015f
            }
            centredText(measurer, "$year", TextStyle(fontSize = (h * 0.036f).toSp(), fontFamily = FontFamily.Serif), top, Gold, w * 0.5f)
        }
    }
}

/** 70s: a grey countdown leader (circle, crosshair, a sweeping wedge, 8 down to 2) with weave, grain and scratches. */
@Composable
private fun LeaderIdent(measurer: TextMeasurer, elapsedMs: Long, title: String, year: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val px = h / 1080f
        val c = center
        drawRect(Color(0xFF8E8D88))
        val (wx, wy) = EraIdentRules.weave(elapsedMs)
        translate(left = wx * px, top = wy * px) {
            if (elapsedMs >= 8_000L) {
                // The title card for the last second (overdrawn so the weave never shows an edge).
                drawRect(Color(0xFF1D1B17), topLeft = Offset(-8f * px, -8f * px), size = Size(w + 16f * px, h + 16f * px))
                var top = c.y - h * 0.07f
                if (title.isNotBlank()) {
                    val style = TextStyle(fontSize = (h * 0.06f).toSp(), letterSpacing = (h * 0.003f).toSp(), fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold)
                    top += centredText(measurer, title.uppercase(), style, top, Cream, w * 0.84f) + h * 0.02f
                }
                centredText(measurer, "$year", TextStyle(fontSize = (h * 0.04f).toSp(), fontFamily = FontFamily.SansSerif), top, Cream.copy(alpha = 0.75f), w * 0.5f)
            } else {
                val r = h * 0.34f
                val sweep = (elapsedMs % 1000L) / 1000f * 360f
                drawArc(Color(0xFF5F5E5A), startAngle = -90f, sweepAngle = sweep, useCenter = true, topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r))
                drawLine(Ink, Offset(-8f * px, c.y), Offset(w + 8f * px, c.y), strokeWidth = 3f * px)
                drawLine(Ink, Offset(c.x, -8f * px), Offset(c.x, h + 8f * px), strokeWidth = 3f * px)
                drawCircle(Ink, radius = r, center = c, style = Stroke(width = 6f * px))
                drawCircle(Ink, radius = r * 1.14f, center = c, style = Stroke(width = 3f * px))
                EraIdentRules.leaderDigit(elapsedMs)?.let { digit ->
                    val style = TextStyle(fontSize = (h * 0.5f).toSp(), fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold)
                    val layout = measurer.measure("$digit", style, maxLines = 1, density = this)
                    drawText(layout, color = Ink, topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f))
                }
            }
        }
        val time = elapsedMs / 1000f
        drawRect(auditoriumGrainBrush(time, 0.09f, 0.35f, px))
        drawRect(eraFilmBrush(time, 0.6f, 0.5f, 0.5f, px))
    }
}

/** Placeholder for the 80s, 90s and 2000s+ idents until phase 4: black, the title and year centred. */
@Composable
private fun PlainIdent(measurer: TextMeasurer, title: String, year: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val h = size.height
        drawRect(Color.Black)
        var top = center.y - h * 0.06f
        if (title.isNotBlank()) {
            val style = TextStyle(fontSize = (h * 0.05f).toSp(), fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium)
            top += centredText(measurer, title, style, top, Color.White, size.width * 0.84f) + h * 0.02f
        }
        centredText(measurer, "$year", TextStyle(fontSize = (h * 0.035f).toSp(), fontFamily = FontFamily.SansSerif), top, Color(0xFFBBBBBB), size.width * 0.5f)
    }
}

/** One line of [text] centred on the frame at [top] (shifted by [dx]), cut with an ellipsis past [maxWidth]. Returns its height. */
private fun DrawScope.centredText(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    top: Float,
    color: Color,
    maxWidth: Float,
    dx: Float = 0f,
): Float {
    val layout = measurer.measure(
        text,
        style,
        overflow = TextOverflow.Ellipsis,
        maxLines = 1,
        constraints = Constraints(maxWidth = maxWidth.roundToInt().coerceAtLeast(1)),
        density = this,
    )
    drawText(layout, color = color, topLeft = Offset(center.x - layout.size.width / 2f + dx, top))
    return layout.size.height.toFloat()
}
