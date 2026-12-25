package com.nuvio.app.features.tonight

import com.nuvio.app.features.home.fanart.FanartRules
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

/*
 * fork:fanart-look - What to watch in the fan-art look (Nick, Dec 22 2026; RELEASE.md phase 7). The pure part, tested by
 * FanartTonightRulesTest: words, the panels a slash cuts the screen into, and walking The Map from title to title.
 */
internal object FanartTonightRules {
    // ---- Words. ----

    fun slotWord(slot: TonightSlot): String = when (slot) {
        TonightSlot.Safe -> "Safe"
        TonightSlot.New -> "New to you"
        TonightSlot.Wildcard -> "Wildcard"
    }

    /** "2016", "1 h 58 mins"; "38 mins left"; "Next S2 E4", "45 mins each". Nothing that is not known. */
    fun facts(t: TonightTitle): List<String> = when (t.kind) {
        TonightKind.Film -> listOfNotNull(
            t.year?.toString(),
            t.resumeMinutesLeft?.let { "${FanartRules.minutes(it)} left" } ?: t.runtimeMinutes?.let(FanartRules::minutes),
        )
        TonightKind.Show -> listOfNotNull(
            t.nextEpisodeLabel?.let { "Next $it" } ?: t.year?.toString(),
            t.runtimeMinutes?.let { "${FanartRules.minutes(it)} each" },
        )
    }

    /** The same as one plain line, for a list. */
    fun aside(t: TonightTitle): String = listOfNotNull(
        if (t.kind == TonightKind.Show) t.nextEpisodeLabel?.let { "Next $it" } ?: "Series" else t.year?.toString(),
        t.minutesTonight()?.let { m -> if (t.kind == TonightKind.Show) "$m-minute episodes" else FanartRules.minutes(m) + if (t.resumeMinutesLeft != null) " left" else "" },
    ).joinToString(", ")

    /** The one line under the facts: why it was picked, or nothing where the facts already name that episode. */
    fun why(t: TonightTitle, why: String): String =
        if (t.nextEpisodeLabel != null && why == "You're on ${t.nextEpisodeLabel}") "" else why

    /** When it ends, as (lead, time): a film's end, or that of the episodes that fit before bed. Null when the length is not known. */
    fun ends(t: TonightTitle, nowMinute: Int, minutesUntilBed: Int, clock: (Int) -> String): Pair<String, String>? {
        val minutes = t.minutesTonight()?.takeIf { it > 0 } ?: return null
        if (t.kind == TonightKind.Film) return "Ends at" to clock(nowMinute + minutes)
        val fit = minutesUntilBed / minutes
        // A whole day of them is no plan.
        if (fit <= 1 || fit > MOST_EPISODES) return "One episode ends at" to clock(nowMinute + minutes)
        return "$fit episodes end at" to clock(nowMinute + minutes * fit)
    }

    private const val MOST_EPISODES = 6

    /** Bedtime is said from eight hours before it, or while it is being [changed]: over breakfast it says nothing. */
    fun saysBed(minutesUntilBed: Int, changed: Boolean): Boolean = changed || minutesUntilBed <= 8 * 60

    /** The end of a line in Ends By: "22:52", or "2 eps, 22:40". */
    fun rowEnd(row: EndsByRowPlan, nowMinute: Int, clock: (Int) -> String): String {
        val first = row.blockMinutes.firstOrNull() ?: return ""
        if (row.title.kind == TonightKind.Film) return "ends ${clock(nowMinute + first)}"
        val n = row.episodesBeforeBed.coerceAtLeast(1)
        return "$n ${if (n == 1) "ep" else "eps"}, ${clock(nowMinute + first * n)}"
    }

    /** The picture without words to use for a title whose own is [own], or null to keep its own: [plain] is TMDB's, best first. */
    fun plainPicture(own: String, plain: List<String>): String? {
        val file = own.substringAfterLast('/')
        return if (plain.any { it.substringAfterLast('/') == file }) null else plain.firstOrNull()
    }

