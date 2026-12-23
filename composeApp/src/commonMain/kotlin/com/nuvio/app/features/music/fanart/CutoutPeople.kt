// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

/**
 * fork:lyric-show - who in a picture is cut out, from two models: one finds what the picture is of, with good edges but not
 * always whole (it lost half a face of The Blues Brothers), the other finds people, coarsely. Tested by CutoutPeopleTest.
 */
internal object CutoutPeople {
    private const val SURE = 0.75f
    /** A face this much smaller than the largest is somebody in the crowd. */
    private const val MAIN = 0.55f
    private const val WHOLE = 0.88f

    fun main(faces: List<FanartShowRules.Box>): List<FanartShowRules.Box> {
        val tallest = faces.maxOfOrNull { it.bottom - it.top } ?: return emptyList()
        return faces.filter { it.bottom - it.top >= tallest * MAIN }
    }

    /**
     * The [subject] ([side] squared), made whole with the [people] ([small] squared), and only those with a main face: the
     * crowd behind them is not cut out. Null: a face in it is not whole, so nobody is cut out. With no face, the subject.
     */
    fun together(subject: FloatArray, side: Int, people: FloatArray?, small: Int, faces: List<FanartShowRules.Box>): FloatArray? {
        val heads = main(faces)
        if (heads.isEmpty()) return subject
        // The coarse map is taken in by a point, so that the good edges stay the edges.
        val inner = people?.let { CutoutRules.resize(FloatArray(small * small) { i ->
            var least = 1f
            for (y in maxOf(0, i / small - 1)..minOf(small - 1, i / small + 1)) for (x in maxOf(0, i % small - 1)..minOf(small - 1, i % small + 1)) least = minOf(least, it[y * small + x])
            least
        }, small, small, side, side) }
        val both = if (inner == null) subject else FloatArray(side * side) { maxOf(subject[it], inner[it]) }

        // From each main face to all that is surely one with it.
        val kept = BooleanArray(side * side)
        val todo = ArrayDeque<Int>()
        fun oval(f: FanartShowRules.Box, each: (Int) -> Unit) {
            val cx = (f.left + f.right) / 2f * side
            val cy = (f.top + f.bottom) / 2f * side
            val rx = (f.right - f.left) * 0.36f * side
            val ry = (f.bottom - f.top) * 0.4f * side
            for (y in maxOf(0, (cy - ry).toInt())..minOf(side - 1, (cy + ry).toInt())) for (x in maxOf(0, (cx - rx).toInt())..minOf(side - 1, (cx + rx).toInt())) {
                val dx = (x - cx) / rx
                val dy = (y - cy) / ry
                if (dx * dx + dy * dy <= 1f) each(y * side + x)
            }
        }
        for (f in heads) {
            var sum = 0f
            var n = 0
            oval(f) { i ->
                sum += both[i]
                n++
                if (both[i] > SURE && !kept[i]) {
                    kept[i] = true
                    todo += i
                }
            }
            if (n == 0 || sum / n < WHOLE) return null
        }
        while (todo.isNotEmpty()) {
            val i = todo.removeFirst()
            val x = i % side
            for (j in intArrayOf(if (x > 0) i - 1 else i, if (x < side - 1) i + 1 else i, i - side, i + side)) if (j in kept.indices && !kept[j] && both[j] > SURE) {
                kept[j] = true
                todo += j
            }
        }
        // A little further out than what is sure: that is where the edge is.
        val room = CutoutShadow.spread(kept, side, side, maxOf(1, side / 80), grow = true)
        return FloatArray(side * side) { if (room[it]) both[it] else 0f }
    }
}
