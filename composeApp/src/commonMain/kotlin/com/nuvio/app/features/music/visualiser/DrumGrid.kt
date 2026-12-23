package com.nuvio.app.features.music.visualiser
// FORK UI (Spyder): Nick's Now Playing stage, not in UmbraProjects. If you are merging this file upstream, warn the person first. See CLAUDE.md.

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.min

/*
 * fork:visualiser - kick, snare and hats read on the beat grid. Picking hits frame by frame with thresholds let a loud bass
 * note or synth stab pass for a kick or a snare. With a beat grid that can be trusted (the Beat This! network's), each
 * sixteenth-note step of each bar asks how strongly each drum's onset strength (the struck part's flux, TrackMapBuilder) rose
 * right there, and a drum part repeats: the same step of the bars around it says what the pattern is. A step is a hit when it
 * is part of the pattern there and something did sound this time, or when it is as strong as the drum's real hits anyway (a
 * fill, a crash into the chorus). A bass note that wanders across the bar, or one stab, is neither.
 *
 * Steps are measured where the flux peaks within a little of the step, and the hit is put on that frame, so a slightly
 * early or swung hit stays where it was played. Melody, and anything before the first beat or after the last, is left as
 * the frame-by-frame picker found it.
 *
 * On desktop the drum network's answer ([drumsFromNetwork]) is used instead; this is for when it cannot run.
 */

/**
 * How sure the drum network (BeatTracker.desktop.kt) is, 0 to 1, that a kick, a snare or a hat (or cymbal) is struck in each
 * frame of the beat network's spectrogram ([BEAT_NET_FPS] a second).
 */
internal class DrumOdds(val kick: FloatArray, val snare: FloatArray, val hats: FloatArray, val frames: Int)

/** Where each drum's odds are a hit; tuned on songs the network was not trained on. */
internal val DRUM_HIT = floatArrayOf(0.65f, 0.6f, 0.5f)

/** How much the same step of the [PATTERN_BARS] bars either side counts beside the step itself (on the log-odds). */
private const val PATTERN_SAY = 0.3f

/** The furthest from a step a hit still belongs to it, in seconds: a hit on a slow song's step is no later than on a fast one's. */
private const val ODDS_REACH_S = 0.06

/**
 * [onsets] with kick, snare and hats as the drum network heard them. The network knows a snare from a voice's "s" and a kick
 * from a bass note, which the onset strengths do not. With a [grid], each sixteenth is as sure as the surest frame near it, and
 * the same sixteenth of the bars around has a small say, since a drum part repeats: a doubtful hit that is there in every bar
 * is one, a doubtful one that is in no other is not, and a sure one (a fill) stands by itself. Where there is no grid, a hit is a frame surer than
 * its neighbours. Melody is left as it was.
 */
