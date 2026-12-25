package com.nuvio.app.features.music.identity

import kotlinx.serialization.Serializable

/**
 * The colours an artist's room is built from, derived once from artwork and stored with the library.
 *
 * Colours are opaque ARGB held as [Long] (`0xFFRRGGBB`) so the stored JSON stays plain and this file
 * needs no Compose types: everything here is a pure function and runs in common tests.
 */
@Serializable
data class ArtworkPalette(
    /** Buttons, progress lines, links. Readable on a dark surface (>= 4.5:1). */
    val accent: Long,
    /** Text or icons drawn on [accent] (>= 4.5:1). */
    val onAccent: Long,
    /** Mid-dark wash of the same hue: era tints, chip fills, glows. */
    val tint: Long,
    /** Near-black of the same hue: the ground behind a room. */
    val ground: Long,
    /**
     * The image URL this palette was asked for (the first candidate, whether or not it was the one
     * that yielded a colour). When the artist's art changes this stops matching and the palette is
     * derived again; otherwise it is never recomputed.
     */
    val forUrl: String? = null,
)
