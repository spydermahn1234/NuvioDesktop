// FORK UI (Spyder): a local final-check pass for Stage's picture and trivia.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Geometry only. No image generation, network, new AI requests, or per-frame image analysis. */
internal object StageQuality {
    const val WIDTH = 1920f
    const val HEIGHT = 1080f
    private const val HEAD_ROOM = 72f
    private const val EDGE = 32f
    private const val POP_GAP = 28f

    data class Grade(val score: Float, val clear: Boolean)
    data class Occupancy(val faces: List<Box> = emptyList(), val lyrics: List<Box> = emptyList())
    enum class Anchor(val horizontal: Float, val vertical: Float) {
        TopLeft(-1f, -1f), Top(0f, -1f), TopRight(1f, -1f),
        Left(-1f, 0f), Right(1f, 0f),
        BottomLeft(-1f, 1f), Bottom(0f, 1f), BottomRight(1f, 1f),
    }
    data class Placement(
        val x: Float, val y: Float, val width: Int, val rows: Int, val height: Float,
        val anchor: Anchor, val screenHeight: Float, val chrome: Boolean, val grade: Grade,
    )

    private fun Box.finite() = listOf(left, top, right, bottom).all { it.isFinite() } && area > 0f
    private fun expand(b: Box, by: Float) = Box(b.left - by, b.top - by, b.right + by, b.bottom + by)
    private fun screen(tall: Float, margin: Float) = Box(margin, margin, WIDTH - margin, tall - margin)
    private fun union(boxes: List<Box>): Box? = boxes.filter { it.finite() }.takeIf { it.isNotEmpty() }?.let {
        Box(it.minOf { b -> b.left }, it.minOf { b -> b.top }, it.maxOf { b -> b.right }, it.maxOf { b -> b.bottom })
    }

    /** Uses the same cover/framing transform as FanartShow.crop, but checks every detected face. */
    fun faces(facts: PictureFacts?, frame: PictureFrame = PictureFrame.NONE, tall: Float = HEIGHT): List<Box> {
        if (facts == null || facts.width <= 0 || facts.height <= 0 || !tall.isFinite() || tall <= 0f ||
            !frame.scale.isFinite() || frame.scale <= 0f || !frame.x.isFinite() || !frame.y.isFinite()) return emptyList()
        val s = max(WIDTH / facts.width, tall / facts.height) * frame.scale
        val w = facts.width * s
        val h = facts.height * s
        val x = (WIDTH - w) / 2f + frame.x
        val y = (tall - h) / 2f + frame.y
        return facts.faces.filter { it.finite() }.map { Box(x + it.left * w, y + it.top * h, x + it.right * w, y + it.bottom * h) }
    }

    fun framingGrade(facts: PictureFacts?, frame: PictureFrame, tall: Float = HEIGHT): Grade {
        val heads = faces(facts, frame, tall)
        if (heads.isEmpty()) return Grade(50f, false) // Unknown, not a claim that the shot is safe.
        val safe = screen(tall, min(HEAD_ROOM, tall * .09f))
        val worst = heads.maxOf { 1f - (it.shared(safe) / it.area).coerceIn(0f, 1f) }
        val actual = heads.maxOf { 1f - (it.shared(screen(tall, 0f)) / it.area).coerceIn(0f, 1f) }
        return Grade((100f - worst * 55f - actual * 45f).coerceIn(0f, 100f), worst <= .001f)
    }

    // Only pan through real surplus pixels. A matched face can never authorise empty margins.
    fun cover(width: Int, height: Int, tall: Float, requested: PictureFrame): PictureFrame {
        if (width <= 0 || height <= 0 || !tall.isFinite() || tall <= 0f ||
            !requested.scale.isFinite() || !requested.x.isFinite() || !requested.y.isFinite()) return PictureFrame.NONE
        val zoom = max(1f, requested.scale)
        val s = max(WIDTH / width, tall / height) * zoom
        val dx = max(0f, (width * s - WIDTH) / 2f)
        val dy = max(0f, (height * s - tall) / 2f)
        return PictureFrame(zoom, requested.x.coerceIn(-dx, dx), requested.y.coerceIn(-dy, dy))
    }