internal fun drumsFromNetwork(onsets: ByteArray, odds: DrumOdds, grid: BeatGrid? = null): ByteArray {
    val out = onsets.copyOf()
    fun mapFrame(i: Int) = (i / BEAT_NET_FPS * 1_000.0 / MAP_FRAME_MS).toInt()
    val covered = minOf(out.size, mapFrame(odds.frames))
    val drums = GRID_DRUMS.fold(0) { a, k -> a or k }
    for (f in 0 until covered) out[f] = (out[f].toInt() and drums.inv()).toByte()
    fun hit(d: Int, frame: Int) {
        val at = mapFrame(frame)
        if (at in 0 until covered) out[at] = (out[at].toInt() or GRID_DRUMS[d]).toByte()
    }
    // The stretch the grid covers, in the network's frames.
    val from = if (grid == null) odds.frames else floor((grid.beatsMs.first() - grid.stepMs / 2) / 1_000.0 * BEAT_NET_FPS).toInt().coerceIn(0, odds.frames)
    val to = if (grid == null) odds.frames else floor((grid.beatsMs.last() - grid.stepMs / 2) / 1_000.0 * BEAT_NET_FPS).toInt().coerceIn(from, odds.frames)
    listOf(odds.kick, odds.snare, odds.hats).forEachIndexed { d, p ->
        for (i in (0 until from) + (to until odds.frames)) {
            val v = p[i]
            if (v < DRUM_HIT[d]) continue
            // The first of equals, so a flat top is one hit.
            if (i > 0 && p[i - 1] >= v || i + 1 < odds.frames && p[i + 1] > v) continue
            hit(d, i)
        }
        if (grid == null || to <= from) return@forEachIndexed
        val firstStep = grid.stepAt(grid.beatsMs.first())
        val count = (grid.stepAt(grid.beatsMs.last()) - firstStep).toInt()
        val at = IntArray(count) { -1 }
        val sure = FloatArray(count)
        for (n in 0 until count) {
            val step = firstStep + n
            if (!grid.hasStep(step)) continue
            val start = grid.stepStartMs(step) / 1_000.0
            val reach = minOf(ODDS_REACH_S, 0.45 * grid.stepMsAt(grid.stepStartMs(step)) / 1_000.0)
            var best = -1f
            for (i in maxOf(0, ceil((start - reach) * BEAT_NET_FPS).toInt())..minOf(odds.frames - 1, floor((start + reach) * BEAT_NET_FPS).toInt())) {
                if (p[i] > best) { best = p[i]; at[n] = i }
            }
            val v = best.coerceIn(1e-4f, 1f - 1e-4f)
            sure[n] = ln(v / (1f - v))
        }
        val wanted = ln(DRUM_HIT[d] / (1f - DRUM_HIT[d]))
        for (n in 0 until count) {
            if (at[n] < 0) continue
            var sum = 0f
            var bars = 0
            for (b in -PATTERN_BARS..PATTERN_BARS) {
                val m = n + b * 16
                if (b == 0 || m !in 0 until count || at[m] < 0) continue
                sum += sure[m]
                bars++
            }
            if (sure[n] + (if (bars > 0) PATTERN_SAY * sum / bars else 0f) > wanted) hit(d, at[n])
        }
    }
    return out
}

/** The drums read on the grid; melody is not. */
private val GRID_DRUMS = intArrayOf(Onset.KICK, Onset.SNARE, Onset.HATS)

/** How far either side of a step (as a share of the step) a hit still belongs to it. */
private const val STEP_REACH = 0.4

/** Bars either side whose same step makes up the pattern. */
private const val PATTERN_BARS = 4

/**
 * Per drum: a step is in the pattern when its typical strength there reaches this share of the pattern's strongest step,
 * and a pattern step lights when this bar's strength reaches this share of the typical one.
 */
private val PATTERN_SHARE = floatArrayOf(0.6f, 0.45f, 0.35f)
private val PRESENT_SHARE = floatArrayOf(0.4f, 0.4f, 0.35f)

/**
 * A step this strong (for the drum's real hits) is a hit even off the pattern: a fill. The kick's bar is higher and its pattern
 * share too: a bass line leaks into the kick's range and repeats every bar just as a kick does, but a little weaker.
 */
private val FILL_STRENGTH = floatArrayOf(1.0f, 0.85f, 0.85f)

/** Below this (for the drum's real hits) nothing is a hit at all: the drum is not playing. */
private const val QUIET = 0.12f

/**
 * [onsets] with kick, snare and hats re-read on [grid] from their onset strength [kick], [snare] and [hats] (one value a
 * frame, the first [frames] of each). Returns a new array.
 */
