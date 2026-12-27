package com.nuvio.app.features.music.visualiser
// FORK UI (Spyder): Nick's Now Playing stage, not in UmbraProjects. If you are merging this file upstream, warn the person first. See CLAUDE.md.

import com.nuvio.app.features.music.LyricLine
import kotlin.math.abs
import kotlin.math.sqrt

/*
 * fork:song-shape - the parts of a song from its sound as well as its words (Nick, Dec 27 2026: "sometimes chorus comes at
 * wrong time"). The words say what is a chorus (a hook is sung again and again), but not where it begins: a line starts
 * before the bar or late in it, and a hook in a verse is no chorus. The track map has the sound of every bar: the bands, the
 * loudness and the drums. Where that changes a part begins, a loud bar with a kick after quiet ones without is a drop, and a
 * stretch with neither is a quiet part. All of it from the map that is kept already, so no song is read again. Pure.
 */

/** One bar of the song. [energy], [low], [kicks] (for each beat) and [snares] are 0..1 for this song; [colour] its bands. */
internal class SongBar(val startMs: Long, val endMs: Long, val energy: Float, val low: Float, val kicks: Float, val snares: Float, val colour: FloatArray)

internal class SongShape(
    val parts: List<SongSection>,
    /** The moments everything comes in: the first kick of a loud bar after quiet ones. */
    val drops: List<Long> = emptyList(),
    /** What leads up to each drop. */
    val builds: List<LongRange> = emptyList(),
    /** Long stretches with little sound and no drums, in a song that has them. */
    val quiet: List<LongRange> = emptyList(),
    /** A song with hardly any drums at all: a voice and a guitar. */
    val still: Boolean = false,
) {
    /** For nuvio.log, so that a wrong part can be told from the times. */
    fun describe(): String = parts.joinToString(", ") { "${it.kind.label} ${clockLabel(it.startMs)}" } +
        (if (drops.isEmpty()) "" else "; drops ${drops.joinToString { clockLabel(it) }}") +
        (if (quiet.isEmpty()) "" else "; quiet ${quiet.joinToString { clockLabel(it.first) + "-" + clockLabel(it.last) }}") + if (still) "; hardly any drums" else ""
}

/** Without a beat grid the song is cut in pieces of this length. */
private const val LOOSE_BAR_MS = 2_000L
/** Fewer bars than this say nothing. */
private const val LEAST_BARS = 12
/** The bars on each side that are compared. */
private const val SIDE_BARS = 4
/** How far a part from the words may be moved to where the sound changes. */
private const val REACH_BARS = 2.2f
/** A drop is at least this much more than what was before it. */
private const val DROP_RISE = 0.26f
private const val DROPS_APART = 12
private const val MOST_DROPS = 4
/** Loudness of the bars is spread over at least this much of the map's scale (about 6 dB): a song that is the same all through stays so. */
private const val LEAST_SPREAD = 0.12f

internal fun songShape(map: TrackMap?, lines: List<LyricLine>, durationMs: Long): SongShape {
    val sung = songSections(lines, durationMs)
    // Half a map would move the parts while the song plays.
    val bars = map?.takeIf { it.complete }?.let(::songBars).orEmpty()
    if (bars.size < LEAST_BARS) return SongShape(sung)
    val change = changes(bars)
    val edges = peaks(change)
    val drops = findDrops(bars)
    val usual = bars.map { it.kicks }.sorted()[bars.size * 3 / 4]
    return SongShape(
        parts = if (sung.isEmpty()) partsBySound(bars, edges, durationMs) else tuned(sung, bars, change, edges, durationMs),
        drops = drops.map { firstKick(map!!, bars[it].startMs) },
        builds = drops.map { b -> buildUp(bars, b).let { bars[it].startMs..bars[b].startMs } },
        quiet = quietParts(bars, usual),
        still = usual < 0.2f,
    )
}

