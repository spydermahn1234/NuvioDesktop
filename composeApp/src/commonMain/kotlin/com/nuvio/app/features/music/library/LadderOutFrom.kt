package com.nuvio.app.features.music.library

import kotlinx.serialization.Serializable

/**
 * Ladder phase 4b: out-from mode, as pure data (no Compose, no network, so it is unit-tested).
 *
 * Into mode is for an artist the person has never heard: the ladder climbs into the artist's genre. Out-from is for
 * an artist they already love: the ladder starts next to that artist and leads away from them, into a *neighbouring*
 * genre, so rung 1 sounds most like the artist and the last rung is the purest form of the new genre.
 *
 * It is the same [buildLadder], with two things changed: the target is the destination genre (the artist's second
 * genre, or a neighbour found by tag co-occurrence), and closeness is measured against the artist alone
 * (`anchors`), not the whole Library. The Library still decides who never stands on a rung. The artist is never on
 * their own ladder.
 */

@Serializable
internal enum class LadderMode { Into, OutFrom }
