package com.nuvio.app.features.music.library

/**
 * Ladder phase 9: audition. Pressing Enter, A or clicking a rung plays the artist from the hook ([findHook], phase 8); a
 * second press on the rung that is playing stops it, and a press on another rung moves on to that one. Arrowing over
 * rungs is silent: it only moves the cursor, and the room takes on the artist's palette and [MotionProfile]. This file is
 * the logic; [MusicLadderScreen] and [LadderRoom] draw it.
 *
 * What plays: the artist's album as phase 6 picks it ([resolveRungAlbum]), and on it the first real song ([pickAuditionTrack]:
 * an intro, interlude or skit is passed over, because a hook found in a 40-second intro is not the sound of the artist).
 * Its synced lyric (LRCLIB, as Now Playing uses) gives the chorus time; with no synced lyric the fixed offset is used.
 * The song is opened at that time ([com.nuvio.app.features.music.MusicPlayer.play] with a start position), so the
 * listener never hears the intro first. After the hook the song simply carries on.
 */

/**
 * The rung under the cursor after an arrow key: [delta] (+1 down, -1 up) steps from [current], stopping at the first and
 * last rung (it does not wrap, so a held key rests at the end). With nothing focused yet, either direction lands on the
 * first rung. -1 when there are no rungs.
 */
internal fun moveFocus(current: Int, delta: Int, count: Int): Int {
    if (count <= 0) return -1
    if (current !in 0 until count) return 0
    return (current + delta).coerceIn(0, count - 1)
}

// region the room

// endregion
