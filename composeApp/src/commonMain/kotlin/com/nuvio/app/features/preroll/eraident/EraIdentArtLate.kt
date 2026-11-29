// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

// fork:era-ident - the 80s, 90s and 2000s+ idents for EraIdentFrame. Original drawing only: shapes and plain type.

private const val VHS_CUT_MS = 2_500L
private val VcrBlue = Color(0xFF0A2FD0)
private val NeonCyan = Color(0xFF3FF4FF)
private val NeonMagenta = Color(0xFFFF2BD6)

/** VHS wobble: strong as the tape starts and again at the cut to the title card, otherwise settled at 0.15. */
private fun vhsWobble(elapsedMs: Long): Float {
    val start = 1f - elapsedMs / 900f
    val cut = 1f - abs(elapsedMs - VHS_CUT_MS) / 700f
    return maxOf(0.15f, start, cut).coerceAtMost(1f)
}

/** 80s: a VCR's blue screen with PLAY and a counter, a tracking roll, then a neon title card over a scanline grid. */
@Composable
internal fun VhsIdent(measurer: TextMeasurer, elapsedMs: Long, title: String, year: Int) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val px = if (constraints.hasBoundedHeight) constraints.maxHeight / 1080f else 1f
        val time = elapsedMs / 1000f
        Canvas(Modifier.fillMaxSize().eraVhs(time, vhsWobble(elapsedMs), px)) {
            val w = size.width
            val h = size.height
            val roll = ((elapsedMs - 2_200L) / 600f).coerceIn(0f, 1f)
            when {
                roll <= 0f -> vhsBlueScreen(measurer, elapsedMs)
                roll >= 1f -> vhsTitleCard(measurer, elapsedMs, title, year)
                else -> {
                    // The picture rolls up through the black blanking bar into the title card.
                    val bar = h * 0.06f
                    translate(top = -roll * (h + bar)) {
                        vhsBlueScreen(measurer, elapsedMs)
                        drawRect(Color.Black, topLeft = Offset(0f, h), size = Size(w, bar))
                        translate(top = h + bar) { vhsTitleCard(measurer, elapsedMs, title, year) }
                    }
                }
            }
            if (elapsedMs in 1_900L..3_300L) {
                // Tracking noise: torn white streaks crawling up the lower part of the picture.
                val px1 = h / 1080f
                for (i in 0 until 7) {
                    val y = h * (0.55f + 0.45f * ((i * 0.137f + time * 0.9f) % 1f))
                    val x0 = w * 0.6f * (0.5f + 0.5f * sin(i * 2.3f + time * 11f))
                    val len = w * (0.2f + 0.3f * abs(sin(i * 1.7f + time * 5f)))
                    drawLine(Color.White.copy(alpha = 0.55f), Offset(x0, y), Offset(x0 + len, y), strokeWidth = (2f + i % 3) * px1)
                }
            }
        }
    }
}

