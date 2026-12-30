// FORK UI (Spyder): real Compose renderer for the Lyrics 2.0 typographic page.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import com.nuvio.app.features.home.fanart.FanartInk

internal data class HybridPage(
    val scene: FanartShowRules.Scene,
    val tall: Float,
    val type: HybridLyrics.Page,
    val words: List<TextLayoutResult>,
)

internal data class HybridType(
    val style: HybridLyrics.Style, val anchor: Int, val words: List<TextLayoutResult>,
)

/** Warm the next bar's text metrics without fixing its position before a shot change. */
internal fun measureHybrid(scene: FanartShowRules.Scene, beat: StageCinema.Beat, measurer: TextMeasurer, heavy: TextStyle): HybridType? {
    if (scene.kind != FanartShowRules.Kind.Line || scene.words.isEmpty()) return null
    val style = HybridLyrics.style(scene, beat)
    val anchor = HybridLyrics.anchor(scene, style)
    val words = scene.words.mapIndexed { i, word ->
        val weight = if (i == anchor) FontWeight.Black else when (style) {
            HybridLyrics.Style.Quiet -> FontWeight.Medium
            HybridLyrics.Style.Editorial -> FontWeight.SemiBold
            HybridLyrics.Style.Build -> FontWeight.Bold
            else -> FontWeight.Black
        }
        val text = if (style == HybridLyrics.Style.Quiet || style == HybridLyrics.Style.Editorial) word.text
            else word.text.uppercase().takeIf { it.length == word.text.length } ?: word.text
        measurer.measure(text, heavy.copy(fontWeight = weight), softWrap = false, maxLines = 1)
    }
    return HybridType(style, anchor, words)
}

/** Placement is done when the page is prepared, not on the playback tick. */
internal fun hybridPage(
    scene: FanartShowRules.Scene, beat: StageCinema.Beat, tall: Float,
    faces: List<FanartShowRules.Box>, measurer: TextMeasurer, heavy: TextStyle,
): HybridPage? {
    val type = measureHybrid(scene, beat, measurer, heavy) ?: return null
    val metrics = type.words.map { HybridLyrics.Metric(it.size.width.toFloat().coerceAtLeast(1f), it.size.height.toFloat(), it.firstBaseline) }
    val layout = HybridLyrics.layout(metrics, type.style, type.anchor, tall, faces) ?: return null
    return HybridPage(scene, tall, layout, type.words)
}

/** Stable word geometry. Only colour, the fill edge and underline respond to vocal timing. */
internal fun DrawScope.drawHybrid(page: HybridPage, now: Long, onPink: Boolean, reduced: Boolean) {
    if (!HybridLyrics.owns(page.scene, now)) return
    val layout = page.type
    val b = layout.box
    // Constant matte, not a moving light or shadow. Maintain readable contrast even over pale artwork.
    val base = if (onPink) FanartInk.Accent else Color.Black
    val ink = if (onPink) FanartInk.Dark else FanartInk.Light
    val accent = if (onPink) FanartInk.Light else FanartInk.Accent
    drawRect(base, Offset(b.left, b.top), Size(b.right - b.left, b.bottom - b.top), alpha = if (onPink) 1f else if (layout.faceSafe) 0.72f else 0.86f)
    for (slot in layout.slots) {
        val w = page.scene.words[slot.index]
        val laid = page.words[slot.index]
        val state = HybridLyrics.emphasis(w, now)
        val isAnchor = slot.index == layout.anchor
        val progress = if (reduced) if (state.active || state.progress >= 1f) 1f else 0f else state.progress
        val coloured = if (isAnchor) accent else ink
        withTransform({ translate(slot.x, slot.y); scale(slot.scale, slot.scale, Offset.Zero) }) {
            // The whole bar is visible from the first frame; even unsung words have strong contrast.
            val outline = !reduced && isAnchor && layout.style == HybridLyrics.Style.Build && progress < 1f
            drawText(laid, ink, Offset.Zero, alpha = if (progress >= 1f) 1f else 0.76f)
            if (outline) drawText(laid, accent, Offset.Zero, alpha = 0.84f, drawStyle = Stroke(2.6f))
            if (progress > 0f) {
                if (progress >= 1f) drawText(laid, coloured, Offset.Zero)
                else clipRect(left = 0f, top = 0f, right = laid.size.width * progress, bottom = laid.size.height.toFloat()) {
                    drawText(laid, coloured, Offset.Zero)
                }
            }
        }
        if (state.active) {
            val y = slot.y + slot.height + 2f * slot.scale
            drawRect(accent, Offset(slot.x, y), Size(slot.width, 5f * slot.scale))
        }
    }
}