    /** Grade faces only after enforcing full coverage, including the preferred match-cut. */
    fun frame(facts: PictureFacts?, preferred: PictureFrame = PictureFrame.NONE, tall: Float = HEIGHT): PictureFrame {
        if (facts == null || facts.width <= 0 || facts.height <= 0 || !tall.isFinite() || tall <= 0f) return PictureFrame.NONE
        fun bounded(f: PictureFrame) = cover(facts.width, facts.height, tall, f)
        val target = bounded(preferred)
        if (framingGrade(facts, target, tall).clear) return target
        val heads = faces(facts, PictureFrame.NONE, tall)
        val bounds = union(heads) ?: return target
        val safe = screen(tall, min(HEAD_ROOM, tall * .09f))
        val maxFit = min((safe.right - safe.left) / (bounds.right - bounds.left),
            (safe.bottom - safe.top) / (bounds.bottom - bounds.top))
        val fit = min(target.scale, maxFit).coerceAtLeast(1f)
        fun centred(scale: Float): PictureFrame {
            val l = WIDTH / 2f + (bounds.left - WIDTH / 2f) * scale
            val r = WIDTH / 2f + (bounds.right - WIDTH / 2f) * scale
            val t = tall / 2f + (bounds.top - tall / 2f) * scale
            val b = tall / 2f + (bounds.bottom - tall / 2f) * scale
            val dxMin = safe.left - l; val dxMax = safe.right - r
            val dyMin = safe.top - t; val dyMax = safe.bottom - b
            val dx = if (dxMin <= dxMax) target.x.coerceIn(dxMin, dxMax) else (dxMin + dxMax) / 2f
            val dy = if (dyMin <= dyMax) target.y.coerceIn(dyMin, dyMax) else (dyMin + dyMax) / 2f
            return bounded(PictureFrame(scale, dx, dy))
        }
        val candidates = listOf(target, PictureFrame.NONE, centred(target.scale), centred(1f), centred(fit), centred(max(1f, fit * .997f)))
        return candidates.maxWith(compareBy<PictureFrame> { framingGrade(facts, it, tall).score }
            .thenBy { if (framingGrade(facts, it, tall).clear) 1 else 0 }
            .thenBy { -abs(it.scale - target.scale) - (abs(it.x - target.x) + abs(it.y - target.y)) / WIDTH })
    }

    /** Source-edge faces are a warning for the shot list. A safely reframed group is not a bad photograph. */
    fun artPenalty(facts: PictureFacts?): Float {
        if (facts == null || facts.faces.isEmpty()) return 0f
        val sourceEdges = facts.faces.count { it.left < .008f || it.top < .008f || it.right > .992f || it.bottom > .992f }
        val f = frame(facts)
        return sourceEdges * .75f + (100f - framingGrade(facts, f).score) / 25f
    }

    /** Actual measured lyric cells, expanded for the established motion and glyph descenders.
     * Special whole-line acts may take substantially more space; reserve their canvas in that case.
     */
    fun words(cells: List<FanartShowRules.Cell>, broad: Boolean, tall: Float): List<Box> {
        if (cells.isEmpty()) return emptyList()
        if (broad) return listOf(Box(36f, 118f, WIDTH - 36f, min(tall - 36f, 930f)))
        return cells.map { c ->
            val motion = 30f + c.size * .12f
            expand(Box(c.x, c.base - c.size * .82f, c.x + c.width, c.base + c.size * .26f), motion)
        }.filter { it.finite() }
    }

    /** Grade a conservative footprint: a face wins over a lyric, and both win over corner preference. */
    private fun popupGrade(box: Box, occupancy: Occupancy, tall: Float): Grade {
        val bounds = expand(box, POP_GAP)
        val total = bounds.area.coerceAtLeast(1f)
        val face = occupancy.faces.filter { it.finite() }.maxOfOrNull { f -> bounds.shared(expand(f, 18f)) / f.area.coerceAtLeast(1f) } ?: 0f
        val words = occupancy.lyrics.filter { it.finite() }.sumOf { bounds.shared(it).toDouble() }.toFloat() / total
        val off = 1f - bounds.shared(screen(tall, 0f)) / total
        val clear = face <= .0001f && words <= .0001f && off <= .0001f
        return Grade((100f - 80f * face.coerceAtMost(1f) - 45f * words.coerceAtMost(1f) - 100f * off).coerceAtLeast(0f), clear)
    }

