package com.nuvio.app.features.preroll
// FORK (Spyder): fork:film-guide, not in UmbraProjects. See CLAUDE.md.

/** A stretch of one cut of a film, from somebody who measured it. Never from a model, a percentage or a credits marker. */
data class ReplayClip(val itemId: String, val edition: String, val startMs: Long, val endMs: Long)

/** The file that is open now. [edition]: which cut it is; null when nobody can say. */
data class ReplayMedia(val edition: String?, val durationMs: Long, val seekable: Boolean)

object ReplayRules {
    /** The clip for [itemId] that may be played from [media], or null: the wrong cut, no such place, or no way to go there. */
    fun clipFor(itemId: String, clips: List<ReplayClip>, media: ReplayMedia?): ReplayClip? {
        if (media == null || !media.seekable || media.durationMs <= 0L || media.edition.isNullOrBlank()) return null
        return clips.firstOrNull {
            it.itemId == itemId && it.edition == media.edition && it.startMs >= 0L && it.endMs > it.startMs && it.endMs <= media.durationMs
        }
    }
}

/**
 * Plays a clip apart from the film: its own player, nothing written to history, progress, scrobbling or the hall, and the film's
 * place, play state and size as they were when it is over. Nothing in Nuvio can promise that yet, and no measured clips exist, so
 * [PostShowController.replayHost] is null and no screen offers a replay; the words of the cue stand in its place.
 */
interface FilmReplayHost {
    fun clipFor(itemId: String): ReplayClip?

    /** Starts it; false when it did not. [onOver] once, at the end or when it fails. */
    fun play(clip: ReplayClip, onOver: () -> Unit): Boolean

    /** Back during it: puts everything back at once. */
    fun stop()
}
