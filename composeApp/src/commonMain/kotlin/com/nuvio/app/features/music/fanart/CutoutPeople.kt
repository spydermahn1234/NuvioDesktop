// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

/**
 * fork:lyric-show - who in a picture is cut out, and above all when nobody is. The model (BiRefNet) looks twice: at the whole
 * picture, and closer, in a mirror (and a third time when these differ). What it knows it sees both times; where it guesses (black hair on a black wall) it guesses
 * differently. Half a head is worse than nobody, so then nobody is cut out. Tested by CutoutPeopleTest.
 */
internal object CutoutPeople {
    /** A face this much smaller than the largest is somebody in the crowd. */
    private const val MAIN = 0.55f
    /** Of the points either look has, this many must be in both. */
    private const val ALIKE = 0.93f
    /** Of a head, hat and hair, this much may be in only one of them. */
    private const val HEAD_APART = 0.035f
    private const val HEAD_ROUGH = 0.09f
    private const val WHOLE = 0.88f
    private const val NONE = 0.12f
    /** More than this share of somebody round it, and a region is a part of them. */
    private const val HOLE = 0.62f
    /** Of the largest: anything smaller that stands alone is a speck. */
    private const val SPECK = 0.04f
    /** A shape that fills its own frame like this is a poster or a record sleeve. */
    private const val SHEET = 0.88f

    fun main(faces: List<FanartShowRules.Box>): List<FanartShowRules.Box> {
        val tallest = faces.maxOfOrNull { it.bottom - it.top } ?: return emptyList()
        return faces.filter { it.bottom - it.top >= tallest * MAIN }
    }

    /** One shape from the look at the [whole] picture and the [close] one ([w] x [h]); null when it is not sure of it. */
    fun of(whole: FloatArray, close: FloatArray, w: Int, h: Int, faces: List<FanartShowRules.Box>): FloatArray? {
        if (!alike(whole, close, w, h, main(faces))) return null
        return checked(join(close, whole, w, h), w, h, faces)
    }

    /**
     * The same from three looks, when two were not enough: of each point the one in the middle, so what a single look adds
     * (somebody behind them) or leaves out (the top of a hat) does not count. One look must be nearly the same as that, and a
     * second one much like it.
     */
    fun ofThree(a: FloatArray, b: FloatArray, c: FloatArray, w: Int, h: Int, faces: List<FanartShowRules.Box>): FloatArray? {
        val middle = FloatArray(w * h) { maxOf(minOf(a[it], b[it]), minOf(maxOf(a[it], b[it]), c[it])) }
        val looks = listOf(a, b, c)
        if (looks.none { alike(it, middle, w, h, main(faces)) } || looks.count { alike(it, middle, w, h, main(faces), HEAD_ROUGH) } < 2) return null
        return checked(middle, w, h, faces)
    }

    private fun checked(shape: FloatArray, w: Int, h: Int, faces: List<FanartShowRules.Box>): FloatArray? {
        val heads = main(faces)
        val both = withoutSpecks(shape, w, h)
        // Each main face is all in it, or it is somebody who was left out altogether.
        val held = heads.map { held(both, w, h, it) }
        if (held.any { it > NONE && it < WHOLE } || (held.isNotEmpty() && held.none { it >= WHOLE })) return null
        return both.takeUnless { heads.isEmpty() && isSheet(it, w, h) }
    }

    /** The head round a face, with hair and a hat. */
    private fun head(f: FanartShowRules.Box): FanartShowRules.Box {
        val across = (f.right - f.left) * 0.45f
        val high = f.bottom - f.top
        return FanartShowRules.Box((f.left - across).coerceAtLeast(0f), (f.top - high * 0.6f).coerceAtLeast(0f), (f.right + across).coerceAtMost(1f), f.bottom)
    }

    fun alike(a: FloatArray, b: FloatArray, w: Int, h: Int, heads: List<FanartShowRules.Box>, most: Float = HEAD_APART): Boolean {
        var either = 0
        var both = 0
        for (i in a.indices) {
            val one = a[i] > 0.5f
            val two = b[i] > 0.5f
            if (one || two) either++
            if (one && two) both++
        }
        if (either == 0 || both < either * ALIKE) return false
        return heads.all { apart(a, b, w, h, head(it)) <= most }
    }

