package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * fork:auditorium reactions - how a reaction ([CrowdMoment.reaction]) changes the seated audience's poses, and when
 * the closing's applause plays. Pure and deterministic: who joins in, how much and how late is hashed from each
 * patron's id, so a reaction looks the same every time it is drawn at the same moment, and different people join in
 * different reactions. Every move is a smooth envelope over the reaction's age; people join 60..250 ms apart.
 * Walkers are never touched; for the applause, people standing at their seat (about to leave) clap too.
 */
object CrowdReactions {
    /** How long each kind plays out (ms of [CrowdReaction.ageMs]). */
    fun durationMs(kind: CrowdReactionKind): Long = when (kind) {
        CrowdReactionKind.Flinch -> 1_700L
        CrowdReactionKind.Gasp -> 2_200L
        CrowdReactionKind.Laugh -> 3_400L
        CrowdReactionKind.Hush -> 4_000L
        CrowdReactionKind.Applause -> APPLAUSE_MS
    }

    const val APPLAUSE_MS = 4_200L

    /** The closing's applause needs at least this TMDB rating (and, when known, this many votes). */
    const val APPLAUSE_MIN_RATING = 7.0
    const val APPLAUSE_MIN_VOTES = 50

    /** A heard reaction as it plays out on the crowd's clock: null once it is over (or before it began). */
    fun live(kind: CrowdReactionKind, strength: Float, startSec: Float, nowSec: Float): CrowdReaction? {
        if (!startSec.isFinite() || !nowSec.isFinite()) return null
        val age = ((nowSec - startSec) * 1000f).toLong()
        if (age < 0L || age >= durationMs(kind)) return null
        return CrowdReaction(kind, clamp01(strength), age)
    }

    /** 0..1 the applause's strength for [facts]: 0 (none) under 7.0; 0.3 at 7.0 rising to 1 at 8.5 and over. */
    fun applauseStrength(facts: CrowdFacts?): Float {
        val rating = facts?.voteAverage ?: return 0f
        if (!rating.isFinite() || rating < APPLAUSE_MIN_RATING) return 0f
        val votes = facts.voteCount
        if (votes != null && votes < APPLAUSE_MIN_VOTES) return 0f
        return clamp01(0.3f + 0.7f * ((rating - APPLAUSE_MIN_RATING) / 1.5).toFloat())
    }

    /**
     * The closing's applause at [elapsedMs] (real ms into the closing at [length]): from when the house lights start
     * coming up, for [APPLAUSE_MS]; null outside that or for a film under the bar.
     */
    fun applauseAt(facts: CrowdFacts?, elapsedMs: Long, length: AuditoriumLength): CrowdReaction? {
        val strength = applauseStrength(facts)
        if (strength <= 0f) return null
        val scale = if (length.scale > 0f && length.scale.isFinite()) length.scale else 1f
        val normal = (elapsedMs.coerceAtLeast(0L) / scale).toLong()
        val age = normal - AuditoriumRules.CLOSE_LIGHTS_START
        if (age < 0L || age >= APPLAUSE_MS) return null
        return CrowdReaction(CrowdReactionKind.Applause, strength, age)
    }

    /** The murmur's share during [reaction]: a hush lets it fall away to a third; everything else leaves it be. */
    fun murmurScale(reaction: CrowdReaction?): Float {
        if (reaction == null || reaction.kind != CrowdReactionKind.Hush) return 1f
        val e = envelope(reaction.ageMs.toFloat(), 600f, 2_800f, durationMs(CrowdReactionKind.Hush).toFloat())
        return 1f - 0.65f * e * (0.6f + 0.4f * clamp01(reaction.strength))
    }

