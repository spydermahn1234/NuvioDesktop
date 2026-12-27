// FORK (Spyder): Prove It, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.streams.fanart

import com.nuvio.app.core.prove.Prove

/** fork:prove-it - looks at the source list as it stands on the page, once every add-on has answered. */
internal object SourcesProof {
    /** The first line that stands under one of a lower quality, or null. Packs, what was filmed and what must be downloaded come last on purpose. */
    fun outOfOrder(lines: List<SourceLine>): SourceLine? {
        val plain = lines.filter { it.ready && !it.pack && it.quality != SourceQuality.All }
        return plain.zipWithNext().firstOrNull { (over, under) -> under.quality.ordinal < over.quality.ordinal && over.title != FILMED && under.title != FILMED }?.second
    }

    /** Two lines that read the same. Lines without a size know too little about themselves to say so. */
    fun twice(lines: List<SourceLine>): SourceLine? {
        val seen = HashSet<List<Any?>>()
        return lines.firstOrNull { it.size.isNotEmpty() && !seen.add(listOf(it.title, it.size, it.release, it.sound, it.language, it.ready, it.note)) }
    }

    fun look(lines: List<SourceLine>, series: Boolean) {
        if (lines.size < 3) return
        val of = "${lines.size} lines${if (series) ", a series" else ", a film"}"
        val low = outOfOrder(lines)
        Prove.that(low == null, "sources.order", if (low == null) "$of, qualities ${lines.map { it.quality.label }.distinct().joinToString("/")}" else "$of: ${low.quality.label} ${low.size} is too low")
        val same = twice(lines)
        Prove.that(same == null, "sources.once", if (same == null) of else "$of: ${same.title} ${same.size} is there twice")
        val best = FanartSourcesRules.best(lines, ranked = true) ?: return
        val first = lines.first { it.key == best }
        if (lines.any { it.ready && !it.pack && it.title != FILMED && it.quality == SourceQuality.Uhd }) {
            Prove.that(first.quality == SourceQuality.Uhd, "sources.best", "$of: best match is ${first.quality.label} ${first.size}")
        }
    }

    private const val FILMED = "Filmed in a cinema"
}
