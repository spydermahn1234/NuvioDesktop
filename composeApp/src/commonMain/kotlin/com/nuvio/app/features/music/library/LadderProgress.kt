package com.nuvio.app.features.music.library

import kotlinx.serialization.Serializable

/**
 * Ladder phase 7: feedback and progress, as pure data plus a small store (so it is unit-tested).
 *
 * After a rung the person can say it is too far from their taste, too close, skip it, or love it. Too far and too
 * close move the familiarity dial one [DIAL_STEP] (toward Known, toward Unknown). A rung that got feedback (other than
 * skip) is *climbed*: it stays where it is, up to [MAX_CLIMBED] of them, and only the rungs after it are rebuilt, at
 * the new dial, so the rest of the ladder re-ranks. A skipped artist never comes back. All of it is kept per ladder
 * ([progressKey]) and per profile, so the ladder is where it was after a restart.
 */

@Serializable
internal enum class RungFeedback { TooFar, TooClose, Skip, Love }

/** A rung the person has marked, with what the screen needs to draw it again without any network. */
@Serializable
internal data class ClimbedRung(
    val id: String,
    val name: String,
    val why: String,
    val purity: Double,
    val proximity: Double,
    val anchorName: String? = null,
    val playable: Boolean = true,
    val feedback: RungFeedback,
)

@Serializable
internal data class LadderProgress(
    /** 0.0 Known to 1.0 Unknown. */
    val dial: Double = 0.0,
    val climbed: List<ClimbedRung> = emptyList(),
    /** Candidate ids the person skipped. */
    val skipped: List<String> = emptyList(),
    /** What was asked, kept so the Search screen can offer to continue this ladder. Null on ladders saved before it existed. */
    val request: LadderRequest? = null,
) {
    val isFresh: Boolean get() = dial == 0.0 && climbed.isEmpty() && skipped.isEmpty()
}

/** Candidate ids that must not stand on a fresh rung: marked ones are already shown, skipped ones are gone. */
internal fun LadderProgress.excluded(): Set<String> = (climbed.map { it.id } + skipped).toSet()

/** What a ladder is stored under: the kind of request and what was asked, spelling ignored. */
internal fun progressKey(request: LadderRequest): String = when (request) {
    is LadderRequest.Genre -> "genre:${genreKey(request.genre)}"
    is LadderRequest.Artist -> when (request.mode) {
        LadderMode.Into -> "into:${genreKey(request.name)}"
        LadderMode.OutFrom -> "out:${genreKey(request.name)}:${request.destination?.let(::genreKey).orEmpty()}"
    }
    is LadderRequest.Album -> when (request.mode) {
        LadderMode.Into -> "album-into:${genreKey(request.artist)}:${genreKey(request.title)}"
        LadderMode.OutFrom ->
            "album-out:${genreKey(request.artist)}:${genreKey(request.title)}:${request.destination?.let(::genreKey).orEmpty()}"
    }
}
