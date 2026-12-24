// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

/**
 * fork:lyric-show - who in a picture is cut out, from the model MODNet (a jacket white on white, loose hair, and no shadow on
 * the wall). Two models and a repair for shadows were here before it, and tore clothes. Tested by CutoutPeopleTest.
 */
internal object CutoutPeople {
    private const val SURE = 0.75f
    /** A face this much smaller than the largest is somebody in the crowd. */
    private const val MAIN = 0.55f
    private const val WHOLE = 0.88f
    private const val FAINT = 0.03f
    /** More than this share of somebody round it, and a region is a part of them. */
    private const val HOLE = 0.62f

    fun main(faces: List<FanartShowRules.Box>): List<FanartShowRules.Box> {
        val tallest = faces.maxOfOrNull { it.bottom - it.top } ?: return emptyList()
        return faces.filter { it.bottom - it.top >= tallest * MAIN }
    }

    /**
     * One matte from two looks at the same picture ([w] x [h]). [shape]: the small look, which knows what belongs to somebody.
     * [fine]: the large one, with finer edges, but it takes a dark wall for a person and leaves holes elsewhere. So the edge is
     * from both, and of the rest only what lies in a hole or a bay of the shape is taken over: a region that has more of
     * somebody round it than of the wall.
     */
    fun join(shape: FloatArray, fine: FloatArray, w: Int, h: Int): FloatArray {
        val out = FloatArray(w * h) { i ->
            val x = i % w
            var least = 1f
            var most = 0f
            for (j in intArrayOf(i, if (x > 0) i - 1 else i, if (x < w - 1) i + 1 else i, if (i >= w) i - w else i, if (i < w * (h - 1)) i + w else i)) {
                least = minOf(least, shape[j])
                most = maxOf(most, shape[j])
            }
            // On the edge both have a say; elsewhere the shape alone.
            if (most > 0.08f && least < 0.92f) (shape[i] + fine[i]) / 2f else shape[i]
        }
        val seen = BooleanArray(w * h)
        val region = IntArray(w * h)
        for (start in 0 until w * h) {
            if (seen[start] || fine[start] <= 0.5f || shape[start] > 0.5f) continue
            var size = 1
            var done = 0
            var body = 0
            var wall = 0
            region[0] = start
            seen[start] = true
            while (done < size) {
                val i = region[done++]
                val x = i % w
                for (j in intArrayOf(if (x > 0) i - 1 else -1, if (x < w - 1) i + 1 else -1, i - w, i + w)) {
                    if (j !in 0 until w * h) continue
                    if (shape[j] > 0.5f) body++ else if (fine[j] <= 0.5f) wall++ else if (!seen[j]) {
                        seen[j] = true
                        region[size++] = j
                    }
                }
            }
            if (body > (body + wall) * HOLE) for (k in 0 until size) out[region[k]] = maxOf(out[region[k]], fine[region[k]])
        }
        return out
    }

    /**
     * Of the matte [both] ([w] x [h]) only those with a main face: the crowd is not cut out. Null: a face in it is not whole, so
     * nobody is cut out. With no face, a figure that is alone, and nobody of a stage full of dancers.
     */
    fun withFaces(both: FloatArray, w: Int, h: Int, faces: List<FanartShowRules.Box>): FloatArray? {
        val heads = main(faces)
        if (heads.isEmpty()) return both.takeIf { alone(it, w, h) }

        // From each main face to all that is one with it.
        val kept = BooleanArray(w * h)
        var ring = ArrayList<Int>()
        for (f in heads) {
            var sum = 0f
            var n = 0
            val cx = (f.left + f.right) / 2f * w
            val cy = (f.top + f.bottom) / 2f * h
            val rx = (f.right - f.left) * 0.36f * w
            val ry = (f.bottom - f.top) * 0.4f * h
            for (y in maxOf(0, (cy - ry).toInt())..minOf(h - 1, (cy + ry).toInt())) for (x in maxOf(0, (cx - rx).toInt())..minOf(w - 1, (cx + rx).toInt())) {
                val dx = (x - cx) / rx
                val dy = (y - cy) / ry
                if (dx * dx + dy * dy > 1f) continue
                val i = y * w + x
                sum += both[i]
                n++
                if (both[i] > SURE && !kept[i]) {
                    kept[i] = true
                    ring += i
                }
            }
            if (n == 0 || sum / n < WHOLE) return null
        }
        /** One point further, where there is more than [least] of somebody. */
        fun further(least: Float) {
            val next = ArrayList<Int>()
            for (i in ring) {
                val x = i % w
                for (j in intArrayOf(if (x > 0) i - 1 else i, if (x < w - 1) i + 1 else i, i - w, i + w)) if (j in kept.indices && !kept[j] && both[j] > least) {
                    kept[j] = true
                    next += j
                }
            }
            ring = next
        }
        while (ring.isNotEmpty()) further(SURE)
        // Then out through what is soft: loose hair and the edge itself, a little way, along the matte and never across it.
        for (i in kept.indices) if (kept[i]) ring += i
        repeat(w / 28) { if (ring.isNotEmpty()) further(FAINT) }
        return FloatArray(w * h) { if (kept[it]) both[it] else 0f }
    }

    /** Whether what is in front hangs together, all but a few specks. */
    private fun alone(map: FloatArray, w: Int, h: Int): Boolean {
        val left = BooleanArray(w * h) { map[it] > 0.5f }
        val whole = left.count { it }
        val todo = IntArray(whole)
        var largest = 0
        for (start in left.indices) {
            if (!left[start]) continue
            var size = 1
            var done = 0
            todo[0] = start
            left[start] = false
            while (done < size) {
                val i = todo[done++]
                val x = i % w
                for (j in intArrayOf(if (x > 0) i - 1 else i, if (x < w - 1) i + 1 else i, i - w, i + w)) if (j in left.indices && left[j]) {
                    left[j] = false
                    todo[size++] = j
                }
            }
            largest = maxOf(largest, size)
        }
        return whole > 0 && largest >= whole * 0.85f
    }
}
