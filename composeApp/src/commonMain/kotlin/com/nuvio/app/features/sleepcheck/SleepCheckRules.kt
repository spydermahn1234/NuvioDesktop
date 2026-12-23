package com.nuvio.app.features.sleepcheck
// FORK (Spyder): Sleep check, not in UmbraProjects. See CLAUDE.md.

/** One episode that has played since the last key. [positionMs] is where the key was, 0 for the ones after it. */
data class SleepEpisode<T>(
    val videoId: String,
    val season: Int?,
    val episode: Int?,
    val positionMs: Long,
    val durationMs: Long,
    /** Watched before this evening: it stays watched whatever happens here. */
    val watchedBefore: Boolean,
    /** What the player needs to come back to it. */
    val payload: T,
)

/**
 * fork:sleep-check - the episodes that have played since somebody last touched anything. Pure: the player reports every
 * tick, with the time of the last key. A key at any moment starts it again from there.
 */
class SleepRun<T> {
    private val seen = mutableListOf<SleepEpisode<T>>()
    private var keyAtMs = Long.MIN_VALUE

    val episodes: List<SleepEpisode<T>> get() = seen
    /** The episode with the last key in it counts too: with three, E4, E5 and E6 have played. */
    val count: Int get() = seen.size

    /**
     * [now] is called only when the episode is new to the run, or a key has moved the place. The key that starts an
     * episode comes before its picture: the place is then where playback begins, which is where you left it.
     */
    fun tick(videoId: String, lastKeyAtMs: Long, positionMs: Long, now: (positionMs: Long) -> SleepEpisode<T>) {
        val key = lastKeyAtMs > keyAtMs
        val index = seen.indexOfFirst { it.videoId == videoId }
        when {
            key -> {
                keyAtMs = lastKeyAtMs
                // The mark for an episode may have been set in the meantime; what was so when it began holds.
                val before = seen.firstOrNull { it.videoId == videoId }?.watchedBefore
                val here = now(positionMs)
                seen.clear()
                seen += if (before == null) here else here.copy(watchedBefore = before)
            }
            index < 0 -> seen += now(if (seen.isEmpty()) positionMs else 0L)
            seen[index].durationMs <= 0L -> {
                val begun = now(if (index == 0) positionMs else 0L)
                if (begun.durationMs > 0L) seen[index] = begun.copy(watchedBefore = seen[index].watchedBefore)
            }
        }
    }

    fun clear() = seen.clear()

    fun due(limit: Int): Boolean = limit in SleepCheckRules.LIMITS && count >= limit

    /** Where you were with the last key. A key in the last tenth of an episode means the start of the next one. */
    fun kept(): SleepEpisode<T>? {
        val first = seen.firstOrNull() ?: return null
        val ending = first.durationMs > 0 && first.positionMs >= first.durationMs * 0.9
        return if (ending && seen.size > 1) seen[1] else first
    }

    /** What goes back to not watched: the kept episode and all after it, but none you had seen before this evening. */
    fun undone(): List<SleepEpisode<T>> {
        val from = seen.indexOf(kept() ?: return emptyList())
        return seen.drop(from).filterNot { it.watchedBefore }
    }
}

object SleepCheckRules {
    val LIMITS = listOf(2, 3, 4)
    const val WAIT_MS = 120_000L
    /** A place this early is the start of the episode. */
    const val PLACE_FROM_MS = 30_000L

    const val TITLE = "Asleep?"
    const val CARRY_ON = 0
    const val GO_BACK = 1
    const val TURN_OFF = 2

    private val words = mapOf(2 to "Two", 3 to "Three", 4 to "Four")
    fun line(count: Int): String = "${words[count] ?: count} episodes and no key. Your place is kept."
    fun code(season: Int?, episode: Int?): String = listOfNotNull(season?.let { "S$it" }, episode?.let { "E$it" }).joinToString(" ")
    fun answers(kept: SleepEpisode<*>): List<String> =
        listOf("Carry on", "Back to ${code(kept.season, kept.episode).ifEmpty { "where I was" }}", "Turn off")
}
