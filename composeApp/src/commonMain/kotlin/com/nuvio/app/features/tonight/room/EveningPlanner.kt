// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight.room

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.serialization.Serializable

internal enum class PlanKind { Music, Break, Premiere, Film, After, Extra, Live, Kept, WindDown }

/** What a slot starts, as the rest of Nuvio knows it. */
@Serializable
internal data class PlanRef(val type: String, val id: String, val name: String)

/** From [startMs] up to, and not including, [endMs]. */
@Serializable
internal data class PlanSlot(val id: String, val kind: PlanKind, val name: String, val startMs: Long, val endMs: Long, val ref: PlanRef? = null, val channel: String = "") {
    val minutes: Int get() = ((endMs - startMs) / MINUTE).toInt()
    /** Something with an end of its own, which is seen whole or not at all. */
    val whole: Boolean get() = kind == PlanKind.Film || kind == PlanKind.Extra
}

/** An evening that was accepted. Each change to it is a new [rev]. */
@Serializable
internal data class EveningPlan(val rev: Int, val finishMs: Long, val windMinutes: Int, val slots: List<PlanSlot>)

internal data class PlanTitle(val ref: PlanRef, val minutes: Int)

internal data class PlanDraft(
    val startMs: Long,
    val finishMs: Long,
    val musicMinutes: Int = 0,
    val breakMinutes: Int = 0,
    /** The break stays, whatever else has to go. */
    val breakMust: Boolean = false,
    /** Kept whole, or there is no plan. */
    val film: PlanTitle? = null,
    /** What the viewer allows for a Premiere; Nuvio does not know how long one takes. */
    val premiereMinutes: Int = 0,
    val afterMinutes: Int = 0,
    val extras: List<PlanTitle> = emptyList(),
    /** Live programmes, and times that are not free. */
    val fixed: List<PlanSlot> = emptyList(),
    val windMinutes: Int = 0,
)

internal enum class PlanClash { Past, Overlap, LiveBegun, NoRoom }

internal sealed interface PlanResult {
    /** [dropped]: the slots there was no room for. [overrun]: minutes what is playing now goes on after the finish time. */
    data class Ready(val slots: List<PlanSlot>, val dropped: List<PlanSlot> = emptyList(), val overrun: Int = 0) : PlanResult

    /** [short]: how many minutes are missing. */
    data class Clash(val why: PlanClash, val short: Int = 0, val what: String = "") : PlanResult
}

/** A plan to be looked at. [base] is the plan it was made from, 0 for none. */
internal data class PlanProposal(val base: Int, val finishMs: Long, val windMinutes: Int, val ready: PlanResult.Ready)

internal enum class PlanAnswer { Accepted, Stale, Replaced }

internal enum class SlotState(val label: String) { Done("Done"), Playing("Playing now"), Now("Now"), Suggested("Suggested now"), Next("Next"), Later(""), Missed("Missed") }

internal const val MINUTE = 60_000L

/** fork:read-the-room - puts an evening together, and moves it when it starts late. Nothing here starts, stops or schedules anything. Pure; tested in EveningPlannerTest. */
internal object EveningPlanner {
    private const val STEP = 5
    private const val LEAST_MUSIC = 10

    private fun whole(ms: Long): Long = ms - Math.floorMod(ms, MINUTE)

    /** The first time from [from] on with [minutes] free in one piece before [until]. */
    private fun place(from: Long, minutes: Int, until: Long, busy: List<PlanSlot>): Long? {
        var at = from
        while (true) {
            val end = at + minutes * MINUTE
            if (end > until) return null
            at = busy.firstOrNull { it.startMs < end && it.endMs > at }?.endMs ?: return at
        }
    }

    /** The longest free piece between [from] and [until]. */
    private fun room(from: Long, until: Long, busy: List<PlanSlot>): Int {
        var at = from
        var most = 0L
        for (b in busy.sortedBy { it.startMs }) {
            if (b.endMs <= at || b.startMs >= until) continue
            most = maxOf(most, b.startMs - at)
            at = maxOf(at, b.endMs)
        }
        return (maxOf(most, until - at) / MINUTE).toInt()
    }

