// FORK (Spyder): Prove It, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.core.prove.Prove

/** fork:prove-it - "Not this picture": the picture stays away, also after a restart. */
internal class StageProof {
    /** The pictures that were out when Nuvio started; null until the Stage was first looked at. */
    private var before: Set<String>? = null
    private val shown = HashSet<String>()

    /** [art] is on the screen, one of [all]; [out] are left out. Gives what to write, right or wrong. */
    fun look(art: String, all: List<String>, out: Set<String>): Pair<Boolean, String>? {
        val old = before ?: out.also { before = it }
        if (art in out) return false to "a picture that was left out is on the Stage"
        // Only an artist with a picture that went before this start says anything about a restart.
        if (all.none { it in old && it in out } || !shown.add(art)) return null
        val n = shown.count { it in all }
        return if (n < PICTURES) null else true to "$n other pictures of this artist since the start, the left out one not"
    }

    companion object {
        const val PICTURES = 3
        private val session = StageProof()

        fun onStage(art: String, all: List<String>, out: Set<String>) {
            session.look(art, all, out)?.let { (right, line) -> Prove.that(right, "stage.leftout", line) }
        }
    }
}
