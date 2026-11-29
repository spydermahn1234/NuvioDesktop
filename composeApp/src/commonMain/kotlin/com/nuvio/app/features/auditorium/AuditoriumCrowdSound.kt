package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

/**
 * fork:auditorium crowd - the crowd's sound: a looped real recording of an audience (the bundled CC0
 * `auditorium/crowd_walla.wav`, or `<data dir>/auditorium/crowd.wav` to swap it), with seat creaks and footsteps
 * synthesised on top; the old synthesised babble plays only if no recording can be read.
 *
 * The gate calls [start] when a hall with a crowd opens, [update] every frame with [CrowdRules.murmur] and
 * [CrowdRules.activity], and [stop] at the glide into the film or when the hall ends: one continuous stream, quietly on
 * under the pre-show. Every call is cheap, never blocks and never throws; with no audio device it does nothing.
 */
internal expect object AuditoriumCrowdSound {
    fun start(seed: Int)
    fun update(murmur: Float, activity: Float)
    /** Fades out over a moment, then releases the audio device. */
    fun stop()
    /**
     * fork:auditorium reactions - the audience reacts audibly (a gasp, laughter, applause...), [strength] 0..1. A
     * one-shot mixed into the same stream; ignored when the sound is not running.
     */
    fun react(kind: CrowdReactionKind, strength: Float)
}