    /** Two fixed things at one time, a programme that is running already, or one that goes on too long. */
    private fun clash(fixed: List<PlanSlot>, start: Long, until: Long): PlanResult.Clash? {
        val sorted = fixed.sortedBy { it.startMs }
        sorted.zipWithNext().firstOrNull { (a, b) -> b.startMs < a.endMs }?.let { (a, b) ->
            return PlanResult.Clash(PlanClash.Overlap, ((a.endMs - b.startMs) / MINUTE).toInt(), listOf(a, b).first { it.kind == PlanKind.Live || it === b }.name)
        }
        for (f in sorted) if (f.kind == PlanKind.Live) {
            if (f.startMs < start) return PlanResult.Clash(PlanClash.LiveBegun, 0, f.name)
            if (f.endMs > until) return PlanResult.Clash(PlanClash.NoRoom, ((f.endMs - until) / MINUTE).toInt(), f.name)
        }
        return null
    }

    private fun windDown(slots: List<PlanSlot>, start: Long, finish: Long, wind: Int): PlanSlot? {
        val from = maxOf(start, slots.maxOfOrNull { it.endMs } ?: start)
        return if (wind > 0 && from < finish) PlanSlot("windDown", PlanKind.WindDown, "Wind down", from, finish) else null
    }

    fun plan(d: PlanDraft): PlanResult {
        val start = whole(d.startMs)
        val finish = whole(d.finishMs)
        if (finish <= start) return PlanResult.Clash(PlanClash.Past)
        val until = finish - d.windMinutes * MINUTE
        val fixed = d.fixed.filter { it.endMs > start && it.startMs < finish }.sortedBy { it.startMs }
        clash(fixed, start, until)?.let { return it }

        fun attempt(music: Int, rest: Boolean): List<PlanSlot>? {
            val out = ArrayList<PlanSlot>()
            var at = start
            fun add(id: String, kind: PlanKind, name: String, minutes: Int, ref: PlanRef? = null): Boolean {
                val from = place(at, minutes, until, fixed) ?: return false
                at = from + minutes * MINUTE
                out += PlanSlot(id, kind, name, from, at, ref)
                return true
            }
            if (music > 0 && !add("mix", PlanKind.Music, "Music", music)) return null
            if (rest && d.breakMinutes > 0 && !add("break", PlanKind.Break, "Break", d.breakMinutes)) return null
            d.film?.let { film ->
                val before = d.premiereMinutes
                val from = place(at, before + film.minutes, until, fixed) ?: return null
                if (before > 0) out += PlanSlot("premiere", PlanKind.Premiere, "Premiere", from, from + before * MINUTE, film.ref)
                at = from + (before + film.minutes) * MINUTE
                out += PlanSlot("film", PlanKind.Film, film.ref.name, at - film.minutes * MINUTE, at, film.ref)
            }
            return out
        }

        // Music gives way first, then a break that may go.
        val music = generateSequence(d.musicMinutes) { it - STEP }.takeWhile { it >= LEAST_MUSIC }.toList() + 0
        val placed = music.firstNotNullOfOrNull { attempt(it, true) } ?: (if (d.breakMust) null else music.firstNotNullOfOrNull { attempt(it, false) })
        if (placed == null) {
            val need = (d.film?.let { it.minutes + d.premiereMinutes } ?: 0) + if (d.breakMust) d.breakMinutes else 0
            return PlanResult.Clash(PlanClash.NoRoom, (need - room(start, until, fixed)).coerceAtLeast(1), d.film?.ref?.name ?: "Break")
        }
        val (slots, dropped) = finishOff(placed, fixed, until, listOfNotNull(
            d.afterMinutes.takeIf { it > 0 && d.film != null }?.let { PlanSlot("after", PlanKind.After, "After the film", 0, it * MINUTE) },
        ) + d.extras.mapIndexed { i, e -> PlanSlot(if (i == 0) "extra" else "extra$i", PlanKind.Extra, e.ref.name, 0, e.minutes * MINUTE, e.ref) }, start)
        val gone = listOfNotNull(
            PlanSlot("mix", PlanKind.Music, "Music", 0, d.musicMinutes * MINUTE).takeIf { d.musicMinutes > 0 && slots.none { it.id == "mix" } },
            PlanSlot("break", PlanKind.Break, "Break", 0, d.breakMinutes * MINUTE).takeIf { d.breakMinutes > 0 && slots.none { it.id == "break" } },
        )
        return PlanResult.Ready((slots + listOfNotNull(windDown(slots, start, finish, d.windMinutes))).sortedBy { it.startMs }, gone + dropped)
    }