    /** Heavy title size for a place [large] suits up to 16 letters. */
    fun titleSize(name: String, large: Int): Int = (large * when {
        name.length <= 16 -> 1f
        name.length <= 26 -> 0.76f
        name.length <= 42 -> 0.6f
        else -> 0.48f
    }).toInt()

    /** The name on a panel that stands back: smaller when it is long, so that four lines of it hold any usual title. */
    fun asideSize(name: String): Int = if (name.length <= 26) 32 else 28

    /** The other ways along the foot of tonight's three (Nick, Dec 23: fewer to choose from). The phone still has them all. */
    val FOOT_WAYS = setOf(TonightMode.EndsBy, TonightMode.CoinToss)

    // ---- The panels: pictures side by side, cut by the look's slash. ----

    const val WIDTH = 1920f
    /** How far a slash leans from the top of the screen to its foot. */
    const val LEAN = 170f
    /** A panel that is not in focus. */
    const val NARROW = 400f

    /** The [count] + 1 edges, at half the screen's height, with the panel at [position] wide. The outer two are off the screen. */
    fun edges(count: Int, position: Float): FloatArray {
        val out = FloatArray(count + 1)
        val wide = WIDTH - NARROW * (count - 1)
        var x = 0f
        for (i in 0 until count) {
            out[i] = x
            x += NARROW + (wide - NARROW) * (1f - abs(i - position)).coerceIn(0f, 1f)
        }
        out[count] = x
        return cut(out)
    }

    /** Where a panel's words start, past its left slash; the first panel's at the page's margin. */
    fun wordsAt(edge: Float, wide: Boolean): Float = maxOf(60f, edge + if (wide) 50f else 20f)

    /** How wide they may be: they stop short of the next slash, also at the foot, where it leans in furthest. */
    const val WORDS_WIDE = 985f
    const val WORDS_NARROW = 240f

    /** Two panels, the left one taking [share] of the screen. */
    fun split(share: Float): FloatArray = cut(floatArrayOf(0f, WIDTH * share, WIDTH))

    private fun cut(edges: FloatArray): FloatArray {
        edges[0] = -LEAN
        edges[edges.lastIndex] = WIDTH + LEAN
        return edges
    }

    /**
     * How far a panel's picture is moved so that [middle] of it (0..1 across: where the face is) comes to the middle of what is seen of
     * the panel between [left] and [right], as far as the picture reaches: it fills the panel at the top and at the foot.
     */
    fun moved(left: Float, right: Float, middle: Float): Float {
        val l = left.coerceAtLeast(0f)
        val r = right.coerceAtMost(WIDTH)
        val least = minOf(r + if (right >= WIDTH) 0f else LEAN / 2f, WIDTH) - WIDTH
        val most = maxOf(l - if (left <= 0f) 0f else LEAN / 2f, 0f)
        return ((l + r) / 2f - middle * WIDTH).coerceIn(least, most)
    }

    /** Which part of the picture the words of panel [i] of [count] stand over while it is in focus: left and right, 0..1. */
    fun under(i: Int, count: Int, middle: Float): Pair<Float, Float> {
        val e = edges(count, i.toFloat())
        val by = moved(e[i], e[i + 1], middle)
        val from = wordsAt(e[i], wide = true)
        return ((from - by) / WIDTH).coerceIn(0f, 1f) to ((from + WORDS_WIDE - by) / WIDTH).coerceIn(0f, 1f)
    }

    /** What of a picture must be seen, 0..1 across: its largest face, or the middle of several of one size. [faces]: left, right, height. */
    fun middleOf(faces: List<Triple<Float, Float, Float>>): Float {
        val large = faces.maxOfOrNull { it.third } ?: return 0.5f
        val main = faces.filter { it.third >= large * 0.8f }
        // The one nearest to the middle of them all: between two faces there is none.
        val mean = main.map { (it.first + it.second) / 2f }.average().toFloat()
        return main.map { (it.first + it.second) / 2f }.minBy { abs(it - mean) }
    }

