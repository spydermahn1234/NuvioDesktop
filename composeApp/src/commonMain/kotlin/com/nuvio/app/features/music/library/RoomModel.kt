package com.nuvio.app.features.music.library

import kotlin.math.max
import kotlin.math.min

/** Phase 4: pure helpers behind the artist room and the shelf strip. No Compose, so they are unit-tested. */

/** The first sentence of [text] when it is at most [max] characters, else the text cut at [max] with an ellipsis. Null for blank text. */
internal fun firstSentence(text: String, max: Int = 90): String? {
    val t = text.trim().replace(Regex("\\s+"), " ")
    if (t.isEmpty()) return null
    val end = Regex("[.!?](\\s|$)").find(t)?.range?.first?.plus(1)
    if (end != null && end <= max) return t.substring(0, end)
    return if (t.length <= max) t else t.take(max).trimEnd() + "…"
}

/** The room's one-line tagline: MusicBrainz disambiguation ("Irish singer/songwriter"), else the biography's first sentence. */
internal fun artistTagline(artist: LibraryArtist): String? =
    artist.disambiguation?.takeIf { it.isNotBlank() }?.trim()
        ?: artist.biography?.let { firstSentence(it) }

/** Where one era block sits on the ruler, in the same unit as the ruler width. */
internal data class EraBlockSlot(val left: Float, val width: Float)

/** True when [count] blocks of at least [minWidth] cannot sit side by side in [totalWidth]; the strip then scrolls. */
internal fun eraBlocksOverflow(count: Int, totalWidth: Float, minWidth: Float, gap: Float = 4f): Boolean =
    count * (minWidth + gap) > totalWidth

/**
 * Era blocks under the ruler: each spans its years, at least [minWidth] wide, pushed right so two
 * blocks never overlap, and pulled back inside [totalWidth]. If they cannot all fit they share the width equally.
 */
internal fun layoutEraBlocks(
    eras: List<TimelineEra>,
    startYear: Int,
    spanYears: Int,
    totalWidth: Float,
    minWidth: Float,
    gap: Float = 4f,
): List<EraBlockSlot> {
    if (eras.isEmpty()) return emptyList()
    if (eraBlocksOverflow(eras.size, totalWidth, minWidth, gap)) {
        val each = (totalWidth - gap * (eras.size - 1)) / eras.size
        return eras.indices.map { EraBlockSlot(it * (each + gap), each) }
    }
    var cursor = 0f
    return eras.map { era ->
        val from = (era.fromYear - startYear).toFloat() / spanYears * totalWidth
        val to = (era.toYear + 1 - startYear).toFloat() / spanYears * totalWidth
        val left = max(from, cursor)
        val width = min(max(to - from, minWidth), totalWidth - left).coerceAtLeast(0f)
        cursor = left + width + gap
        EraBlockSlot(left, width)
    }
}

/** X position of a fractional year on a ruler [totalWidth] wide that starts at [startYear] and runs [spanYears] years. */
internal fun rulerX(position: Double, startYear: Int, spanYears: Int, totalWidth: Float): Float =
    (((position - startYear) / spanYears) * totalWidth).toFloat()

/** Years to label on the ruler: every year for a short span, every second, else every fifth. */
internal fun rulerTicks(startYear: Int, endYear: Int): List<Int> {
    val span = endYear - startYear + 1
    val step = when {
        span <= 8 -> 1
        span <= 16 -> 2
        else -> 5
    }
    return (startYear..endYear + 1 step step).toList()
}
