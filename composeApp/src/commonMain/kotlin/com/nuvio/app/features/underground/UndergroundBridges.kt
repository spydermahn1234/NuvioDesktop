// FORK UI (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import kotlin.random.Random

/**
 * fork:underground - the way to The Curator. The Curator is a part of its own: when it is in this Nuvio it puts itself here at
 * its start, and until then an issue can only be kept as a draft. It makes its issues itself; nothing is asked of an AI here.
 */
internal interface UgReader {
    /** The fewest stops it takes. */
    val minimum: Int
    val maximum: Int
    fun takes(kind: UgKind): Boolean
    /** It asks once more itself before anything is sent. */
    val asksItself: Boolean
    /** False when it could not take it. */
    fun open(draft: UgDraft): Boolean
}

internal object UndergroundCurator {
    @Volatile var reader: UgReader? = null
}

internal object UgIssueRules {
    fun move(stops: List<UgStop>, at: Int, by: Int): List<UgStop> {
        val to = at + by
        if (at !in stops.indices || to !in stops.indices) return stops
        return stops.toMutableList().also { it.add(to, it.removeAt(at)) }
    }

    /** What keeps [draft] from being handed over; null when nothing does. */
    fun problem(draft: UgDraft, reader: UgReader?): String? = when {
        reader == null -> "The Curator is needed to publish this issue"
        draft.title.isBlank() -> "The issue needs a title"
        draft.stops.any { !reader.takes(it.ref.kind) && it.album == null } -> "Choose a record for ${draft.stops.first { !reader.takes(it.ref.kind) && it.album == null }.ref.name}"
        draft.stops.size < reader.minimum -> "The Curator needs ${UgWords.count(reader.minimum, "pick")}. Add ${UgWords.count(reader.minimum - draft.stops.size, "more", "more")}"
        draft.stops.size > reader.maximum -> "The Curator takes ${UgWords.count(reader.maximum, "pick")} at most"
        else -> null
    }
}

/** What must be known of a film before it can be offered without its name. */
internal data class UgBlindFacts(val minutes: Int?, val certificate: String?, val warnings: String?, val started: Boolean, val playable: Boolean)

internal object UgBlindRules {
    /**
     * Whether a film may start before its name was on the screen. It may not: DESIGN.md, Keys: "OK never starts what is not named on
     * the screen", and the page of Sources, the way into the film and the hall all name it. So its name is shown first, and the
     * Premiere starts from there. Turn this only together with those pages.
     */
    const val STARTS_UNNAMED = false

    fun fits(ref: UgRef, f: UgBlindFacts): Boolean =
        ref.kind == UgKind.Film && f.playable && !f.started && (f.minutes ?: 0) > 0 && !f.certificate.isNullOrBlank() && !f.warnings.isNullOrBlank()

    /** Not the name of the film, whatever the official words are. */
    fun names(ref: UgRef, text: String): Boolean = ref.name.length > 2 && text.contains(ref.name, ignoreCase = true)
}

/** One film that was chosen for a surprise. It starts at most once, and not at all once another was chosen or the page was left. */
internal class UgAttempt(val ref: UgRef, val facts: UgBlindFacts, random: Random = Random.Default) {
    val id: String = random.nextLong().toULong().toString(16)
    var revealed = false
        private set
    /** It went to the player, once. */
    var started = false
        private set
    private var over = false

    fun reveal() { if (!over) revealed = true }
    fun revoke() { over = true }

    /** True once: this film, with its name on the screen or where the host allows it without. */
    fun claim(still: UgRef): Boolean {
        if (over || still.key != ref.key || !revealed && !UgBlindRules.STARTS_UNNAMED) return false
        over = true
        started = true
        return true
    }
}
