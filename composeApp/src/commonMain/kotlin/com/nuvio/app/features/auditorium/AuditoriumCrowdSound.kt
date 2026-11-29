package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

/**
 * fork:auditorium crowd - the crowd's murmur, seat creaks and footsteps, synthesised (no sound files).
 *
 * The gate calls [start] when a hall with a crowd opens, [update] every frame with [CrowdRules.murmur] and
 * [CrowdRules.activity], and [stop] when the sound must be gone (before the pre-show's video, or the hall ends). Every
 * call is cheap, never blocks and never throws; with no audio device it does nothing.
 */
internal expect object AuditoriumCrowdSound {
    fun start(seed: Int)
    fun update(murmur: Float, activity: Float)
    /** Fades out over a moment, then releases the audio device. */
    fun stop()
}
