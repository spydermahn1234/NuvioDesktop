package com.nuvio.app.features.music

import com.nuvio.app.features.trailer.TrailerPlaybackSource
import kotlin.math.abs

/**
 * fork:still-picture - a "video" that is one picture, nearly always the record's cover (Nick, Dec 27 2026: "The Way You Make Me
 * Feel" got one, because it has 1080 lines and the video only 480). It is told by its shape, or by how little there is of it.
 */
internal object StillPicture {
    private const val SHARP_LINES = 680
    /** Real videos of 720 lines and more had 600 kbps at the least; covers had 80 to 130. */
    private const val SHARP_KBPS = 200
    private const val COARSE_KBPS = 45

    private val CLEN = Regex("[?&]clen=(\\d+)")
    private val DUR = Regex("[?&]dur=(\\d+(?:\\.\\d+)?)")

    fun isSquare(width: Int, height: Int): Boolean = width > 0 && height > 0 && abs(width - height) <= height / 20

    /** By the size and the length that a YouTube link gives of itself; null without them. */
    fun kbps(url: String): Int? {
        val bytes = CLEN.find(url)?.groupValues?.get(1)?.toLongOrNull() ?: return null
        val seconds = DUR.find(url)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it > 1.0 } ?: return null
        return (bytes * 8 / seconds / 1_000).toInt()
    }

    fun isStill(source: TrailerPlaybackSource): Boolean {
        if (source.square) return true
        // A progressive link has the sound in it.
        if (source.audioUrl == null) return false
        val kbps = kbps(source.videoUrl) ?: return false
        return kbps < if (source.heightPx >= SHARP_LINES) SHARP_KBPS else COARSE_KBPS
    }
}