    /** How much of what is in [part] only one of the two has. */
    fun apart(a: FloatArray, b: FloatArray, w: Int, h: Int, part: FanartShowRules.Box): Float {
        var either = 0
        var one = 0
        for (y in (part.top * h).toInt() until minOf(h, (part.bottom * h).toInt() + 1)) for (x in (part.left * w).toInt() until minOf(w, (part.right * w).toInt() + 1)) {
            val i = y * w + x
            val inA = a[i] > 0.5f
            val inB = b[i] > 0.5f
            if (inA || inB) either++
            if (inA != inB) one++
        }
        return if (either == 0) 0f else one / either.toFloat()
    }

    /**
     * The edge is from both looks. Of the rest [shape] decides, but what only [other] has is taken over when it lies in a hole
     * or a bay of the shape: a region with more of somebody round it than of the wall (the plate on a guitar).
     */
    fun join(shape: FloatArray, other: FloatArray, w: Int, h: Int): FloatArray {
        val out = FloatArray(w * h) { i ->
            val x = i % w
            var least = 1f
            var most = 0f
            for (j in intArrayOf(i, if (x > 0) i - 1 else i, if (x < w - 1) i + 1 else i, if (i >= w) i - w else i, if (i < w * (h - 1)) i + w else i)) {
                least = minOf(least, shape[j])
                most = maxOf(most, shape[j])
            }
            // Loose hair is soft in both; a hard edge that lies elsewhere in the other is not made soft.
            if (most > 0.08f && least < 0.92f && kotlin.math.abs(shape[i] - other[i]) < 0.6f) (shape[i] + other[i]) / 2f else shape[i]
        }
        regions(w, h, { other[it] > 0.5f && shape[it] <= 0.5f }) { region, size ->
            var body = 0
            var wall = 0
            for (k in 0 until size) around(region[k], w, h) { j -> if (shape[j] > 0.5f) body++ else if (other[j] <= 0.5f) wall++ }
            if (body > (body + wall) * HOLE) for (k in 0 until size) out[region[k]] = maxOf(out[region[k]], other[region[k]])
        }
        return out
    }

    private fun withoutSpecks(map: FloatArray, w: Int, h: Int): FloatArray {
        // By what is faint too: loose hair hangs together with a head only by its faint parts.
        val found = ArrayList<IntArray>()
        regions(w, h, { map[it] > 0.03f }) { region, size -> found += region.copyOf(size) }
        val largest = found.maxOfOrNull { it.size } ?: return map
        val out = map.copyOf()
        for (r in found) if (r.size < largest * SPECK) for (i in r) out[i] = 0f
        return out
    }

    /** How much of a face is in [map], by its middle. */
    private fun held(map: FloatArray, w: Int, h: Int, f: FanartShowRules.Box): Float {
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
            sum += map[y * w + x]
            n++
        }
        return if (n == 0) 0f else sum / n
    }

    private fun isSheet(map: FloatArray, w: Int, h: Int): Boolean {
        val b = frame(map, w, h) ?: return false
        return map.count { it > 0.5f } > (b[2] - b[0]) * (b[3] - b[1]) * SHEET
    }

    /** Left, top, right and bottom of what is in [map], in points; null when nothing is. */
    fun frame(map: FloatArray, w: Int, h: Int): IntArray? {
        var left = w
        var top = h
        var right = 0
        var bottom = 0
        for (y in 0 until h) for (x in 0 until w) if (map[y * w + x] > 0.5f) {
            left = minOf(left, x)
            right = maxOf(right, x + 1)
            top = minOf(top, y)
            bottom = y + 1
        }
        return if (right <= left) null else intArrayOf(left, top, right, bottom)
    }

    private inline fun around(i: Int, w: Int, h: Int, each: (Int) -> Unit) {
        val x = i % w
        if (x > 0) each(i - 1)
        if (x < w - 1) each(i + 1)
        if (i >= w) each(i - w)
        if (i < w * (h - 1)) each(i + w)
    }

    /** Each part that hangs together of the points that [take] wants. The array is used again for the next one. */
    private inline fun regions(w: Int, h: Int, take: (Int) -> Boolean, each: (IntArray, Int) -> Unit) {
        val left = BooleanArray(w * h) { take(it) }
        val region = IntArray(w * h)
        for (start in left.indices) {
            if (!left[start]) continue
            var size = 1
            var done = 0
            region[0] = start
            left[start] = false
            while (done < size) around(region[done++], w, h) { j ->
                if (left[j]) {
                    left[j] = false
                    region[size++] = j
                }
            }
            each(region, size)
        }
    }
}
