// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.parts

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/*
 * fork:the-band - a song taken apart (Nick, Dec 27 2026: "The Band"; mockup: the page "Nuvio Stage: second act"). A model on
 * the graphics card splits it into the voice, the drums, the bass and all others while it plays, faster than it plays. The
 * show draws each from how loud it really is, and the Stage's menu plays them alone.
 */

internal enum class Part { Voice, Drums, Bass, Others }

/** Frames are as long as the track map's. */
internal const val PARTS_FRAME_MS = 25

/**
 * How loud each part is, [frames] frames of it so far ([levels], in the order of [Part]: 0..255, the square root of the loudness),
 * and the note the bass plays ([notes]: four times the key's number, 0 where there is none).
 */
internal class SongParts(val frames: Int, val levels: List<ByteArray>, val notes: ByteArray, val complete: Boolean) {
    /** What counts as loud for each part of this song. */
    private val full = levels.map { l ->
        val heard = (0 until frames).map { l[it].toInt() and 0xFF }.filter { it > QUIET }.sorted()
        maxOf(SOFT, if (heard.isEmpty()) 255 else heard[(heard.size - 1) * 97 / 100]) / 255f
    }

    private fun raw(part: Part, frame: Int): Float = if (frame in 0 until frames) (levels[part.ordinal][frame].toInt() and 0xFF) / 255f else 0f

    fun has(atMs: Long): Boolean = atMs >= 0 && atMs / PARTS_FRAME_MS < frames

    /** 0..1, how loud [part] is at [atMs] beside its loudest in this song. */
    fun level(part: Part, atMs: Long): Float {
        val at = atMs / PARTS_FRAME_MS.toFloat() - 0.5f
        val f = kotlin.math.floor(at).toInt()
        val s = at - f
        // Three frames, or a drawn word trembles with every breath.
        fun even(i: Int) = (raw(part, i - 1) + 2f * raw(part, i) + raw(part, i + 1)) / 4f
        val v = (even(f) * (1f - s) + even(f + 1) * s) / full[part.ordinal]
        return ((v - FLOOR) / (1f - FLOOR)).coerceIn(0f, 1f)
    }

    /** The key the bass plays in [frame] (28: the low E), or null. */
    fun note(frame: Int): Float? = if (frame !in 0 until frames) null else (notes[frame].toInt() and 0xFF).takeIf { it > 0 }?.let { it / 4f }

    /** How much of [fromMs, toMs) the voice is heard in, 0..1. */
    fun sung(fromMs: Long, toMs: Long): Float {
        val a = (fromMs / PARTS_FRAME_MS).toInt().coerceAtLeast(0)
        val b = (toMs / PARTS_FRAME_MS).toInt().coerceAtMost(frames)
        return if (b <= a) 0f else (a until b).count { raw(Part.Voice, it) / full[Part.Voice.ordinal] > 0.35f } / (b - a).toFloat()
    }

    /** Whether there is a bass line to draw at all. */
    val hasBass: Boolean by lazy { frames > 0 && (0 until frames).count { notes[it].toInt() != 0 } > frames / 12 }

    private companion object {
        const val QUIET = 10
        const val SOFT = 36
        /** What leaks from the other parts is under this. */
        const val FLOOR = 0.12f
    }
}

private const val PARTS_MAGIC = 0x4E505431

/** For the disk. After a change of the model or of what is kept, change [PARTS_MAGIC]: the songs are then split again. */
internal fun encodeSongParts(p: SongParts): ByteArray {
    val out = ByteArray(8 + p.frames * 5)
    for (i in 0..3) { out[i] = (PARTS_MAGIC ushr (24 - i * 8)).toByte(); out[4 + i] = (p.frames ushr (24 - i * 8)).toByte() }
    (p.levels + p.notes).forEachIndexed { i, a -> a.copyInto(out, 8 + i * p.frames, 0, p.frames) }
    return out
}

internal fun decodeSongParts(b: ByteArray): SongParts? {
    if (b.size < 8) return null
    fun int(at: Int) = (0..3).fold(0) { v, i -> (v shl 8) or (b[at + i].toInt() and 0xFF) }
    val frames = int(4)
    if (int(0) != PARTS_MAGIC || frames <= 0 || b.size != 8 + frames * 5) return null
    fun part(i: Int) = b.copyOfRange(8 + i * frames, 8 + (i + 1) * frames)
    return SongParts(frames, List(4) { part(it) }, part(4), complete = true)
}

/** What the person hears of a song. */
internal enum class Heard(val word: String) {
    All("everything"), NoVoice("all but the voice"), Voice("the voice alone"), Drums("the drums alone"), Bass("the bass alone"),
}

/** The parts of the song loaded as [loadId]. [audible]: they are on the disk as sound too, and can be played alone. */
internal data class LiveParts(val loadId: Long, val parts: SongParts?, val audible: Boolean = false, val working: Boolean = false)

/** Between the player's surface, which has the song split, and the Stage. */
internal object SongPartsLive {
    private val _state = MutableStateFlow<LiveParts?>(null)
    val state: StateFlow<LiveParts?> = _state

    /** What is to be heard, for one song: the next begins whole. */
    private val _heard = MutableStateFlow<Pair<Long, Heard>?>(null)
    val heard: StateFlow<Pair<Long, Heard>?> = _heard

    fun publish(live: LiveParts) { _state.value = live }
    fun hear(loadId: Long, what: Heard) { _heard.value = loadId to what }
    fun heardOf(loadId: Long): Heard = _heard.value?.takeIf { it.first == loadId }?.second ?: Heard.All
}

/** Whether this computer can take songs apart; if the model is not here yet, it starts to come. */
internal expect fun songPartsReady(): Boolean
