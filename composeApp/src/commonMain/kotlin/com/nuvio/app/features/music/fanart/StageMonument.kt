package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Cell
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import kotlin.math.abs
import kotlin.math.min

/** Monument only earns the shot when the cutout can actually pass in front of a large word,
 *  and every word of the original line can remain readable outside every face.
 *  All coordinates are on the existing Stage canvas. The boxes here are measured limits, never drawn. */
internal object MonumentRules {
    data class Glyph(val width: Float, val ascent: Float, val descent: Float)
    data class Plan(val word: Int, val scenery: Cell, val foreground: List<Cell>)

    fun keyword(s: Scene): Int? {
        if (s.kind != FanartShowRules.Kind.Line || s.words.size !in 2..7 ||
            s.words.last().toMs - s.words.first().fromMs < 2300L || StageReview.fast(s)) return null
        return s.words.indices.filter { i ->
            val w = s.words[i]
            w.text.count(Char::isLetter) in 3..10 && w.toMs - w.fromMs >= 280L
        }.maxByOrNull { i ->
            val w = s.words[i]
            w.text.count(Char::isLetter) * 140L + (w.toMs - w.fromMs).coerceAtMost(1400L)
        }
    }

    private fun rect(cell: Cell, glyph: Glyph): Box = Box(
        cell.x, cell.base - cell.size * glyph.ascent,
        cell.x + cell.width, cell.base + cell.size * glyph.descent
    )
    private fun expand(b: Box, d: Float) = Box(b.left - d,b.top - d,b.right + d,b.bottom + d)
    private fun inside(b: Box, room: Box) = b.left >= room.left && b.right <= room.right && b.top >= room.top && b.bottom <= room.bottom

    fun plan(word: Int, glyphs: List<Glyph>, giant: Glyph, faces: List<Box>, tall: Float, cover: (Box) -> Float): Plan? {
        if (word !in glyphs.indices || faces.isEmpty() || tall < 640f ||
            (glyphs + giant).any { !it.width.isFinite() || it.width <= 0f || !it.ascent.isFinite() || !it.descent.isFinite() }) return null
        // Chrome and the native Stage's lyric slash both have room. Do not stretch a word to hit an edge.
        val safe = Box(76f, min(142f,tall*.14f), PAGE-76f, tall-min(160f,tall*.15f))
        val full = Box(70f, 70f, PAGE-70f, tall-70f)
        val heads = faces.map { expand(it, 42f) }
        if (faces.any { !inside(it, full) }) return null
        val top = heads.minOf { it.top }.coerceAtMost(safe.bottom)
        val bottom = heads.maxOf { it.bottom }.coerceAtLeast(safe.top)
        val left = heads.minOf { it.left }.coerceAtMost(safe.right)
        val right = heads.maxOf { it.right }.coerceAtLeast(safe.left)
        val options = listOf(
            safe.copy(top = bottom), safe.copy(bottom = top),
            safe.copy(right = left), safe.copy(left = right)
        )
        val asc = glyphs.maxOf { it.ascent }
        val desc = glyphs.maxOf { it.descent }
        val lead = asc + desc + .14f
        var best: Pair<Plan,Float>? = null
        for ((i,room) in options.withIndex()) {
            val width = room.right-room.left
            val height = room.bottom-room.top
            if (width < 360f || height < 110f) continue
            // Reuse the Director's existing readable row fitter; actual font metrics govern vertical spacing.
            val (_,rows) = DuelRules.rows(glyphs.map { it.width }, width-48f, height-48f, 180f)
            val widest = rows.maxOf { row -> row.sumOf { glyphs[it].width.toDouble() }.toFloat() + (row.last-row.first)*FanartShowRules.GAP }
            val size = minOf((width-48f)/widest, (height-48f)/(lead*rows.size), 180f)
            if (size < 78f) continue
            val y = (room.top+room.bottom-lead*rows.size*size)/2f + size*asc
            val words = rows.flatMapIndexed { r,row ->
                val w = (row.sumOf { glyphs[it].width.toDouble() }.toFloat() + (row.last-row.first)*FanartShowRules.GAP)*size
                var x = (room.left+room.right-w)/2f
                row.map { n -> Cell(x,y+r*lead*size,size,glyphs[n].width*size,r,true).also { x += (glyphs[n].width+FanartShowRules.GAP)*size } }
            }
            if (words.size != glyphs.size || words.indices.any { n ->
                val b = expand(rect(words[n],glyphs[n]), 16f)
                !inside(b,safe) || heads.any { it.shared(b) > 0f }
            }) continue
            // Leave a genuine scenic band beside the whole foreground line. We can choose to
            // place the giant nearer either face or the middle, but it must be partly occluded.
            val foreground = Box(words.indices.minOf { rect(words[it],glyphs[it]).left },words.indices.minOf { rect(words[it],glyphs[it]).top },
                words.indices.maxOf { rect(words[it],glyphs[it]).right },words.indices.maxOf { rect(words[it],glyphs[it]).bottom })
            val backdrop = when(i) {
                0 -> full.copy(bottom = foreground.top-35f)
                1 -> full.copy(top = foreground.bottom+35f)
                2 -> full.copy(left = foreground.right+35f)
                else -> full.copy(right = foreground.left-35f)
            }
            val gSize = minOf((backdrop.right-backdrop.left)/giant.width, (backdrop.bottom-backdrop.top)/(giant.ascent+giant.descent), 660f) * .95f
            if (gSize < 270f) continue
            for (centre in listOf(.5f,.32f,.68f)) {
                val w = giant.width*gSize
                val h = (giant.ascent+giant.descent)*gSize
                val x = backdrop.left+(backdrop.right-backdrop.left-w)*centre
                val y0 = backdrop.top+(backdrop.bottom-backdrop.top-h)*.5f
                val cell = Cell(x,y0+giant.ascent*gSize,gSize,w,0,false)
                val b = rect(cell,giant)
                if (!inside(b,full)) continue
                val blocked = cover(b)
                // Too little overlap is a flat title; too much is an unreadable hidden word.
                if (!blocked.isFinite() || blocked !in .08f.. .64f) continue
                val score = size*1.2f + gSize - 150f*abs(blocked-.29f)
                if (score > (best?.second ?: 0f)) best = Plan(word,cell,words) to score
            }
        }
        return best?.first
    }
}