    private fun heightOf(rows: Int): Float = when (rows) { 3 -> 220f; 4 -> 260f; else -> 300f }
    private fun withChrome(occupancy: Occupancy, tall: Float, chrome: Boolean): Occupancy =
        if (!chrome) occupancy else occupancy.copy(lyrics = occupancy.lyrics +
            listOf(Box(0f, 0f, WIDTH, 120f), Box(0f, tall - 120f, WIDTH, tall)))

    /** Avoid jumping on a metadata refresh: move again only when the new choice materially improves the shot. */
    fun revise(previous: Placement?, occupancy: Occupancy, preferred: Int, tall: Float, chrome: Boolean,
               coachedAnchor: Anchor? = null): Placement {
        val fresh = placement(occupancy, preferred, tall, chrome, coachedAnchor)
        // Chrome appearing/disappearing changes the perimeter itself, not just the occupancy.
        if (previous == null || previous.chrome != chrome || previous.screenHeight != fresh.screenHeight) return fresh
        val box = Box(previous.x, previous.y, previous.x + previous.width, previous.y + previous.height)
        val grade = popupGrade(box, withChrome(occupancy, tall, chrome), tall)
        return if (grade.clear || (!fresh.grade.clear && fresh.grade.score <= grade.score + 8f))
            previous.copy(grade = grade) else fresh
    }

    /** Stable for a bubble's whole planned lifetime: measure once, try corners, then edges and narrower layouts.
     * Never suppress trivia; when nothing is completely clear choose the least obstructive position.
     */
    fun placement(occupancy: Occupancy, preferred: Int, tall: Float = HEIGHT, chrome: Boolean = false,
                  coachedAnchor: Anchor? = null): Placement {
        val h = tall.coerceAtLeast(320f)
        val gutter = if (chrome) 148f else EDGE
        val occupied = withChrome(occupancy, h, chrome)
        val candidates = ArrayList<Pair<Placement, Float>>()
        for ((width, rows) in listOf(800 to 3, 620 to 4, 480 to 6)) {
            val actualH = heightOf(rows).coerceAtMost(h - 2 * EDGE)
            val top = min(gutter, (h - actualH) / 2)
            val bottom = (h - actualH - top).coerceAtLeast(top)
            val ys = listOf(top, bottom, (top + bottom) / 2f, top + (bottom - top) * .25f, top + (bottom - top) * .75f).distinct()
            val left = 56f
            val right = WIDTH - width - left
            val centre = (WIDTH - width) / 2f
            fun offer(x: Float, y: Float, anchor: Anchor, corner: Int? = null) {
                val grade = popupGrade(Box(x, y, x + width, y + actualH), occupied, h)
                // A clear corner is preferable to a clear side; free space still wins over taste.
                val taste = (if (width == 800) 5f else if (width == 620) 2f else 0f) +
                    (if (corner != null) 8f else 0f) + (if (corner == preferred) 1f else 0f)
                candidates += Placement(x, y, width, rows, actualH, anchor, h, chrome, grade) to taste
            }
            offer(left, top, Anchor.TopLeft, 3)
            offer(right, top, Anchor.TopRight, 1)
            offer(left, bottom, Anchor.BottomLeft, 0)
            offer(right, bottom, Anchor.BottomRight, 2)
            offer(centre, top, Anchor.Top)
            offer(centre, bottom, Anchor.Bottom)
            // A blocked corner may use a side, but never an interior position.
            for (y in ys.filter { it > top && it < bottom }) {
                offer(left, y, Anchor.Left)
                offer(right, y, Anchor.Right)
            }
        }
        val order = compareBy<Pair<Placement, Float>> { if (it.first.grade.clear) 1 else 0 }
            .thenBy { it.first.grade.score }.thenBy { it.second }
        val local = candidates.maxWith(order).first
        // Only break a tie between equally safe, equally readable footprints. Never narrow a
        // bubble, accept an obstruction, change its timing or hide it to honour a learned edge.
        // An unknown portrait is not verified space: keep the ordinary layout when no face is measured.
        return if (coachedAnchor == null || !local.grade.clear || occupancy.faces.none { it.finite() }) local else candidates.filter {
            val p = it.first
            p.anchor == coachedAnchor && p.grade.clear && p.width == local.width &&
                p.grade.score >= local.grade.score
        }.maxWithOrNull(order)?.first ?: local
    }
}