    /** Where an edge is at [y] of [height]: it leans to the right at the top. */
    fun edgeAt(edge: Float, y: Float, height: Float): Float = edge + LEAN * (0.5f - y / height)

    fun panelAt(edges: FloatArray, x: Float, y: Float, height: Float): Int =
        (1 until edges.lastIndex).count { x >= edgeAt(edges[it], y, height) }

    // ---- The Map: every title has a place of its own, and the arrows go from title to title. ----

    /** Room for one name. The map is as many of these as the titles need, and much larger than the screen. */
    const val CELL_W = 460f
    const val CELL_H = 100f
    const val NAME_MAX = 22

    /** A title's place on the map, in the page's units. */
    data class Place(val spot: MapSpot, val x: Float, val y: Float)

    /**
     * Gives each title the free place nearest to where its reading puts it (light to heavy, new to familiar), so that many
     * titles of one kind stand side by side and no two names touch. Every other row is set in by half, as bricks are.
     */
    fun places(spots: List<MapSpot>): List<Place> {
        if (spots.isEmpty()) return emptyList()
        val cells = spots.size * 1.7f
        val columns = ceil(sqrt(cells / 1.5f)).toInt().coerceAtLeast(1)
        val rows = ceil(cells / columns).toInt().coerceAtLeast(1)
        val taken = BooleanArray(columns * rows)
        // The clearest readings choose first; the middle is roomier.
        return spots.sortedWith(compareByDescending<MapSpot> { abs(it.x - 0.5f) + abs(it.y - 0.5f) }.thenBy { it.title.key }).map { s ->
            val wantX = s.x * (columns - 1)
            val wantY = s.y * (rows - 1)
            var best = -1
            var far = Float.MAX_VALUE
            for (i in taken.indices) if (!taken[i]) {
                val dx = i % columns - wantX
                val dy = i / columns - wantY
                val d = dx * dx + dy * dy
                if (d < far) {
                    far = d
                    best = i
                }
            }
            taken[best] = true
            val row = best / columns
            Place(s, (best % columns + if (row % 2 == 1) 0.5f else 0f) * CELL_W, row * CELL_H)
        }
    }

    /**
     * The title an arrow goes to from [from]: the nearest one that way, one straight ahead before one off to the side. Null at
     * the edge of the map.
     */
    fun step(places: List<Place>, from: Place, dx: Int, dy: Int): Place? {
        fun best(wide: Float) = places.filter { it !== from }.mapNotNull { p ->
            val x = (p.x - from.x) / CELL_W
            val y = (p.y - from.y) / CELL_H
            val ahead = x * dx + y * dy
            val aside = abs(x * dy) + abs(y * dx)
            if (ahead <= 0.01f || aside > ahead * wide) null else p to ahead + aside * 2f
        }.minByOrNull { it.second }?.first
        return best(1f) ?: best(Float.MAX_VALUE)
    }

    /** Where a name is drawn, [dx] and [dy] from the one in focus: the names around make room for its large one. */
    fun parted(dx: Float, dy: Float): Pair<Float, Float> {
        val beside = 1f - (abs(dy) / CELL_H).coerceAtMost(1f)
        return dx + beside * 390f * (dx / CELL_W).coerceIn(-1f, 1f) to dy + 120f * (dy / CELL_H).coerceIn(-1f, 1f)
    }
}

/** The title that best stands for [titles]: the best rated with a wide picture, not [other] when there is another. */
internal fun tonightRepresentativeTitle(titles: List<TonightTitle>, other: String?): TonightTitle? {
    val best = titles.filter { !it.backdrop.isNullOrBlank() }.sortedByDescending { it.rating ?: 0.0 }
    return best.firstOrNull { it.key != other } ?: best.firstOrNull()
}
