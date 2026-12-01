// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

/** fork:side-a-side-b - the two needle sounds ([RecordCrackleSynth]). */
enum class RecordCue { Drop, Lift }

/**
 * fork:side-a-side-b - plays one needle sound at [gain] (0..1, the music's volume) and returns; a sound already
 * playing carries on. Never throws.
 */
internal expect object RecordSounds {
    fun play(cue: RecordCue, gain: Double)
}

object RecordCueRules {
    /**
     * The sound for the record going from [old] to [new]: [RecordCue.Drop] when a record starts (or another record
     * replaces it) and when it is turned over, [RecordCue.Lift] when a side ends; null otherwise, and always null
     * when no record plays ([new] is null).
     */
    fun cueFor(old: RecordPlayState?, new: RecordPlayState?): RecordCue? {
        if (new == null) return null
        if (old == null || old.sides != new.sides) return RecordCue.Drop
        if (!old.awaitingFlip && new.awaitingFlip) return RecordCue.Lift
        if (old.awaitingFlip && !new.awaitingFlip) return RecordCue.Drop
        return null
    }
}
