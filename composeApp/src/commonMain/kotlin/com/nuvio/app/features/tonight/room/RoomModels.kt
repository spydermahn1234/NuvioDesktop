// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight.room

import com.nuvio.app.features.tonight.TonightTitle

/*
 * fork:read-the-room - Read the Room, a second way into What to watch: three picks, one pick, or an evening planned around a
 * finish time. Everything is worked out on this PC. This file holds only what the other files talk about.
 */

/** What the evening is for. Each one is about how much a title asks of the viewer, never about how the viewer is. */
internal enum class RoomIntent(val label: String) {
    Easy("Easy viewing"), Gentle("Gentle"), Focus("Focus"), Quick("Quick"), Curious("Curious"),
    Background("Background"), DateNight("Date night"), Surprise("Surprise me"),
}

internal enum class RoomEnergy(val label: String) { Low("Low"), Some("Some"), Plenty("Plenty") }

internal enum class RoomMood(val label: String) { Quiet("Quiet"), Okay("Okay"), Lively("Lively") }

/** Said by the viewer, for this evening only; null is "skipped". Never written to the disk. */
internal data class RoomChoices(
    val energy: RoomEnergy? = null,
    val mood: RoomMood? = null,
    val intent: RoomIntent? = null,
    /** Only ever what the viewer said tonight: a weekday says nothing. */
    val workTomorrow: Boolean? = null,
) {
    /** The same text for the same choices in every run (an enum's hashCode is not). */
    val seed: String get() = listOf(energy?.name, mood?.name, intent?.name).joinToString("|")
}

internal enum class RoomSlot(val label: String) { SwitchOff("Switch off"), Absorbed("Get absorbed"), Discover("Discover") }

internal data class RoomPick(val slot: RoomSlot, val title: TonightTitle)

internal enum class RoomReason(val label: String) {
    TooLong("Too long"), TooSerious("Too serious"), AlreadySeen("Already seen it"), DifferentMood("Different mood"),
    TooFamiliar("Too familiar"), DontFancy("Don’t fancy it"), Different("Completely different"),
}

/** One of two people, for this session. [name] only where that person chose to show it. */
internal data class RoomPerson(val name: String? = null, val likes: List<String> = emptyList(), val avoid: String? = null) {
    val valid: Boolean get() = likes.isNotEmpty()
}

internal enum class RoomWay(val label: String) { Both("Both of you"), Halfway("Meet halfway"), Chance("Take a chance") }

/** A title and what each of the two would make of it, 0..1. */
internal data class RoomShared<T>(val item: T, val key: String, val a: Float, val b: Float, val novelty: Float = 0.5f)