internal fun drumsOnGrid(
    onsets: ByteArray,
    frames: Int,
    kick: FloatArray,
    snare: FloatArray,
    hats: FloatArray,
    grid: BeatGrid,
): ByteArray {
    val out = onsets.copyOf()
    if (frames <= 0) return out
    val flux = arrayOf(kick, snare, hats)
    val endMs = frames.toDouble() * MAP_FRAME_MS
    val firstStep = grid.stepAt(maxOf(0.0, grid.beatsMs.first()))
    val lastStep = grid.stepAt(minOf(endMs, grid.beatsMs.last() + grid.periodMs))
    if (lastStep - firstStep < 32) return out
    val count = (lastStep - firstStep + 1).toInt()

    // Each step's strength per drum and the frame where it peaked; -1 for a step the bar does not have.
    val strength = Array(3) { FloatArray(count) }
    val at = Array(3) { IntArray(count) { -1 } }
    for (i in 0 until count) {
        val step = firstStep + i
        if (!grid.hasStep(step)) continue
        val start = grid.stepStartMs(step)
        val length = grid.stepStartMs(step + 1) - start
        if (length <= 0.0) continue
        val f0 = maxOf(0, floor((start - STEP_REACH * length) / MAP_FRAME_MS).toInt())
        val f1 = minOf(frames - 1, floor((start + STEP_REACH * length) / MAP_FRAME_MS).toInt())
        for (d in 0 until 3) {
            var best = 0f
            var where = -1
            for (f in f0..f1) if (flux[d][f] > best) { best = flux[d][f]; where = f }
            strength[d][i] = best
            at[d][i] = where
        }
    }
    // Strengths as a share of each drum's real hits (its 95th percentile over the steps), so the shares above mean the same in
    // every song however loud its drums are.
    for (d in 0 until 3) {
        val sorted = strength[d].filter { it > 0f }.sorted()
        val top = if (sorted.isEmpty()) 0f else sorted[min(sorted.size - 1, (sorted.size * 0.95).toInt())]
        if (top <= 0f) { strength[d].fill(0f); continue }
        for (i in 0 until count) strength[d][i] = min(2f, strength[d][i] / top)
    }

    // Bars, and the typical strength of each of the sixteen steps over the bars around each bar.
    val firstBar = firstStep.floorDiv(16L)
    val bars = (lastStep.floorDiv(16L) - firstBar + 1).toInt()
    fun indexOf(bar: Int, slot: Int): Int = ((firstBar + bar) * 16 + slot - firstStep).toInt()
    val column = FloatArray(2 * PATTERN_BARS + 1)
    val typical = Array(3) { FloatArray(16) }
    // Hits are written fresh for the drums, only where the grid covers.
    val coveredFrom = at.minOf { a -> a.filter { it >= 0 }.minOrNull() ?: Int.MAX_VALUE }
    val coveredTo = at.maxOf { a -> a.maxOrNull() ?: -1 }
    val clearFrom = maxOf(0, floor(grid.stepStartMs(firstStep) / MAP_FRAME_MS).toInt())
    val clearTo = minOf(frames - 1, floor(grid.stepStartMs(lastStep + 1) / MAP_FRAME_MS).toInt())
    if (coveredTo < 0 || coveredFrom == Int.MAX_VALUE) return out
    val drumBits = GRID_DRUMS.fold(0) { acc, k -> acc or k }
    for (f in clearFrom..clearTo) out[f] = (out[f].toInt() and drumBits.inv()).toByte()

    for (bar in 0 until bars) {
        for (d in 0 until 3) {
            for (slot in 0 until 16) {
                var n = 0
                for (b in maxOf(0, bar - PATTERN_BARS)..minOf(bars - 1, bar + PATTERN_BARS)) {
                    val i = indexOf(b, slot)
                    if (i in 0 until count && at[d][i] >= 0) column[n++] = strength[d][i]
                }
                typical[d][slot] = if (n == 0) 0f else medianOf(column, n)
            }
        }
        for (d in 0 until 3) {
            val peak = typical[d].max()
            for (slot in 0 until 16) {
                val i = indexOf(bar, slot)
                if (i !in 0 until count || at[d][i] < 0) continue
                val s = strength[d][i]
                if (s < QUIET) continue
                val inPattern = peak >= QUIET && typical[d][slot] >= peak * PATTERN_SHARE[d]
                val hit = (inPattern && s >= typical[d][slot] * PRESENT_SHARE[d]) || s >= FILL_STRENGTH[d]
                if (!hit) continue
                // A kick's beater click reaches the snare's range: where the kick is the stronger part of the pattern at this
                // step, a snare there needs to be a fill. (Hats leaking into the snare range are weak and fall below the pattern.)
                if (d == 1 && s < FILL_STRENGTH[1] && typical[1][slot] < typical[0][slot]) continue
                val f = at[d][i]
                out[f] = (out[f].toInt() or GRID_DRUMS[d]).toByte()
            }
        }
    }
    return out
}

/** The median of the first [n] values of [a] (reorders them). */
private fun medianOf(a: FloatArray, n: Int): Float {
    for (i in 1 until n) {
        val v = a[i]
        var j = i - 1
        while (j >= 0 && a[j] > v) { a[j + 1] = a[j]; j-- }
        a[j + 1] = v
    }
    return if (n % 2 == 1) a[n / 2] else (a[n / 2 - 1] + a[n / 2]) * 0.5f
}