    /** Puts what may be left out behind what is there, each whole or not at all. */
    private fun finishOff(placed: List<PlanSlot>, fixed: List<PlanSlot>, until: Long, wanted: List<PlanSlot>, from: Long): Pair<List<PlanSlot>, List<PlanSlot>> {
        val out = ArrayList(placed)
        val dropped = ArrayList<PlanSlot>()
        var at = placed.maxOfOrNull { it.endMs } ?: from
        for (w in wanted) {
            val start = place(maxOf(at, w.startMs), w.minutes, until, fixed)
            // The talk after a film belongs right after it.
            if (start == null || w.kind == PlanKind.After && start != at) dropped += w else {
                at = start + w.minutes * MINUTE
                out += w.copy(startMs = start, endMs = at)
            }
        }
        return (out + fixed) to dropped
    }

    /**
     * The rest of [plan] from [nowMs] on, when what comes next begins [late] minutes after its time. What is over stays as it was, and so
     * does what is [playing], up to its real end. [left]: minutes that are left of a title that was begun. [done]: seen to the end.
     */
    fun replan(plan: EveningPlan, nowMs: Long, late: Int, playing: String? = null, left: Map<String, Int> = emptyMap(), done: Set<String> = emptySet()): PlanResult {
        val now = whole(nowMs)
        val finish = plan.finishMs
        val until = finish - plan.windMinutes * MINUTE
        val running = plan.slots.firstOrNull { it.id == playing }?.let { s -> s.copy(startMs = minOf(s.startMs, now), endMs = now + (left[s.id] ?: ((s.endMs - now) / MINUTE).toInt().coerceAtLeast(0)) * MINUTE) }
        // A Premiere is over with its film, not with the clock: it opens the film whenever that begins.
        fun over(s: PlanSlot) = when {
            s.kind == PlanKind.Premiere -> playing == "film" || "film" in done || "film" in left
            else -> s.id in done || s.endMs <= now && !s.whole
        }
        val past = plan.slots.filter { it.id != playing && over(it) && it.kind != PlanKind.WindDown }
        val ahead = plan.slots.filter { it.id != playing && !over(it) && it.kind != PlanKind.WindDown }
        val live = ahead.filter { it.kind == PlanKind.Live && it.startMs < now }
        val fixed = ahead.filter { it.kind == PlanKind.Live && it.startMs >= now || it.kind == PlanKind.Kept }
        clash(fixed, now, until)?.let { return it }
        val from = running?.endMs ?: now

        // Music or a break that is running keeps its end, unless the viewer says that all is later.
        val movable = ahead.filter { it !in fixed && it !in live }
        fun attempt(without: Set<PlanKind>): Pair<List<PlanSlot>, List<PlanSlot>>? {
            val out = ArrayList<PlanSlot>()
            val dropped = ArrayList<PlanSlot>()
            var at = from
            val film = movable.firstOrNull { it.kind == PlanKind.Film }
            for (s in movable) {
                if (s.kind in without) { dropped += s; continue }
                if (s.kind == PlanKind.Music || s.kind == PlanKind.Break) {
                    if (s.startMs <= now) { out += s.copy(endMs = maxOf(s.endMs, from)); at = maxOf(at, s.endMs); continue }
                }
                // The Premiere and its film are one piece.
                if (s.kind == PlanKind.Premiere) continue
                val opening = if (s.kind == PlanKind.Film) movable.firstOrNull { it.kind == PlanKind.Premiere } else null
                val minutes = left[s.id] ?: s.minutes
                val piece = minutes + (opening?.minutes ?: 0)
                val wanted = maxOf(at, (opening ?: s).startMs + late * MINUTE)
                val start = place(wanted, piece, until, fixed)
                if (start == null || s.kind == PlanKind.After && start != at) {
                    if (s === film) return null
                    dropped += s
                    continue
                }
                if (opening != null) out += opening.copy(startMs = start, endMs = start + opening.minutes * MINUTE)
                at = start + piece * MINUTE
                out += s.copy(startMs = at - minutes * MINUTE, endMs = at)
            }
            return out to dropped
        }
        val (rest, dropped) = attempt(emptySet()) ?: attempt(setOf(PlanKind.Music)) ?: attempt(setOf(PlanKind.Music, PlanKind.Break)) ?: run {
            val film = movable.first { it.kind == PlanKind.Film }
            val need = (left["film"] ?: film.minutes) + (movable.firstOrNull { it.kind == PlanKind.Premiere }?.minutes ?: 0)
            val begin = maxOf(from, film.startMs + late * MINUTE)
            return PlanResult.Clash(PlanClash.NoRoom, (need - room(begin, until, fixed)).coerceAtLeast(1), film.name)
        }
        val slots = listOfNotNull(running) + rest + fixed
        return PlanResult.Ready(
            past + (slots + listOfNotNull(windDown(slots, now, finish, plan.windMinutes))).sortedBy { it.startMs },
            live + dropped, (((running?.endMs ?: 0L) - finish) / MINUTE).toInt().coerceAtLeast(0),
        )
    }

