package com.nuvio.app.features.music.library

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * Ladder phase 2: choosing the rungs, as pure data (no Compose, no network, so it is unit-tested).
 *
 * Given a target genre, the listener's saved artists and a pool of candidate artists, [buildLadder] picks
 * up to five rungs so purity rises and proximity falls: rung 1 is a bridge from the listener's taste, the
 * last rung is the core of the genre. Scores come from phase 1; this file only decides which candidate
 * stands on which rung, and says why in one plain sentence (a template, no AI).
 *
 * How a rung is chosen: each rung has a target purity, read off where the pool's purities actually fall (so
 * a pool with few near-pure artists does not leave the top rungs empty). The candidate with the best score
 * takes it, where the score rewards proximity and a playable release, and penalises distance from the rung's
 * target purity, measured against the pool's purity range. Rungs are filled in order and a candidate stands
 * on at most one.
 */

/** One artist that could stand on a rung, from a tag search. Everything but [id], [name] and [votes] is optional. */
@Serializable
internal data class LadderCandidate(
    val id: String,
    val name: String,
    /** Tag votes as the source gave them: spelling variants and junk are cleaned up when scoring. */
    val votes: Map<String, Int>,
    val mood: String? = null,
    val style: String? = null,
    val fans: Long? = null,
    /** False when no release of this artist can be played here. It still takes a rung if it fits best, flagged. */
    val playable: Boolean = true,
    /** Phase 10: the year the artist began, when the source gave one. Only an album ladder reads it (era match). */
    val beginYear: Int? = null,
)

@Serializable
internal data class LadderRung(
    /** 1 for the bridge, up to the number of rungs for the core. */
    val step: Int,
    val candidate: LadderCandidate,
    val purity: Double,
    val proximity: Double,
    /** The saved artist this rung is most like, or null when nothing in the Library is close. */
    val anchorName: String?,
    /** One sentence for the screen. */
    val why: String,
    /** Phase 7: what the person said about this rung, when it is one they have already climbed. */
    val mark: RungFeedback? = null,
    /** How this rung was picked, for the debug view and the log. Never stored: a ladder read back from disk has none. */
    @Transient val pick: RungPick? = null,
)

@Serializable
internal data class Ladder(
    /** The target as named on screen ("drum and bass" for a typed "DnB"). */
    val target: String,
    val rungs: List<LadderRung>,
    /** True when the Library gave nothing to measure closeness by, so rungs follow purity and popularity only. */
    val coldStart: Boolean,
    /** What the pool looked like and the dial it was built at, for the debug view and the log. Never stored. */
    @Transient val pool: LadderPoolStats? = null,
) {
    val isEmpty: Boolean get() = rungs.isEmpty()
}

/** How one rung was chosen: which slot it was picked for and why it beat the rest. */
internal data class RungPick(
    /** The slot (1 to the number of rungs) it was picked for; the rung's final step can differ after the purity sort. */
    val slot: Int,
    /** The purity the slot asked for, read off the pool. */
    val rungTarget: Double,
    /** The share of the pool's purity range missed, 0.0 to 1.0. */
    val miss: Double,
    /** The score it won with: proximity + flavour + bonuses - [PURITY_FIT_PENALTY] x miss. */
    val fit: Double,
    /** Playable and popularity bonuses. */
    val bonus: Double,
    /** Album-query flavour and era score (0.0 for a plain ladder). */
    val flavour: Double,
    /** All the genre votes the artist has, once variants are merged: how much evidence sits behind the purity. */
    val tagVotes: Int,
    /** The plain share of the artist's genre votes that are the target's, before [PURITY_PRIOR_VOTES] is applied. */
    val rawPurity: Double = 0.0,
    /** The two best candidates it beat for the slot, with their scores. */
    val runnersUp: List<String>,
)

/** What a ladder was built from. */
internal data class LadderPoolStats(
    val candidates: Int,
    val owned: Int,
    val offGenre: Int,
    val scored: Int,
    /** Candidates at or above the minimum purity (all scored ones when none reach it). */
    val eligible: Int,
    val purityMin: Double,
    val purityMedian: Double,
    val purityMax: Double,
    val dial: Double,
    /** Where on the purity range the first rung starts (0.0 to 0.5). */
    val start: Double,
)

// region the sentence

// endregion
