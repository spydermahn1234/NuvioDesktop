// FORK UI (Spyder): three bounded editorial treatments.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import com.nuvio.app.features.home.fanart.FanartInk
import kotlin.math.max
import kotlin.math.min

internal fun DrawScope.letterMatch(cue: StageTreatments.Cue, a: String, b: String, glyphs: Map<Char, TextLayoutResult>, now: Long, tall: Float) {
    val slots = StageTreatments.glyphs(a, b, cue.cutMs, now)
    if (slots.isEmpty()) return
    val p = StageTreatments.phase(cue, now)
    val alpha = StageTreatments.envelope(p)
    if (alpha <= 0.004f) return
    // Uniform fixed slots, shared baseline and a matte that leaves faces visible above it.
    val widest = glyphs.values.maxOfOrNull { it.size.width.toFloat() } ?: return
    val cap = glyphs.values.maxOfOrNull { it.size.height.toFloat() } ?: return
    val k = min(1.45f, min(1500f / (slots.size * (widest + 12f)), tall * 0.21f / cap.coerceAtLeast(1f)))
    val stride = (widest + 12f) * k
    val width = slots.size * stride
    val top = tall * 0.64f
    val left = (PAGE - width) / 2f
    drawRect(Color.Black, Offset(left - 28f, top - 16f), Size(width + 56f, cap * k + 32f), alpha = 0.60f * alpha)
    slots.forEachIndexed { i, slot ->
        val layout = glyphs[slot.character] ?: return@forEachIndexed
        val x = left + stride * i + (stride - layout.size.width * k) / 2f
        val w = layout.size.width * k
        val start = x + w * slot.erase
        val end = x + w * slot.reveal
        if (end > start) clipRect(start, top - 3f, end, top + cap * k + 3f) {
            withTransform({ translate(x, top); scale(k, k, Offset.Zero) }) { drawText(layout, FanartInk.Light, Offset.Zero, alpha) }
        }
    }
}

private fun DrawScope.photoPanel(painter: Painter, box: Rect, alpha: Float) {
    val own = painter.intrinsicSize
    if (!own.width.isFinite() || !own.height.isFinite() || own.width <= 0f || own.height <= 0f || box.width < 2f || box.height < 2f) return
    val cover = max(box.width / own.width, box.height / own.height)
    val area = Size(own.width * cover, own.height * cover)
    clipRect(box.left, box.top, box.right, box.bottom) {
        withTransform({ translate(box.left + (box.width - area.width) / 2f, box.top + (box.height - area.height) / 2f) }) {
            with(painter) { draw(area, alpha = alpha) }
        }
    }
}

internal fun DrawScope.contactSheet(painters: List<Painter>, progress: Float, tall: Float) {
    if (painters.size != 3) return
    val e = StageTreatments.sheetExpansion(progress)
    val a = StageTreatments.envelope(progress)
    if (a <= 0.004f) return
    val margin = 45f
    val y = tall * 0.12f
    val bottom = tall * 0.84f
    val width = (PAGE - margin * 2f - 24f) / 3f
    fun slot(i: Int) = Rect(margin + i * (width + 12f), y, margin + i * (width + 12f) + width, bottom)
    drawRect(FanartInk.Dark, Offset.Zero, Size(PAGE, tall), alpha = a)
    photoPanel(painters[0], slot(0), a * (1f - e))
    photoPanel(painters[2], slot(2), a * (1f - e))
    val hero = slot(1)
    fun blend(x: Float, y: Float) = StageTreatments.blend(x, y, e)
    val expanded = Rect(blend(hero.left, 0f), blend(hero.top, 0f), blend(hero.right, PAGE), blend(hero.bottom, tall))
    photoPanel(painters[1], expanded, a)
    if (e < 0.999f) drawRect(FanartInk.Accent, Offset(expanded.left, expanded.top), Size(expanded.width, expanded.height), alpha = a * (1f - e), style = Stroke(4f))
}
