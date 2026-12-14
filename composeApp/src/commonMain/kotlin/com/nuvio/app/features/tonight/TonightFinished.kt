package com.nuvio.app.features.tonight

import kotlin.math.pow

/*
 * fork:tonight - taste and mood from what was actually finished, not only what was saved. Pure:
 * TonightPool gathers the finishes.
 */

/** One finished title as the taste sees it. */
data class TonightFinished(val genres: List<String>, val finishedAtEpochMs: Long)

/** A finish before its genres are known. */
data class TonightFinishMark(val type: String, val id: String, val atEpochMs: Long) {
    val key: String get() = tonightKey(type, id)
}

private const val DAY_MS = 24 * 60 * 60_000L
private const val FINISHED_MAX = 60
private const val FINISHED_MIN = 5
private const val HALF_LIFE_DAYS = 60f
private const val MOOD_DAYS = 14
private const val WEEKNIGHT_NUDGE = 0.2f

/** The newest finish of each film or show, newest first, 60 at most. */
fun tonightNewestFinishes(marks: List<TonightFinishMark>): List<TonightFinishMark> =
    marks.filter { it.type.lowercase() in setOf("movie", "series") }
        .sortedByDescending { it.atEpochMs }
        .distinctBy { it.key }
        .take(FINISHED_MAX)

/**
 * A weight per genre from the finishes, one finished 60 days ago counting half. With fewer than
 * five finishes of known genre there is too little to go on: [TonightTaste.from] the pool instead.
 */
fun TonightTaste.Companion.fromFinished(
    finished: List<TonightFinished>,
    pool: List<TonightTitle>,
    nowEpochMs: Long,
): TonightTaste {
    val known = finished.filter { it.genres.isNotEmpty() }
    if (known.size < FINISHED_MIN) return from(pool)
    val counts = HashMap<String, Float>()
    for (finish in known) {
        val ageDays = (nowEpochMs - finish.finishedAtEpochMs).coerceAtLeast(0L).toFloat() / DAY_MS
        val weight = 0.5f.pow(ageDays / HALF_LIFE_DAYS)
        for (genre in finish.genres) counts[genre.genreKey()] = (counts[genre.genreKey()] ?: 0f) + weight
    }
    // Every finish years old can round to nothing.
    val max = counts.values.maxOrNull()?.takeIf { it > 0f } ?: return from(pool)
    return TonightTaste(counts.mapValues { it.value / max })
}

/**
 * The lightness to aim for tonight, on [tonightLightness]'s scale (-1 heavy, +1 light): the average
 * of the last 14 days' finishes (0 with none), a little lighter on a Sunday to Thursday night.
 */
fun tonightMood(finished: List<TonightFinished>, weekendNight: Boolean, nowEpochMs: Long): Float {
    val recent = finished.filter { it.genres.isNotEmpty() && nowEpochMs - it.finishedAtEpochMs <= MOOD_DAYS * DAY_MS }
    val base = if (recent.isEmpty()) {
        0f
    } else {
        recent.map { finish ->
            // Genres alone: no length or rating, so only the genre part of the score applies.
            tonightLightness(TonightTitle(type = "", id = "", name = "", kind = TonightKind.Show, genres = finish.genres))
        }.average().toFloat()
    }
    return (base + if (weekendNight) 0f else WEEKNIGHT_NUDGE).coerceIn(-1f, 1f)
}
