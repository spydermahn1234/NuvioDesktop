// FORK UI (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import kotlin.math.abs
import kotlin.math.roundToLong

/** fork:underground - who comes, and in which order. Pure: the same things always come in the same order, however they were handed in. */
internal object UgRanker {
    const val STEP = 10
    private const val WANTED = 6
    private const val LEAST = 20
    private const val LEAST_VALUES = 5
    /** How many of the last things opened count for novelty. */
    const val LATELY = 10
    private const val NEUTRAL = 0.5

    /** A count that says something. 0 is a source's way to say "not known" unless [zeroCounts]. */
    fun known(popularity: Double?, zeroCounts: Boolean = false): Double? =
        popularity?.takeIf { it.isFinite() && (it > 0.0 || zeroCounts && it == 0.0) }

    /** The same thing from two lists is one; what either knows is kept. */
    fun once(all: List<UgCandidate>): List<UgCandidate> = all.groupBy { it.ref.key }.values.map { same ->
        if (same.size == 1) same[0] else same.reduce { a, b ->
            a.copy(
                ref = a.ref.copy(art = a.ref.art ?: b.ref.art, poster = a.ref.poster ?: b.ref.poster, year = a.ref.year ?: b.ref.year, genres = (a.ref.genres + b.ref.genres).distinct()),
                popularity = known(a.popularity) ?: known(b.popularity), rating = a.rating ?: b.rating, votes = a.votes ?: b.votes, language = a.language ?: b.language,
                countries = a.countries + b.countries, tags = a.tags + b.tags, playable = a.playable ?: b.playable, had = a.had || b.had,
                near = (a.near.keys + b.near.keys).associateWith { maxOf(a.near[it] ?: 0.0, b.near[it] ?: 0.0) },
            )
        }
    }

