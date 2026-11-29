// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import com.nuvio.app.features.preroll.PreshowSlot
import kotlin.math.PI
import kotlin.math.sin

/** fork:era-ident - one opening per decade: 50s-60s (and older) starburst, 70s countdown leader, 80s VHS PLAY, 90s gloss, 2000s+ light leak. */
enum class EraIdent(val durationMs: Long) { Technicolor(8_000), Leader(9_000), Vhs(7_000), Digital(6_000), LightLeak(6_000) }

/** fork:era-ident - pure rules: which ident, whether to play it, where in the pre-show, and its timing. */
object EraIdentRules {
    const val FADE_MS = 300L

    /** The first run of exactly four digits that reads as a year in 1888..2100, or null. */
    fun releaseYear(releaseInfo: String?): Int? {
        if (releaseInfo.isNullOrEmpty()) return null
        var i = 0
        val n = releaseInfo.length
        while (i < n) {
            if (releaseInfo[i] !in '0'..'9') { i++; continue }
            var end = i
            while (end < n && releaseInfo[end] in '0'..'9') end++
            if (end - i == 4) {
                val year = releaseInfo.substring(i, end).toInt()
                if (year in 1888..2100) return year
            }
            i = end
        }
        return null
    }

    /** No year, no ident. Before 1950 the Technicolor look is the closest. */
    fun identFor(year: Int?): EraIdent? = when {
        year == null -> null
        year < 1970 -> EraIdent.Technicolor
        year < 1980 -> EraIdent.Leader
        year < 1990 -> EraIdent.Vhs
        year < 2000 -> EraIdent.Digital
        else -> EraIdent.LightLeak
    }

    /** Films only, and only with the switch on. */
    fun wanted(settings: EraIdentSettings, metaType: String): Boolean =
        settings.enabled && metaType.equals("movie", ignoreCase = true)

    fun grainWanted(settings: EraIdentSettings, year: Int?): Boolean =
        settings.enabled && settings.grainPreshow && year != null && year < 1980

    /**
     * Where the ident goes: before the slot at the returned index, or after the last slot when it is order.size.
     * That is the first enabled RatingCard or FeaturePresentation after Trailers (or from the start without Trailers).
     */
    fun insertAt(order: List<PreshowSlot>, enabledSlots: Set<PreshowSlot>): Int {
        val earliest = order.indexOf(PreshowSlot.Trailers) + 1
        for (index in earliest until order.size) {
            val slot = order[index]
            if ((slot == PreshowSlot.RatingCard || slot == PreshowSlot.FeaturePresentation) && slot in enabledSlots) {
                return index
            }
        }
        return order.size
    }

    /** 0..1: fades in over the first 300 ms and out over the last 300 ms. */
    fun fade(ident: EraIdent, elapsedMs: Long): Float {
        val fadeIn = elapsedMs.toFloat() / FADE_MS
        val fadeOut = (ident.durationMs - elapsedMs).toFloat() / FADE_MS
        return minOf(fadeIn, fadeOut).coerceIn(0f, 1f)
    }

    /** The leader's countdown: nothing for the first second, then 8 down to 2 a second each, then the title. */
    fun leaderDigit(elapsedMs: Long): Int? {
        if (elapsedMs < 1_000L || elapsedMs >= 8_000L) return null
        return 8 - ((elapsedMs - 1_000L) / 1_000L).toInt()
    }

    /** Gate weave in 1080p pixels: a fixed sum of two sines, |x| <= 3 and |y| <= 2. */
    fun weave(elapsedMs: Long): Pair<Float, Float> {
        val t = elapsedMs / 1_000.0
        val x = 2.0 * sin(2 * PI * 1.3 * t) + 1.0 * sin(2 * PI * 3.7 * t + 0.6)
        val y = 1.2 * sin(2 * PI * 0.9 * t + 1.1) + 0.8 * sin(2 * PI * 2.9 * t)
        return x.toFloat() to y.toFloat()
    }
}
