package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

/**
 * fork:auditorium extras - the shared model for the screen's light, the audience's reactions and your seat. Pure data,
 * so the rules, the hall, the sound and the phone remote can agree on it without depending on each other.
 */

/** A linear-ish RGB colour, each channel 0..1. */
data class Rgb(val r: Float, val g: Float, val b: Float) {
    companion object {
        val Black = Rgb(0f, 0f, 0f)
        /** The hall's own screen spill when nothing is sampled: a soft cool white. */
        val Neutral = Rgb(0.86f, 0.9f, 1f)
    }
}

/**
 * fork:auditorium screen light - the light the screen throws into the hall, sampled from what is actually playing on
 * it (the trailer, the pre-show card, the film's art).
 *
 * - [average]: the whole picture's mean colour, normalised so its brightest channel is 1 (the hue and saturation).
 * - [left] / [right]: the same for the picture's left and right thirds (the hall's left and right walls take these).
 * - [level]: 0..1 how bright the picture is overall (perceived luminance, smoothed).
 * - [flash]: 0..1 a sudden brightening (a cut to white, an explosion), decaying over ~300 ms.
 */
data class ScreenLight(
    val average: Rgb,
    val left: Rgb,
    val right: Rgb,
    val level: Float,
    val flash: Float,
) {
    companion object {
        /** What the hall used before sampling existed: neutral light, mid level, no flash. */
        val Default = ScreenLight(Rgb.Neutral, Rgb.Neutral, Rgb.Neutral, level = 0.6f, flash = 0f)
    }
}

/** What the audience is reacting to. */
enum class CrowdReactionKind {
    /** A jump scare or a sudden loud hit: heads jerk back, a few hands up, a gasp. */
    Flinch,
    /** Something tense or striking: a sharp intake of breath, leaning forward. */
    Gasp,
    /** A comedy beat: shoulders shake, heads tip back, laughter. */
    Laugh,
    /** A quiet, held moment: stillness, the murmur drops away. */
    Hush,
    /** The end of a film people loved: clapping (the closing only). */
    Applause,
}

/**
 * One reaction in progress: its [kind], how strong it is (0..1, scales how many people join in and how big the moves
 * are), and how long ago it began ([ageMs]). A reaction plays out over ~1.5 to 4 s depending on its kind; the rules
 * decide who joins in and how, from the seed, so it looks different every time.
 */
data class CrowdReaction(val kind: CrowdReactionKind, val strength: Float, val ageMs: Long)

/**
 * fork:auditorium seat - where you sit. [row] is a row of the hall's [CrowdLayout] (0 = the front row by the screen);
 * [col] a column in that row's grid (fractional is fine: the middle of the row is about 0). The hall is drawn from that
 * seat: rows in front of you are drawn, rows behind you are not, and the screen is bigger the nearer the front you sit.
 */
data class SeatChoice(val row: Int, val col: Float)
