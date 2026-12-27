// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.drawText
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.music.parts.PARTS_FRAME_MS
import com.nuvio.app.features.music.parts.Part
import com.nuvio.app.features.music.parts.SongParts
import com.nuvio.app.features.music.visualiser.Onset
import com.nuvio.app.features.music.visualiser.TrackMap
import kotlin.math.exp
import kotlin.math.roundToInt

/*
 * fork:the-band - every part of the song has its own place on the page (Nick, Dec 27 2026; mockup: "Nuvio Stage: second act").
 * The word is as heavy as the voice is loud, a line walks with the notes of the bass, a slash at each side is the kick and the
 * snare, and the dark fields are all the others. Each comes from the sound of that part alone. Flat ink only.
 */

internal val VOICE_WEIGHTS = listOf(200, 300, 400, 500, 600, 700, 800, 900)

/** The word stands over the bass line, not on it. */
private const val WORD_FOOT = 632f
private const val WORD_MOST = 430f

/** The place FanartShowRules found for one word alone, moved up if it would stand on the bass line. */
internal fun bandCell(c: FanartShowRules.Cell): FanartShowRules.Cell {
    val size = minOf(c.size, WORD_MOST)
    val width = c.width * size / c.size
    return c.copy(x = c.x + (c.width - width) / 2f, base = minOf(c.base, WORD_FOOT), size = size, width = width)
}

/** The bass as steps: from which frame to which it holds a key. */
internal class BassLine(parts: SongParts) {
    class Step(val from: Int, val to: Int, val key: Float)

    val steps: List<Step> = buildList {
        if (!parts.hasBass) return@buildList
        var from = 0
        var key: Int? = null
        for (f in 0..parts.frames) {
            val k = parts.note(f)?.roundToInt()
            if (k == key && f < parts.frames) continue
            val was = key
            // Under three frames it is the way from one note to the next.
            if (was != null && f - from >= 3) add(Step(from, f, was.toFloat()))
            from = f
            key = k
        }
    }

    /** The song's own range, so that the line uses the room it has. */
    val low = steps.minOfOrNull { it.key } ?: 28f
    val high = maxOf(low + 7f, steps.maxOfOrNull { it.key } ?: 40f)

    fun first(frame: Int): Int = steps.binarySearchBy(frame) { it.to }.let { if (it < 0) -it - 1 else it }
}

private const val BASS_HEAD = 1_180f
private const val BASS_SPEED = 0.42f
private const val BASS_TOP = 700f
private const val BASS_FOOT = 880f
/** Longer than this without a note and the line begins anew. */
private const val BASS_GAP = 14

internal fun DrawScope.band(parts: SongParts, bass: BassLine?, map: TrackMap?, now: Long, alpha: Float, tall: Float) {
    fun slash(x: Float, top: Float, foot: Float, wide: Float, color: Color, strength: Float) {
        if (wide <= 0f || strength <= 0f) return
        val lean = SLASH_LEAN * (foot - top)
        drawPath(Path().apply { moveTo(x + lean, top); lineTo(x + lean + wide, top); lineTo(x + wide, foot); lineTo(x, foot); close() }, color, alpha = strength * alpha)
    }
    // All others: four fields, and the one whose turn it is is the brightest.
    val others = parts.level(Part.Others, now)
    val bar = map?.beat?.let { b -> val i = b.beatsMs.binarySearch(now.toDouble()).let { if (it < 0) -it - 2 else it }; if (i < 0) 0 else i / 4 } ?: (now / 2_000L).toInt()
    for (i in 0..3) slash(90f + i * 480f - others * 60f, 0f, tall, 120f + 300f * others, FanartInk.Accent, (if (i == bar % 4) 0.26f else 0.1f) * minOf(1f, others * 2.5f))
    // The drums: kick on the left, snare on the right.
    val drums = parts.level(Part.Drums, now)
    if (map != null && drums > 0.02f) {
        fun hit(kind: Int) = map.sinceLast(kind, now, 600L)?.let { exp(-it / 110f) } ?: 0f
        val k = hit(Onset.KICK)
        val s = hit(Onset.SNARE)
        slash(20f - 34f * k, BAND_TOP, BAND_LOW, 14f + 116f * k, FanartInk.Accent, 1f)
        slash(PAGE - 270f + 34f * s, BAND_TOP, BAND_LOW, 14f + 116f * s, FanartInk.Light, 1f)
    }
    // The bass walks from the left, and the newest note is where the light slash is.
    if (bass == null || bass.steps.isEmpty()) return
    val head = now / PARTS_FRAME_MS.toFloat()
    val px = BASS_SPEED * PARTS_FRAME_MS
    fun y(key: Float) = BASS_FOOT - (key - bass.low) / (bass.high - bass.low) * (BASS_FOOT - BASS_TOP)
    val path = Path()
    var end = Int.MIN_VALUE
    var tip: Offset? = null
    var i = bass.first((head - (BASS_HEAD + 60f) / px).toInt())
    while (i < bass.steps.size && bass.steps[i].from <= head) {
        val s = bass.steps[i++]
        val a = Offset(BASS_HEAD + (s.from - head) * px, y(s.key))
        val b = Offset(BASS_HEAD + (minOf(s.to.toFloat(), head) - head) * px, a.y)
        if (s.from - end > BASS_GAP) path.moveTo(a.x, a.y) else path.lineTo(a.x, a.y)
        path.lineTo(b.x, b.y)
        end = s.to
        tip = b.takeIf { head - s.to < 4f }
    }
    val loud = parts.level(Part.Bass, now)
    drawPath(path, FanartInk.Accent, alpha = alpha, style = Stroke(12f + 22f * loud, join = StrokeJoin.Miter))
    tip?.let { val r = 26f + 30f * loud; slash(it.x - r * 0.6f, it.y - r, it.y + r, r * 0.8f, FanartInk.Light, 1f) }
}

private const val BAND_TOP = 160f
private const val BAND_LOW = 895f

/** The one word that is sung, in the weight of the voice. When the voice has gone from it, it is thin. */
internal fun DrawScope.voiced(s: ShowScene, now: Long, alpha: Float, front: Boolean, ink: Color, sungInk: Color, parts: SongParts?) {
    val i = s.words.indexOfLast { it.word.fromMs <= now }.coerceAtLeast(0)
    val w = s.words[i]
    if (w.cell.front != front || w.weights.isEmpty()) return
    val sings = now >= w.word.fromMs && now < w.word.toMs + 120L
    val loud = parts?.takeIf { it.has(now) }?.level(Part.Voice, now) ?: if (sings) 0.6f else 0f
    val at = if (now < w.word.fromMs) 0 else (loud * (w.weights.size - 1) * 1.15f).roundToInt().coerceIn(0, w.weights.lastIndex)
    val laid = w.weights[at]
    val k = w.cell.size / SET
    val since = now - w.word.fromMs
    val near = 1f + 0.06f * loud
    val shadow = if (front) Shadow(FanartInk.Dark.copy(alpha = 0.75f * alpha), Offset.Zero, 30f / k) else null
    withTransform({
        translate(w.cell.x + w.cell.width / 2f, w.cell.base)
        scale(near, near, Offset(0f, -w.cell.size * FanartShowRules.CAP / 2f))
        scale(k, k, Offset.Zero)
        translate(-laid.size.width / 2f, 0f)
    }) { drawText(laid, if (since in 0L..90L) sungInk else ink, Offset(0f, -laid.firstBaseline), alpha * if (sings || i == 0 && since < 0) 1f else 0.55f, shadow) }
}
