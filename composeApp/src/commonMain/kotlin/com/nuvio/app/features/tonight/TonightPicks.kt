package com.nuvio.app.features.tonight

import kotlin.math.abs
import kotlin.random.Random

/*
 * fork:tonight - "Tonight, on Brain", phase 3: three titles nobody here has started, short enough to finish
 * before bed. Pure; the pool comes from TonightPool and the ledger from TonightLedger.
 */

/** One of the three, with a short line saying why. */
data class TonightPick(val title: TonightTitle, val why: String)

private const val PICKS = 3

/**
 * Up to three picks from [pool]. [seenIds] holds every title id with a watched item or watch progress, so a
 * part-seen series is out. A title needs a known length that ends before bed (a series: one episode), and must
 * not be skipped or resting ([tonightFresh]). There is at least one film and one series when both qualify, and
 * titles offered in the last 12 hours come first, so the three hold still through an evening. The rest are drawn
 * with [nightSeed] from the best [pickFrom] by taste, rating and closeness to [mood].
 */
@JvmOverloads
fun tonightPicks(
    pool: List<TonightTitle>,
    seenIds: Set<String>,
    taste: TonightTaste,
    mood: Float,
    ledger: Map<String, TonightSeen>,
    minutesUntilBed: Int,
    nightSeed: Long,
    pickFrom: Int,
    nowEpochMs: Long,
    byteReasons: Map<String, String> = emptyMap(),
): List<TonightPick> {
    // Pruned, so a skip that has run out no longer counts.
    val entries = tonightShown(ledger, emptyList(), nowEpochMs)
    val eligible = pool.filter { title ->
        !title.watched && !title.started && title.id !in seenIds &&
            (title.tmdbId == null || "tmdb:${title.tmdbId}" !in seenIds) &&
            title.minutesTonight() != null && title.fitsBedtime(minutesUntilBed) &&
            // Before tonightFresh, which would bring a skipped title back to fill a short pool.
            entries[title.key]?.skipped != true
    }.distinctBy { it.key }
    val open = tonightFresh(eligible, entries, nowEpochMs)
    val kinds = open.mapTo(HashSet()) { it.kind }
    val chosen = mutableListOf<TonightTitle>()

    fun score(title: TonightTitle): Float =
        taste.score(title) * 0.4f + ((title.rating ?: 6.5) / 10.0).toFloat() * 0.3f +
            (1f - abs(tonightLightness(title) - mood) / 2f) * 0.3f

    // Already offered this evening: kept, as long as there is still room for a kind not on the table yet.
    open.filter { title -> entries[title.key]?.let { nowEpochMs - it.firstShownEpochMs < TONIGHT_STABLE_MS } == true }
        .sortedWith(compareBy<TonightTitle> { entries.getValue(it.key).firstShownEpochMs }.thenBy { it.key })
        .forEach { title ->
            val missing = kinds.count { kind -> kind != title.kind && chosen.none { it.kind == kind } }
            if (chosen.size + 1 + missing <= PICKS) chosen += title
        }

    // Byte can fill free seats only after the usual history, bedtime, skip and stability rules.
    for (key in byteReasons.keys) {
        val title = open.firstOrNull { it.key == key } ?: continue
        val missing = kinds.count { kind -> kind != title.kind && chosen.none { it.kind == kind } }
        if (chosen.size + 1 + missing <= PICKS && title !in chosen) chosen += title
    }
    val random = Random(nightSeed)
    fun add(candidates: List<TonightTitle>) {
        val free = candidates.filter { candidate -> chosen.none { it.key == candidate.key } }
        if (free.isEmpty()) return
        val genres = chosen.mapNotNull { it.genres.firstOrNull()?.genreKey() }.toSet()
        val varied = free.filter { title -> title.genres.firstOrNull()?.let { it.genreKey() !in genres } ?: true }
            .ifEmpty { free }
        val top = varied.sortedByDescending { score(it) }.take(pickFrom.coerceAtLeast(1))
        chosen += top[random.nextInt(top.size)]
    }
    for (kind in TonightKind.entries) {
        if (chosen.size < PICKS && chosen.none { it.kind == kind }) add(open.filter { it.kind == kind })
    }
    while (chosen.size < PICKS && chosen.size < open.size) add(open)

    return chosen.sortedWith(compareByDescending<TonightTitle> { score(it) }.thenBy { it.key })
        .map { TonightPick(it, byteReasons[it.key] ?: pickWhy(it, taste, mood)) }
}

private fun pickWhy(title: TonightTitle, taste: TonightTaste, mood: Float): String {
    val lightness = tonightLightness(title)
    return title.recommendedBy
        ?: taste.topGenre(title)?.let { "You like ${it.lowercase()}" }
        ?: when {
            mood > 0f && lightness > 0f -> "Something light for tonight"
            mood < 0f && lightness < 0f -> "Something to sink into"
            TonightOrigin.Library in title.origins -> "On your list"
            TonightOrigin.Trending in title.origins -> "Trending this week"
            else -> "Worth a try"
        }
}