private fun DrawScope.vhsBlueScreen(measurer: TextMeasurer, elapsedMs: Long) {
    val h = size.height
    val px = h / 1080f
    drawRect(VcrBlue, size = size)
    val osd = TextStyle(fontSize = (h * 0.055f).toSp(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    osdText(measurer, "PLAY ▶", osd, Offset(size.width * 0.07f, h * 0.08f), px)
    val seconds = (elapsedMs / 1000L).toString().padStart(2, '0')
    val frames = ((elapsedMs % 1000L) * 30L / 1000L).toString().padStart(2, '0')
    val counter = TextStyle(fontSize = (h * 0.04f).toSp(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    val layout = measurer.measure("0:00:$seconds:$frames", counter, maxLines = 1, density = this)
    osdText(measurer, "0:00:$seconds:$frames", counter, Offset(size.width * 0.93f - layout.size.width, h * 0.085f), px)
}

/** On-screen-display type: white with a hard black drop shadow, as a VCR draws it. */
private fun DrawScope.osdText(measurer: TextMeasurer, text: String, style: TextStyle, at: Offset, px: Float) {
    val layout = measurer.measure(text, style, maxLines = 1, density = this)
    drawText(layout, color = Color.Black, topLeft = at + Offset(4f * px, 4f * px))
    drawText(layout, color = Color.White, topLeft = at)
}

private fun DrawScope.vhsTitleCard(measurer: TextMeasurer, elapsedMs: Long, title: String, year: Int) {
    val w = size.width
    val h = size.height
    val px = h / 1080f
    val horizon = h * 0.62f
    drawRect(Brush.verticalGradient(listOf(Color(0xFF1A0B3D), Color(0xFF3B0D4F), Color(0xFF1A0B3D)), endY = h), size = size)
    // A neon floor grid running to the horizon, its cross lines drifting toward the viewer.
    val drift = (elapsedMs % 1000L) / 1000f
    for (i in 0 until 9) {
        val k = (i + drift) / 9f
        val y = horizon + (h - horizon) * k * k
        drawLine(NeonMagenta.copy(alpha = 0.7f), Offset(0f, y), Offset(w, y), strokeWidth = 2f * px)
    }
    for (i in -10..10) {
        drawLine(NeonMagenta.copy(alpha = 0.7f), Offset(w / 2f + i * w * 0.02f, horizon), Offset(w / 2f + i * w * 0.2f, h), strokeWidth = 2f * px)
    }
    drawLine(NeonCyan, Offset(0f, horizon), Offset(w, horizon), strokeWidth = 3f * px)
    var top = h * 0.3f
    val text = title.ifBlank { "$year" }.uppercase()
    val style = TextStyle(fontSize = (h * 0.085f).toSp(), letterSpacing = (h * 0.006f).toSp(), fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black)
    centredText(measurer, text, style, top, NeonMagenta, w * 0.9f, dx = 5f * px)
    top += centredText(measurer, text, style, top, NeonCyan, w * 0.9f) + h * 0.03f
    if (title.isNotBlank()) {
        val yearStyle = TextStyle(fontSize = (h * 0.045f).toSp(), letterSpacing = (h * 0.02f).toSp(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        centredText(measurer, "$year", yearStyle, top, NeonMagenta, w * 0.5f)
    }
    // Scanlines over the whole card.
    var y = 2f * px
    while (y < h) {
        drawLine(Color.Black.copy(alpha = 0.22f), Offset(0f, y), Offset(w, y), strokeWidth = maxOf(1f, 1.5f * px))
        y += 4f * px.coerceAtLeast(0.5f)
    }
}

/** 90s: a chrome, bevelled title flying in over dark blue, a lens-flare dot, and one glossy sweep. */
@Composable
internal fun DigitalIdent(measurer: TextMeasurer, elapsedMs: Long, title: String, year: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val px = h / 1080f
        val c = center
        val life = elapsedMs.toFloat() / EraIdent.Digital.durationMs
        drawRect(Brush.verticalGradient(listOf(Color(0xFF020B2E), Color(0xFF0B2F78), Color(0xFF041334))))
        val fly = (elapsedMs / 800f).coerceIn(0f, 1f)
        val eased = 1f - (1f - fly) * (1f - fly) * (1f - fly)
        scale(scale = 1.35f - 0.35f * eased, pivot = c) {
            val text = title.ifBlank { "$year" }.uppercase()
            val style = TextStyle(fontSize = (h * 0.1f).toSp(), letterSpacing = (h * 0.002f).toSp(), fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black)
            val layout = measurer.measure(
                text,
                style,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints = Constraints(maxWidth = (w * 0.86f).roundToInt().coerceAtLeast(1)),
                density = this,
            )
            val at = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height * 0.75f)
            // Bevel: a dark extrusion below, a pale edge above, then the chrome face.
            drawText(layout, color = Color(0xFF01081C), topLeft = at + Offset(0f, 7f * px))
            drawText(layout, color = Color(0xFFDDEBFF), topLeft = at - Offset(0f, 2f * px))
            drawText(layout, brush = Brush.verticalGradient(listOf(Color.White, Color(0xFF9FB4CC), Color(0xFF39475A), Color(0xFFE8F1FF))), topLeft = at)
            if (title.isNotBlank()) {
                val yearStyle = TextStyle(fontSize = (h * 0.04f).toSp(), letterSpacing = (h * 0.012f).toSp(), fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold)
                centredText(measurer, "$year", yearStyle, at.y + layout.size.height + h * 0.03f, Color(0xFF8FD3FF), w * 0.5f)
            }
        }
        // The lens flare: a hot dot with a thin horizontal streak, drifting right.
        val flare = Offset(w * (0.3f + 0.4f * life), h * 0.3f)
        val r = h * 0.09f
        drawCircle(Brush.radialGradient(listOf(Color(0xCCFFFFFF), Color(0x5580C8FF), Color.Transparent), center = flare, radius = r), radius = r, center = flare, blendMode = BlendMode.Plus)
        drawRect(
            Brush.horizontalGradient(listOf(Color.Transparent, Color(0x6699D6FF), Color.Transparent), startX = flare.x - w * 0.25f, endX = flare.x + w * 0.25f),
            topLeft = Offset(flare.x - w * 0.25f, flare.y - 1.5f * px),
            size = Size(w * 0.5f, 3f * px),
            blendMode = BlendMode.Plus,
        )
        // One glossy sweep, crossing while the ident is 20% to 80% through.
        val sweep = (life - 0.2f) / 0.6f
        if (sweep > 0f && sweep < 1f) drawRect(eraSweepBrush(sweep, px), blendMode = BlendMode.Plus)
    }
}

private val Ghosts = listOf(-1f to 0f, 1f to 0f, 0f to -1f, 0f to 1f)

/** 2000s+: near-black, thin wide-set capitals pulling into focus, a warm amber leak drifting across. */
@Composable
internal fun LightLeakIdent(measurer: TextMeasurer, elapsedMs: Long, title: String, year: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val px = h / 1080f
        val c = center
        drawRect(Color(0xFF0E0E10))
        val focus = ((elapsedMs - 300L) / 1700f).coerceIn(0f, 1f)
        val eased = 1f - (1f - focus) * (1f - focus)
        val blur = 1f - eased
        val text = title.ifBlank { "$year" }.uppercase()
        val style = TextStyle(fontSize = (h * 0.06f).toSp(), letterSpacing = (h * 0.012f).toSp(), fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light)
        val top = c.y - h * 0.06f
        // The focus pull: soft ghost copies, slightly too big, giving way to the sharp line.
        scale(scale = 1f + 0.06f * blur, pivot = c) {
            if (blur > 0f) {
                for ((gx, gy) in Ghosts) {
                    centredText(measurer, text, style, top + gy * h * 0.004f * blur, Color.White.copy(alpha = 0.22f * blur), w * 0.84f, dx = gx * h * 0.006f * blur)
                }
            }
            val textH = centredText(measurer, text, style, top, Color.White.copy(alpha = 0.25f + 0.75f * eased), w * 0.84f)
            val ruleY = top + textH + h * 0.025f
            drawLine(Color.White.copy(alpha = 0.5f * eased), Offset(c.x - w * 0.12f * eased, ruleY), Offset(c.x + w * 0.12f * eased, ruleY), strokeWidth = 1.5f * px)
            if (title.isNotBlank()) {
                val yearStyle = TextStyle(fontSize = (h * 0.03f).toSp(), letterSpacing = (h * 0.01f).toSp(), fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light)
                centredText(measurer, "$year", yearStyle, ruleY + h * 0.025f, Color(0xFFB8AFA4).copy(alpha = eased), w * 0.5f)
            }
        }
        val life = elapsedMs.toFloat() / EraIdent.LightLeak.durationMs
        drawRect(eraLeakBrush(elapsedMs / 1000f, life, Color(0xFFFFA347), px), blendMode = BlendMode.Plus)
    }
}