/** The bars of a whole map. */
internal fun songBars(map: TrackMap): List<SongBar> {
    val end = map.analysedMs
    val starts = ArrayList<Long>()
    val grid = map.beat
    if (grid == null) {
        for (t in 0L until end step LOOSE_BAR_MS) starts += t
    } else {
        var bar = grid.stepAt(0.0).floorDiv(16L)
        while (starts.size < 2_000) {
            val at = grid.stepStartMs(bar++ * 16L).toLong()
            if (at >= end) break
            if (at >= 0L && at - (starts.lastOrNull() ?: -1_000L) > 300L) starts += at
        }
    }
    if (starts.size < 2) return emptyList()
    val scale = mapScale(map)
    val period = grid?.periodMs ?: 500.0
    class Raw(val from: Long, val to: Long, val level: Float, val low: Float, val kicks: Float, val snares: Float, val colour: FloatArray)
    val raw = starts.indices.map { i ->
        val from = starts[i]
        val to = starts.getOrElse(i + 1) { end }
        val a = map.frameAt(from).coerceIn(0, map.frames - 1)
        val b = map.frameAt(to).coerceIn(a + 1, map.frames)
        val colour = FloatArray(MAP_BANDS)
        var level = 0f
        var kicks = 0
        var snares = 0
        for (f in a until b) {
            for (k in 0 until MAP_BANDS) colour[k] += scale.band(k, map.band(f, k))
            level += map.level(f)
            if (map.hits(f, Onset.KICK)) kicks++
            if (map.hits(f, Onset.SNARE)) snares++
        }
        val n = (b - a).toFloat()
        for (k in 0 until MAP_BANDS) colour[k] /= n
        val beats = ((to - from) / period).toFloat().coerceAtLeast(1f)
        Raw(from, to, level / n, (colour[0] + colour[1] + colour[2]) / 3f, (kicks / beats).coerceAtMost(1f), (snares / beats * 2f).coerceAtMost(1f), colour)
    }
    val levels = raw.map { it.level }.sorted()
    val floor = levels[levels.size / 20]
    val spread = (levels[levels.size * 19 / 20] - floor).coerceAtLeast(LEAST_SPREAD)
    return raw.map { r ->
        val loud = ((r.level - floor) / spread).coerceIn(0f, 1f)
        SongBar(r.from, r.to, 0.5f * loud + 0.25f * r.low + 0.25f * r.kicks, r.low, r.kicks, r.snares, r.colour)
    }
}

/** How different the sound is after each bar line from before it. */
private fun changes(bars: List<SongBar>): FloatArray = FloatArray(bars.size) { i ->
    if (i < 2 || i > bars.size - 2) return@FloatArray 0f
    val before = bars.subList(maxOf(0, i - SIDE_BARS), i)
    val after = bars.subList(i, minOf(bars.size, i + SIDE_BARS))
    var sum = 0f
    for (k in 0 until MAP_BANDS) {
        val d = after.mean { it.colour[k] } - before.mean { it.colour[k] }
        sum += d * d
    }
    val energy = after.mean { it.energy } - before.mean { it.energy }
    val kicks = after.mean { it.kicks } - before.mean { it.kicks }
    val snares = after.mean { it.snares } - before.mean { it.snares }
    sqrt(sum / MAP_BANDS + 0.6f * energy * energy + 0.2f * kicks * kicks + 0.2f * snares * snares)
}

private inline fun List<SongBar>.mean(of: (SongBar) -> Float): Float {
    var sum = 0f
    for (b in this) sum += of(b)
    return if (isEmpty()) 0f else sum / size
}

/** The bar lines where the sound changes most, at least four bars apart. */
private fun peaks(change: FloatArray): List<Int> {
    val mean = change.average().toFloat()
    val sd = sqrt(change.map { (it - mean) * (it - mean) }.average()).toFloat()
    val least = maxOf(0.04f, mean + 0.5f * sd)
    val out = ArrayList<Int>()
    for (i in change.indices.sortedByDescending { change[it] }) {
        if (change[i] < least) break
        if (out.none { abs(it - i) < SIDE_BARS }) out += i
    }
    return out.sorted()
}

/** The parts of the words, each beginning where the sound changes near it, or else on a bar line; a hook in a quiet stretch is no chorus. */
private fun tuned(sung: List<SongSection>, bars: List<SongBar>, change: FloatArray, edges: List<Int>, durationMs: Long): List<SongSection> {
    val bar = bars.map { it.endMs - it.startMs }.sorted()[bars.size / 2].coerceAtLeast(1L)
    val top = change.maxOrNull()?.coerceAtLeast(0.001f) ?: return sung
    fun moved(at: Long): Long {
        fun away(i: Int) = abs(bars[i].startMs - at) / bar.toFloat()
        // A strong change a little further off is worth more than a weak one beside it.
        edges.filter { away(it) <= REACH_BARS }.maxByOrNull { change[it] / top - 0.3f * away(it) }?.let { return bars[it].startMs }
        val line = bars.indices.minBy { away(it) }
        return if (away(line) <= 0.6f) bars[line].startMs else at
    }
    val starts = LongArray(sung.size) { if (it == 0) 0L else moved(sung[it].startMs) }
    for (i in 1 until starts.size) {
        // Two parts that would begin together, or in the wrong order, stay where the words had them.
        if (starts[i] <= starts[i - 1] + bar || starts[i] >= sung[i].endMs) starts[i] = maxOf(sung[i].startMs, starts[i - 1] + 1)
    }
    val parts = sung.mapIndexed { i, s -> SongSection(starts[i], starts.getOrElse(i + 1) { maxOf(durationMs, starts[i] + 1) }, s.kind) }
    fun loud(p: SongSection) = bars.filter { it.startMs < p.endMs && it.endMs > p.startMs }.mean { it.energy }
    val loudest = parts.filter { it.kind == SectionKind.Chorus }.maxOfOrNull(::loud) ?: return parts
    val middle = bars.map { it.energy }.sorted()[bars.size / 2]
    val real = parts.map { p ->
        val e = loud(p)
        if (p.kind == SectionKind.Chorus && e < middle - 0.08f && e < loudest - 0.2f) p.copy(kind = SectionKind.Verse) else p
    }
    return joined(real)
}