    /**
     * [pose] changed by [reaction] for [p]. [seated]: they are in their seat (not walking). [partnerCol]: the column
     * of the partner they whisper to, if seated in the same row. [timeSec]: the hall's free-running clock.
     */
    fun alter(
        p: Patron,
        pose: PatronPose,
        reaction: CrowdReaction?,
        seated: Boolean,
        partnerCol: Int?,
        timeSec: Float,
    ): PatronPose {
        if (reaction == null || pose.visible <= 0f) return pose
        val kind = reaction.kind
        // Standing at their own seat about to leave: they clap where they stand. Nobody else who is not seated.
        val atSeat = pose.row == p.row.toFloat() && pose.col == p.col.toFloat()
        if (!seated && !(kind == CrowdReactionKind.Applause && atSeat)) return pose
        val strength = clamp01(reaction.strength)
        val salt = kind.ordinal * 101 + 13
        val joins = kind == CrowdReactionKind.Hush || hash01(p.id, salt) < joinShare(kind, strength)
        if (!joins) return pose
        val delay = 60f + 190f * hash01(p.id, salt + 1)
        val a = reaction.ageMs.toFloat() - delay
        if (a <= 0f) return pose
        val amp = (0.6f + 0.4f * hash01(p.id, salt + 2)) * (0.5f + 0.5f * strength)
        // Over (back to the pose as it was) a little before the reaction is: nothing snaps when it ends.
        val end = durationMs(kind).toFloat() - delay - 50f
        val t = if (timeSec.isFinite()) timeSec else 0f
        return when (kind) {
            CrowdReactionKind.Flinch -> {
                val e = envelope(a, 110f, 350f, end)
                val side = if (hash01(p.id, salt + 3) < 0.5f) -1f else 1f
                // A few half rise out of their seats; never the tall one (who must stay below the screen).
                val riser = !p.tall && hash01(p.id, salt + 4) < 0.25f
                pose.copy(
                    bob = pose.bob - 0.07f * amp * e,
                    lean = (pose.lean + side * 0.18f * amp * e).coerceIn(-1f, 1f),
                    rise = if (riser) max(pose.rise, 0.14f * amp * e) else pose.rise,
                    turn = pose.turn * (1f - 0.6f * e),
                    act = if (hash01(p.id, salt + 8) < 0.4f) pose.act.copy(hands = e * amp) else pose.act,
                )
            }
            CrowdReactionKind.Gasp -> {
                val e = envelope(a, 260f, 900f, end)
                pose.copy(
                    bob = pose.bob - 0.025f * amp * e,
                    rise = if (p.tall) pose.rise else max(pose.rise, 0.07f * amp * e),
                    turn = pose.turn * (1f - 0.8f * e),
                )
            }
            CrowdReactionKind.Laugh -> {
                val e = envelope(a, 200f, 1_100f, end)
                val phase = hash01(p.id, salt + 5) * 2f * PI.toFloat()
                // Shoulders shake at ~4 Hz, dying away; heads tip back (up) a little.
                val shake = sin(2f * PI.toFloat() * (3.6f + 0.8f * hash01(p.id, salt + 6)) * (a / 1000f) + phase)
                val decay = 1f - 0.6f * clamp01(a / end)
                var lean = pose.lean
                if (partnerCol != null && partnerCol != p.col) {
                    val toward = if (partnerCol > p.col) 1f else -1f
                    val l = toward * 0.28f * amp * e
                    if (abs(l) > abs(lean)) lean = l
                }
                pose.copy(
                    bob = pose.bob + 0.022f * amp * e * decay * shake + 0.02f * amp * e,
                    lean = lean.coerceIn(-1f, 1f),
                )
            }
            CrowdReactionKind.Hush -> {
                // Everyone goes still: idle turns, leans and bobs ease away, and come back after.
                val e = envelope(a, 700f, 2_900f, end) * (0.7f + 0.3f * strength)
                pose.copy(
                    turn = pose.turn * (1f - 0.9f * e),
                    lean = pose.lean * (1f - 0.8f * e),
                    bob = pose.bob * (1f - e),
                )
            }
            CrowdReactionKind.Applause -> {
                val e = envelope(a, 300f, 3_300f, end)
                val phase = hash01(p.id, salt + 5) * 2f * PI.toFloat()
                val rate = 2.8f + 0.9f * hash01(p.id, salt + 6)
                val clap = 0.5f + 0.5f * sin(2f * PI.toFloat() * rate * t + phase)
                // A big one brings some of them to their feet (they stand more slowly than they clap).
                val stander = !p.tall && strength >= 0.7f && hash01(p.id, salt + 7) < (strength - 0.6f) * 1.3f
                val up = if (stander) envelope(a, 700f, 2_600f, end) else 0f
                pose.copy(
                    bob = pose.bob + 0.014f * amp * e * clap,
                    rise = max(pose.rise, 0.95f * up),
                    turn = pose.turn * (1f - 0.7f * e),
                    act = pose.act.copy(clap = e, clapOpen = clap, bite = pose.act.bite * (1f - e)),
                )
            }
        }
    }

    /** The share of the seated hall that joins in a reaction of [strength]. */
    private fun joinShare(kind: CrowdReactionKind, strength: Float): Float = when (kind) {
        CrowdReactionKind.Flinch -> 0.3f + 0.3f * strength
        CrowdReactionKind.Gasp -> 0.25f + 0.35f * strength
        CrowdReactionKind.Laugh -> 0.35f + 0.45f * strength
        CrowdReactionKind.Hush -> 1f
        CrowdReactionKind.Applause -> 0.6f + 0.4f * strength
    }

    /** 0 -> 1 over [attack] ms, held until [releaseFrom], back to 0 by [end]; smooth at every joint. */
    internal fun envelope(a: Float, attack: Float, releaseFrom: Float, end: Float): Float {
        if (a <= 0f || a >= end) return 0f
        val up = smoothstep(0f, attack, a)
        val down = 1f - smoothstep(releaseFrom, max(releaseFrom + 1f, end), a)
        return up * down
    }

    private fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        if (e1 == e0) return if (x >= e1) 1f else 0f
        val u = clamp01((x - e0) / (e1 - e0))
        return u * u * (3f - 2f * u)
    }

    private fun clamp01(v: Float): Float = if (v.isNaN()) 0f else v.coerceIn(0f, 1f)

    private fun hash01(a: Int, b: Int): Float {
        var h = a * 0x27d4eb2d xor (b * 0x165667b1) xor 0x5bd1e995
        h = h xor (h ushr 15)
        h *= 0x2c1b3c6d
        h = h xor (h ushr 12)
        h *= 0x297a2d39
        h = h xor (h ushr 15)
        return (h ushr 8).toFloat() / 16_777_216f
    }
}