    /**
     * Whether [proposal] may take the place of [current] at [nowMs]. A second press finds a newer plan, and one that was looked at for too
     * long begins in the past: both are left as they are.
     */
    fun answer(current: EveningPlan?, proposal: PlanProposal, nowMs: Long, begun: Set<String> = emptySet()): PlanAnswer = when {
        (current?.rev ?: 0) != proposal.base -> PlanAnswer.Replaced
        proposal.finishMs <= nowMs -> PlanAnswer.Stale
        proposal.ready.slots.any { it.whole && it.id !in begun && it.startMs < nowMs - GRACE && it.endMs > nowMs } -> PlanAnswer.Stale
        else -> PlanAnswer.Accepted
    }

    private const val GRACE = 3 * MINUTE

    /** How the slots stand now. Only the player makes one "Playing now". */
    fun states(slots: List<PlanSlot>, nowMs: Long, playing: String?, done: Set<String>): Map<String, SlotState> {
        val next = slots.firstOrNull { it.startMs > nowMs }?.id
        return slots.associate { s ->
            val media = s.whole || s.kind == PlanKind.Live || s.kind == PlanKind.Music
            s.id to when {
                s.id == playing -> SlotState.Playing
                s.id in done -> SlotState.Done
                s.endMs <= nowMs -> if (s.whole || s.kind == PlanKind.Live) SlotState.Missed else SlotState.Done
                s.startMs <= nowMs -> if (media) SlotState.Suggested else SlotState.Now
                s.id == next -> SlotState.Next
                else -> SlotState.Later
            }
        }
    }

    /** Whole minutes that the next title should have begun ago; 0: it is in time, or on. */
    fun lateBy(slots: List<PlanSlot>, nowMs: Long, playing: String?, done: Set<String>): Int {
        if (playing != null) return 0
        val next = slots.firstOrNull { it.whole && it.id !in done } ?: return 0
        val opening = slots.firstOrNull { it.kind == PlanKind.Premiere }?.takeIf { next.kind == PlanKind.Film } ?: next
        return ((nowMs - opening.startMs) / MINUTE).toInt().coerceAtLeast(0)
    }

    /** Minutes to the end of something [positionMs] in, a begun minute counting whole. */
    fun leftMinutes(positionMs: Long, durationMs: Long): Int = ((durationMs - positionMs).coerceAtLeast(0) + MINUTE - 1).div(MINUTE).toInt()

    // ---- The clock on the wall. ----

    sealed interface WallTime {
        data class At(val ms: Long) : WallTime
        /** The clocks go forward over it. [ms]: the moment they do. */
        data class Missing(val ms: Long) : WallTime
        /** It is that time twice. */
        data class Twice(val firstMs: Long, val secondMs: Long) : WallTime
    }

    fun wall(date: LocalDate, minuteOfDay: Int, zone: ZoneId): WallTime {
        val at = LocalDateTime.of(date, LocalTime.ofSecondOfDay(Math.floorMod(minuteOfDay, 1_440) * 60L))
        val offsets = zone.rules.getValidOffsets(at)
        return when (offsets.size) {
            0 -> WallTime.Missing(zone.rules.getTransition(at).instant.toEpochMilli())
            1 -> WallTime.At(at.toInstant(offsets[0]).toEpochMilli())
            else -> offsets.map { at.toInstant(it).toEpochMilli() }.sorted().let { WallTime.Twice(it[0], it[1]) }
        }
    }

    /** Bedtime of the evening [nowMs] is in, never later than it can be meant. It may be over: then nothing is planned until the viewer says when to finish. */
    fun finishOf(nowMs: Long, bedMinute: Int, zone: ZoneId): Long {
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        val minute = now.hour * 60 + now.minute
        // As What to watch counts it: a bedtime more than six hours behind the clock is the next one.
        val date = when {
            bedMinute - minute < -6 * 60 -> now.toLocalDate().plusDays(1)
            // Just after midnight, a bedtime late in the evening was yesterday's.
            minute < 6 * 60 && bedMinute >= 18 * 60 -> now.toLocalDate().minusDays(1)
            else -> now.toLocalDate()
        }
        return when (val at = wall(date, bedMinute, zone)) {
            is WallTime.At -> at.ms
            is WallTime.Missing -> at.ms
            is WallTime.Twice -> at.firstMs
        }
    }
}