private fun joined(parts: List<SongSection>): List<SongSection> {
    val out = ArrayList<SongSection>()
    for (p in parts) {
        val last = out.lastOrNull()
        if (last != null && last.kind == p.kind) out[out.lastIndex] = last.copy(endMs = p.endMs) else out += p
    }
    return out
}

/** A song without timed words: its loudest parts are the choruses, when they come back; the rest is instrumental. */
private fun partsBySound(bars: List<SongBar>, edges: List<Int>, durationMs: Long): List<SongSection> {
    val cuts = (listOf(0) + edges + bars.size).distinct()
    val pieces = cuts.zipWithNext().filter { (a, b) -> b > a }
    if (pieces.size < 3) return emptyList()
    val energy = pieces.map { (a, b) -> bars.subList(a, b).mean { it.energy } }
    val high = energy.sorted()[energy.size * 2 / 3]
    val low = energy.min()
    val out = pieces.mapIndexed { i, (a, b) ->
        val kind = when {
            i == 0 && energy[i] < high -> SectionKind.Intro
            i == pieces.lastIndex && energy[i] < high -> SectionKind.Outro
            high - low > 0.15f && energy[i] >= high -> SectionKind.Chorus
            else -> SectionKind.Instrumental
        }
        SongSection(if (i == 0) 0L else bars[a].startMs, if (b == bars.size) durationMs else bars[b].startMs, kind)
    }
    return joined(out).takeIf { p -> p.count { it.kind == SectionKind.Chorus } >= 2 } ?: joined(out.map { if (it.kind == SectionKind.Chorus) it.copy(kind = SectionKind.Instrumental) else it })
}

private fun findDrops(bars: List<SongBar>): List<Int> {
    val loud = bars.map { it.energy }.sorted()[bars.size * 3 / 5]
    val usual = bars.map { it.kicks }.sorted()[bars.size * 3 / 4]
    if (usual < 0.2f) return emptyList()
    val found = ArrayList<Pair<Int, Float>>()
    for (b in 2..bars.size - SIDE_BARS) {
        if (bars[b].startMs < 6_000L) continue
        val before = bars.subList(b - 2, b)
        val after = bars.subList(b, b + SIDE_BARS)
        val rise = after.mean { it.energy } - before.mean { it.energy }
        val low = after.mean { it.low } - before.mean { it.low }
        val kicks = after.mean { it.kicks }
        // The bar itself has to be loud: otherwise the bar before the drop is taken for it.
        val here = bars[b].energy - bars[b - 1].energy
        if (rise < DROP_RISE || here < DROP_RISE * 0.6f || after.mean { it.energy } < loud || kicks < usual * 0.6f) continue
        if (before.mean { it.kicks } > kicks * 0.5f && low < 0.3f) continue
        found += b to rise + 0.5f * low + here
    }
    val out = ArrayList<Int>()
    for ((b, _) in found.sortedByDescending { it.second }) if (out.size < MOST_DROPS && out.none { abs(it - b) < DROPS_APART }) out += b
    return out.sorted()
}

/** Where the way up to the drop at bar [b] begins: four bars, or two slow ones, and never in what was as loud. */
private fun buildUp(bars: List<SongBar>, b: Int): Int {
    val most = if (bars[b].endMs - bars[b].startMs > 2_600L) 2 else 4
    var from = b
    while (from > 0 && b - from < most && bars[from - 1].energy < bars[b].energy - 0.1f) from--
    return from
}

private fun quietParts(bars: List<SongBar>, usual: Float): List<LongRange> {
    if (usual < 0.2f) return emptyList()
    val middle = bars.map { it.energy }.sorted()[bars.size / 2]
    val out = ArrayList<LongRange>()
    var from = -1
    for (i in 0..bars.size) {
        val quiet = i < bars.size && bars[i].energy < middle - 0.15f && bars[i].kicks < usual * 0.4f
        if (quiet) {
            if (from < 0) from = i
        } else if (from >= 0) {
            val a = bars[from].startMs
            val z = bars[i - 1].endMs
            if (i - from >= 3 && z - a >= 7_000L) out += a..z
            from = -1
        }
    }
    return out
}

/** The kick nearest to [at], when there is one within an eighth of a second; the bar line otherwise. */
private fun firstKick(map: TrackMap, at: Long): Long {
    val middle = map.frameAt(at)
    val reach = 125 / MAP_FRAME_MS
    return (0..reach).firstNotNullOfOrNull { d -> listOf(middle + d, middle - d).firstOrNull { map.hits(it, Onset.KICK) } }?.let { it.toLong() * MAP_FRAME_MS } ?: at
}
