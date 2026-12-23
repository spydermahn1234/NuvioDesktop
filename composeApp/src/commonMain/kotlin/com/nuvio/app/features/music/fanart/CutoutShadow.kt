// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

/**
 * fork:lyric-show - somebody's shadow on the wall behind them, taken out of their shape. The model is as sure of a black
 * shadow as it is of the person (so were three others, one of 176 MB), and a word that went behind them went behind their
 * shadow too. What tells the two apart is the edge: a shadow's is soft and it is darker than clothes; a black shirt's is
 * sharp. Tested by CutoutShadowTest.
 */
internal object CutoutShadow {
    private const val DARK = 0.03f
    private const val GREY = 0.16f
    private const val SOFT = 0.12f
    private const val WALL = 0.10f
    private const val STEP = 0.013f
    /** More than this of somebody is not a shadow but what they wear. */
    private const val MOST = 0.08f
    private const val SEEDS = 12

    /**
     * [shape] ([w] x [h], 0..1) without the shadows in it. [light]: the picture's brightness, 0..1. Round the [faces] (shares of
     * the picture) nothing is taken away: black hair that is out of focus looks the same.
     */
    fun remove(shape: FloatArray, light: FloatArray, w: Int, h: Int, faces: List<FanartShowRules.Box> = emptyList()): FloatArray {
        val heads = faces.map { f ->
            val x = (f.right - f.left) * 0.3f
            FanartShowRules.Box((f.left - x) * w, (f.top - (f.bottom - f.top) * 0.5f) * h, (f.right + x) * w, f.bottom * h)
        }
        fun ofHead(i: Int) = heads.any { i % w >= it.left && i % w <= it.right && i / w >= it.top && i / w <= it.bottom }
        val inside = BooleanArray(w * h) { shape[it] > 0.5f }
        val whole = inside.count { it }
        if (whole == 0) return shape
        val near = (w / 140).coerceAtLeast(2)
        val within = spread(inside, w, h, 2, grow = false)
        val brightest = extreme(light, w, h, near, largest = true)
        val darkest = extreme(light, w, h, near, largest = false)
        val reach = near * 3
        val black = extreme(light, w, h, reach, largest = false)
        val wall = extreme(FloatArray(w * h) { if (inside[it]) 0f else light[it] }, w, h, w / 32, largest = true)
        // On the shape's edge, that edge soft, black just inside it, and a wall beside it that is lit.
        val seeds = (0 until w * h).filter { i ->
            val x = i % w
            val y = i / w
            inside[i] && !within[i] && x in 3 until w - 3 && y in 3 until h - 3 && light[i] < GREY && black[i] < DARK && !ofHead(i) && brightest[i] - darkest[i] < SOFT && wall[i] > WALL
        }
        if (seeds.size < SEEDS) return shape
        val level = seeds.map { black[it] }.sorted()[seeds.size / 2] + STEP
        var dark = BooleanArray(w * h) { inside[it] && light[it] <= level && !ofHead(it) }
        // Thin joins are cut, so that it does not run on into a collar.
        dark = spread(spread(dark, w, h, 2, grow = false), w, h, 2, grow = true)
        val shadow = BooleanArray(w * h)
        val todo = ArrayDeque<Int>()
        for (i in seeds) for (dy in -reach..reach) for (dx in -reach..reach) {
            val x = i % w + dx
            val y = i / w + dy
            if (x in 0 until w && y in 0 until h && dark[y * w + x] && !shadow[y * w + x]) {
                shadow[y * w + x] = true
                todo += y * w + x
            }
        }
        var found = todo.size
        while (todo.isNotEmpty()) {
            val i = todo.removeFirst()
            val x = i % w
            for (j in intArrayOf(if (x > 0) i - 1 else i, if (x < w - 1) i + 1 else i, i - w, i + w)) if (j in 0 until w * h && dark[j] && !shadow[j]) {
                shadow[j] = true
                todo += j
                found++
            }
            if (found > whole * MOST) return shape
        }
        if (found == 0) return shape
        // Its soft rim is what is left outside it: too thin to be anybody.
        val rest = BooleanArray(w * h) { inside[it] && !shadow[it] }
        val rim = w / 60
        val solid = spread(spread(rest, w, h, rim, grow = false), w, h, rim, grow = true)
        val round = spread(shadow, w, h, rim * 2, grow = true)
        return FloatArray(w * h) { if (shadow[it] || (round[it] && !solid[it] && !ofHead(it))) 0f else shape[it] }
    }

    private fun spread(v: BooleanArray, w: Int, h: Int, r: Int, grow: Boolean): BooleanArray {
        val f = extreme(FloatArray(v.size) { if (v[it]) 1f else 0f }, w, h, r, largest = grow)
        return BooleanArray(v.size) { f[it] > 0.5f }
    }

    /** The largest or smallest value around each point, [r] each way. */
    private fun extreme(v: FloatArray, w: Int, h: Int, r: Int, largest: Boolean): FloatArray {
        fun pick(a: Float, b: Float) = if (largest) maxOf(a, b) else minOf(a, b)
        val across = FloatArray(v.size)
        for (y in 0 until h) for (x in 0 until w) {
            var best = v[y * w + x]
            for (k in maxOf(0, x - r)..minOf(w - 1, x + r)) best = pick(best, v[y * w + k])
            across[y * w + x] = best
        }
        val out = FloatArray(v.size)
        for (y in 0 until h) for (x in 0 until w) {
            var best = across[y * w + x]
            for (k in maxOf(0, y - r)..minOf(h - 1, y + r)) best = pick(best, across[k * w + x])
            out[y * w + x] = best
        }
        return out
    }
}