    /** Where each stands from 0 (best known) to 100. Null with fewer than 20 that are measured, or fewer than 5 different counts. */
    fun depths(all: List<UgCandidate>, zeroCounts: Boolean = false): Map<String, Double>? {
        val measured = all.mapNotNull { c -> known(c.popularity, zeroCounts)?.let { c.ref.key to it } }.distinctBy { it.first }.sortedWith(compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first })
        if (measured.size < LEAST || measured.distinctBy { it.second }.size < LEAST_VALUES) return null
        val out = HashMap<String, Double>(measured.size * 2)
        var from = 0
        while (from < measured.size) {
            var to = from
            while (to + 1 < measured.size && measured[to + 1].second == measured[from].second) to++
            // Those that are equal share the middle of their places.
            val at = 100.0 * ((from + to) / 2.0) / (measured.size - 1)
            for (i in from..to) out[measured[i].first] = at
            from = to + 1
        }
        return out
    }

    fun pool(key: String, metric: String, all: List<UgCandidate>, nowMs: Long, seed: UgRef? = null): UgPool {
        val once = once(all)
        val depths = depths(once)
        return UgPool(key, once, depths?.let { UgCohort("$key|$nowMs", metric, it.size, nowMs, it) }, seed)
    }

    /** Every limit is kept to the letter: what does not say its year is not from the wanted ones. */
    fun passes(c: UgCandidate, s: UgSettings, rejected: Set<String>, without: Set<String>): Boolean {
        if (c.ref.key in rejected || c.ref.key in without) return false
        if (s.excludeWatched && c.had) return false
        if (c.playable == false) return false
        if (c.ref.music) return true
        if (s.country != null && s.country !in c.countries) return false
        if (s.language != null && s.language != c.language) return false
        if (s.decade != null && c.ref.year?.take(4)?.toIntOrNull()?.let { it / 10 * 10 } != s.decade) return false
        if (s.minRating != null && (c.rating ?: return false) < s.minRating) return false
        if (s.minVotes != null && (c.votes ?: return false) < s.minVotes) return false
        return true
    }

    fun overlap(a: Set<String>, b: Set<String>): Double? = if (a.isEmpty() || b.isEmpty()) null else a.count { it in b }.toDouble() / (a + b).size

    /** 0 to 1; null when there is nothing to tell it from. [favourites]: tags of what was saved, for when there is no seed. */
    fun affinity(c: UgCandidate, seed: UgRef?, favourites: List<Set<String>>): Double? {
        val signals = if (seed != null) listOfNotNull(overlap(c.tags, seed.genres.toSet()), c.near[seed.key]) else listOfNotNull(favourites.mapNotNull { overlap(c.tags, it) }.maxOrNull())
        return if (signals.isEmpty()) null else signals.average().coerceIn(0.0, 1.0)
    }

    /** How far it is from everything in [lately]; null when nothing can be compared. */
    fun novelty(c: UgCandidate, lately: List<Set<String>>): Double? = lately.mapNotNull { overlap(c.tags, it) }.maxOrNull()?.let { 1.0 - it }

    fun score(depth: Double?, target: Int, affinity: Double?, novelty: Double?, playable: Boolean?, s: UgSettings): Double {
        val fit = if (depth == null) NEUTRAL else 1.0 - abs(depth - target) / 100.0
        val like = s.similarity / 100.0
        val e = s.experimentation / 100.0
        val a = affinity ?: NEUTRAL
        val taste = like * a + (1 - like) * (1 - a)
        val variation = (1 - e) * 0.5 + e * (novelty ?: NEUTRAL)
        val availability = if (!s.preferPlayable) NEUTRAL else when (playable) { true -> 1.0; false -> 0.0; null -> NEUTRAL }
        return 0.65 * fit + 0.20 * taste + 0.10 * variation + 0.05 * availability
    }

    /** What the last steps of the sums leave behind is no difference. */
    private fun UgPick.points() = (score * 1e9).roundToLong()
    private fun far(p: UgPick, target: Int) = ((p.depth?.let { abs(it - target) } ?: 0.0) * 1e9).roundToLong()

    private fun order(target: Int): Comparator<UgPick> =
        compareByDescending<UgPick> { it.points() }.thenBy { far(it, target) }.thenBy { it.of.ref.id }.thenBy { it.of.ref.key }

    fun rank(
        pool: UgPool,
        s: UgSettings,
        /** Tags of the last things that were opened, the newest first. */
        lately: List<Set<String>> = emptyList(),
        favourites: List<Set<String>> = emptyList(),
        rejected: Set<String> = emptySet(),
        without: Set<String> = emptySet(),
        seed: UgRef? = pool.seed,
        /** Only what is less known than this, however far that is ("Go deeper"). */
        below: Double? = null,
    ): UgRanking {
        val target = s.depth
        val left = without + listOfNotNull(seed?.key)
        val fit = pool.candidates.filter { passes(it, s, rejected, left) }
        val recent = lately.filter { it.isNotEmpty() }.take(LATELY)
        fun pick(c: UgCandidate, depth: Double?) = UgPick(c, depth, score(depth, target, affinity(c, seed, favourites), novelty(c, recent), c.playable, s))
        val cohort = pool.cohort
        if (cohort != null) {
            val measured = fit.mapNotNull { c -> cohort.depths[c.ref.key]?.let { pick(c, it) } }
            val rest = fit.filter { it.ref.key !in cohort.depths }.map { pick(it, null) }.sortedWith(order(target))
            if (below != null) return UgRanking(UgMode.Measured, measured.filter { it.depth!! > below }.sortedWith(order(target)), emptyList(), 100, fit.size)
            var band = STEP
            while (band < 100 && measured.count { abs(it.depth!! - target) <= band } < minOf(WANTED, measured.size)) band += STEP
            return UgRanking(UgMode.Measured, measured.filter { abs(it.depth!! - target) <= band }.sortedWith(order(target)), rest, band, fit.size)
        }
        val told = fit.map { it to novelty(it, recent) }
        if (told.any { it.second != null }) {
            val (some, none) = told.partition { it.second != null }
            return UgRanking(UgMode.Personal, some.map { (c, n) -> pick(c, 100.0 * n!!) }.sortedWith(order(target)), none.map { pick(it.first, null) }, 100, fit.size)
        }
        // Nothing to tell them apart by but their source's own order.
        return UgRanking(UgMode.Related, fit.map { pick(it, null) }.withIndex().sortedWith(compareByDescending<IndexedValue<UgPick>> { it.value.points() }.thenBy { it.index }).map { it.value }, emptyList(), 100, fit.size)
    }
}
