// FORK UI (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import kotlinx.serialization.Serializable

/*
 * fork:underground (Nick, Dec 28 2026) - The Underground, a part of Discover: choose how little known the results are to be, go
 * from one to the next, branch from an earlier one and come back later. Everything here is worked out on this PC from what
 * TMDB and Deezer list anyway; no AI has a say in what comes or in which order.
 */

/** What is looked for. A documentary is a film for the rest of Nuvio. */
@Serializable
internal enum class UgType(val label: String) {
    Films("Films"), Series("Series"), Documentaries("Documentaries"), Music("Music");

    val one: String get() = when (this) { Films -> "film"; Series -> "series"; Documentaries -> "documentary"; Music -> "artist" }
    val many: String get() = when (this) { Films -> "films"; Series -> "series"; Documentaries -> "documentaries"; Music -> "artists" }
}

@Serializable
internal enum class UgKind { Film, Series, Artist, Album }

/** A title, an artist or a record by its own id: "tmdb:550", "deezer:42", "ytm:MPREb_...". Never a link to a stream. */
@Serializable
internal data class UgRef(
    val kind: UgKind,
    val id: String,
    val name: String,
    val year: String? = null,
    val art: String? = null,
    val poster: String? = null,
    val genres: List<String> = emptyList(),
    /** An album's artist. */
    val by: String? = null,
) {
    /** The same for the same thing, and never the same for a film and a series that share a number. */
    val key: String get() = "${kind.name}|$id"
    val music: Boolean get() = kind == UgKind.Artist || kind == UgKind.Album
}

/** The user's choices, for each profile. What is null has no limit. */
@Serializable
internal data class UgSettings(
    val depth: Int = DEPTH,
    val similarity: Int = SIMILARITY,
    val experimentation: Int = EXPERIMENTATION,
    val country: String? = null,
    val decade: Int? = null,
    val language: String? = null,
    val minRating: Int? = null,
    val minVotes: Int? = null,
    val excludeWatched: Boolean = true,
    val preferPlayable: Boolean = true,
) {
    fun sound(): UgSettings = copy(
        depth = depth.coerceIn(0, 100), similarity = similarity.coerceIn(0, 100), experimentation = experimentation.coerceIn(0, 100),
        minRating = minRating?.takeIf { it in 1..10 }, minVotes = minVotes?.takeIf { it > 0 },
    )

    companion object {
        const val DEPTH = 65
        const val SIMILARITY = 75
        const val EXPERIMENTATION = 40
    }
}

/** One thing that could be shown, as its source gave it. A value that is not known is null, never 0. */
internal data class UgCandidate(
    val ref: UgRef,
    /** How many know it, in the unit of its [UgCohort]; null when the source does not say. */
    val popularity: Double? = null,
    /** 0 to 10. */
    val rating: Double? = null,
    val votes: Int? = null,
    val language: String? = null,
    val countries: Set<String> = emptySet(),
    /** Genres; what likeness and novelty are measured with. */
    val tags: Set<String> = emptySet(),
    /** Whose lists name it, by ref key, and how near the top (1 is first, 0 is last). */
    val near: Map<String, Double> = emptyMap(),
    /** True: it can be played for certain; false: it cannot; null: not known before its sources are asked for. */
    val playable: Boolean? = null,
    /** Watched to its end, or an artist who is in the library. */
    val had: Boolean = false,
)

/** What a rank is measured against. It is fixed when the results are looked up, and no filter changes it. */
internal data class UgCohort(
    val id: String,
    /** "films by votes on TMDB". */
    val metric: String,
    val size: Int,
    val madeAtMs: Long,
    /** 0 is the best known and 100 the least known, by ref key. */
    val depths: Map<String, Double>,
)

/** All that one look-up brought. [cohort] is null when there is too little to measure with. */
internal data class UgPool(
    val key: String,
    val candidates: List<UgCandidate>,
    val cohort: UgCohort?,
    val seed: UgRef? = null,
)

internal enum class UgMode {
    /** By how many know it, within one cohort. */
    Measured,
    /** By how far it is from what was opened here lately. Says nothing about how well known it is. */
    Personal,
    /** Neither can be told: the source's own order. */
    Related,
}

internal data class UgPick(val of: UgCandidate, val depth: Double?, val score: Double)

internal data class UgRanking(
    val mode: UgMode,
    val picks: List<UgPick>,
    /** Things whose popularity is not known, in a list where the others' is. */
    val unranked: List<UgPick> = emptyList(),
    /** How far from the wanted depth had to be looked; [UgRanker.STEP] when it was not widened. */
    val band: Int = UgRanker.STEP,
    /** How many pass the filters, whatever their depth. */
    val eligible: Int = 0,
) {
    val widened: Boolean get() = band > UgRanker.STEP
    val all: List<UgPick> get() = picks + unranked
}
