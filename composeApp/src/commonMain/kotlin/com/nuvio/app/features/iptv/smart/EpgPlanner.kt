// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import com.nuvio.app.features.iptv.IptvReminder
import java.util.TreeMap

/** What My channel is to be. Null [fromMs]: from now on. */
internal data class EpgForm(val fromMs: Long? = null, val untilMs: Long, val scope: EpgScope, val gap: Int, val pins: List<Airing> = emptyList())

internal sealed interface EpgLine {
    /** [before] and [after]: minutes to wait first, and that are left at the end. */
    data class Ready(val slots: List<Airing>, val before: Int, val after: Int) : EpgLine {
        val minutes: Int get() = slots.sumOf { it.minutes }
        val gaps: List<Int> get() = slots.zipWithNext { a, b -> ((b.startMs - a.endMs) / MIN).toInt() }
    }
    data object Nothing : EpgLine
    /** The one the viewer wants cannot be in it. */
    data class Pinned(val pin: Airing, val why: String) : EpgLine
}

/** What became of a showing of a saved line-up. */
internal sealed interface EpgFate {
    data object Same : EpgFate
    /** Surely the same programme, at another time. */
    data class Moved(val to: Airing) : EpgFate
    /** Something with its name is near; only the viewer can say. */
    data class Unsure(val near: List<Airing>) : EpgFate
    data object Gone : EpgFate
}

internal class EpgChange(
    val slot: EpgSlot, val fate: EpgFate,
    /** The slot after it that it now runs into, and by how many minutes. */
    val into: EpgSlot? = null, val overlap: Int = 0,
    /** The wait before it, when that is longer now than was wanted. */
    val wait: Int = 0,
    /** On again after this evening. */
    val later: Airing? = null,
)

internal enum class EpgSaved(val label: String) { Added("reminder added"), There("had a reminder already"), Begun("has begun"), Gone("is not in the guide any more") }

/** fork:smart-guide - an evening of whole programmes, one after another, and what happens to it when the guide changes. Nothing is recorded, tuned or switched. Pure; tested in EpgPlannerTest. */
internal object EpgPlanner {
    const val MOST = 6
    const val SHORTEST = 20

    /** A way to get to a programme. Compared by minutes seen, then by how well they suit, then by less waiting between them. */
    private class Path(val at: Airing, val back: Path?, val minutes: Int, val worth: Int, val idle: Long) {
        val first: Airing get() { var p = this; while (true) p = p.back ?: return p.at }
        fun all(): List<Airing> = generateSequence(this) { it.back }.map { it.at }.toList().asReversed()
    }

    private fun better(a: Path, b: Path?): Boolean {
        if (b == null) return true
        if (a.minutes != b.minutes) return a.minutes > b.minutes
        if (a.worth != b.worth) return a.worth > b.worth
        if (a.idle != b.idle) return a.idle < b.idle
        val x = a.all()
        val y = b.all()
        if (x.first().startMs != y.first().startMs) return x.first().startMs < y.first().startMs
        return x.joinToString("|") { it.key } < y.joinToString("|") { it.key }
    }

    /**
     * The fullest evening of six programmes at the most, each whole. For each end time and each count only the best way there is kept, so a
     * guide of thousands of channels is one walk through it.
     */
    fun line(all: List<Airing>, form: EpgForm, ask: EpgAsk): EpgLine {
        val from = maxOf(form.fromMs ?: ask.now, ask.now)
        val until = form.untilMs
        val pins = form.pins.sortedBy { it.startMs }
        for (p in pins) when {
            p.startMs < from -> return EpgLine.Pinned(p, if (p.startMs <= ask.now) "It has begun already." else "It begins before your evening does.")
            p.endMs > until -> return EpgLine.Pinned(p, "It ends after your evening does.")
        }
        pins.zipWithNext().firstOrNull { (a, b) -> b.startMs < a.endMs }?.let { (_, b) -> return EpgLine.Pinned(b, "It is on at the same time as another one you chose.") }
        fun clear(a: Airing) = pins.all { p -> a.key == p.key || a.endMs <= p.startMs || a.startMs >= p.endMs }
        val open = (EpgRules.once(all.filter { a ->
            a.minutes >= SHORTEST && a.startMs >= from && a.endMs <= until && (form.scope != EpgScope.Only || a.favourite) && clear(a) && pins.none { it.key == a.key }
        }) + pins).sortedWith(compareBy({ it.startMs }, { it.key }))
        if (open.isEmpty()) return EpgLine.Nothing
        val gap = form.gap * MIN

        // By end time, for each count, the best way there.
        val ends = TreeMap<Long, Array<Path?>>()
        for (a in open) {
            val worth = EpgRules.score(a, ask)
            val fresh = arrayOfNulls<Path>(MOST)
            // Nothing the viewer chose may be passed by.
            if (pins.none { it.endMs <= a.startMs }) fresh[0] = Path(a, null, a.minutes, worth, 0L)
            for ((end, ways) in ends.subMap(a.startMs - gap, true, a.startMs, true)) {
                if (pins.any { it.startMs >= end && it.endMs <= a.startMs }) continue
                for (n in 0 until MOST - 1) {
                    val way = ways[n] ?: continue
                    val next = Path(a, way, way.minutes + a.minutes, way.worth + worth, way.idle + a.startMs - end)
                    if (better(next, fresh[n + 1])) fresh[n + 1] = next
                }
            }
            val kept = ends.getOrPut(a.endMs) { arrayOfNulls(MOST) }
            for (n in 0 until MOST) fresh[n]?.let { if (better(it, kept[n])) kept[n] = it }
        }
        var best: Path? = null
        for ((end, ways) in ends) {
            if (pins.any { it.startMs >= end }) continue
            for (way in ways) if (way != null && better(way, best)) best = way
        }
        val slots = best?.all() ?: return if (pins.isEmpty()) EpgLine.Nothing else EpgLine.Pinned(pins.last(), "Nothing joins it to the others within ${form.gap} minutes.")
        return ready(slots, from, until)
    }

    fun ready(slots: List<Airing>, from: Long, until: Long): EpgLine.Ready =
        EpgLine.Ready(slots, ((slots.first().startMs - from) / MIN).toInt().coerceAtLeast(0), ((until - slots.last().endMs) / MIN).toInt())

    /** What else could stand in the place of [slots]' [at], with the others as they are. */
    fun swaps(all: List<Airing>, slots: List<Airing>, at: Int, form: EpgForm, ask: EpgAsk): List<Airing> {
        val was = slots.getOrNull(at) ?: return emptyList()
        val gap = form.gap * MIN
        val before = slots.getOrNull(at - 1)
        val after = slots.getOrNull(at + 1)
        val from = maxOf(before?.endMs ?: maxOf(form.fromMs ?: ask.now, ask.now), ask.now)
        val until = after?.startMs ?: form.untilMs
        return EpgRules.once(all.filter { a ->
            a.key != was.key && a.minutes >= SHORTEST && a.startMs >= from && a.endMs <= until && (form.scope != EpgScope.Only || a.favourite) &&
                (before == null || a.startMs - before.endMs <= gap) && (after == null || after.startMs - a.endMs <= gap)
        }).sortedWith(compareByDescending<Airing> { EpgRules.score(it, ask) }.thenByDescending { it.minutes }.thenBy { it.startMs }.thenBy { it.key }).take(40)
    }

    // ---- Kept, and looked at again. ----

    fun slot(a: Airing, ours: Boolean = false) = EpgSlot(a.channelKey, a.channel, a.title, a.startMs, a.endMs, a.contentId, a.episode, ours)

    private fun same(s: EpgSlot, a: Airing) = a.channelKey == s.channelKey && a.startMs == s.startMs && a.endMs == s.endMs && a.name == EpgRules.name(s.title)

    fun fate(s: EpgSlot, all: List<Airing>): EpgFate {
        if (all.any { same(s, it) }) return EpgFate.Same
        val near = all.filter { it.channelKey == s.channelKey && kotlin.math.abs(it.startMs - s.startMs) <= NEAR }
        val sure = if (s.contentId == null) emptyList() else near.filter { it.contentId == s.contentId }
        if (sure.size == 1) return EpgFate.Moved(sure.single())
        // A name alone does not say that it is the same one.
        val named = near.filter { it.name == EpgRules.name(s.title) }
        return if (named.isEmpty()) EpgFate.Gone else EpgFate.Unsure(named.sortedBy { it.startMs })
    }

    private const val NEAR = 3 * 60 * MIN

    /** The first showing still to come that is not as it was saved, or null. What has begun is left alone; a guide without the channel says nothing. */
    fun change(plan: EpgPlan, all: List<Airing>, now: Long): EpgChange? {
        plan.slots.forEachIndexed { i, s ->
            if (s.startMs <= now || all.none { it.channelKey == s.channelKey }) return@forEachIndexed
            val fate = fate(s, all)
            if (fate == EpgFate.Same) return@forEachIndexed
            val to = (fate as? EpgFate.Moved)?.to
            val next = plan.slots.getOrNull(i + 1)
            val before = plan.slots.getOrNull(i - 1)
            val overlap = if (to == null || next == null) 0 else ((to.endMs - next.startMs) / MIN).toInt().coerceAtLeast(0)
            val wait = if (to == null || before == null) 0 else ((to.startMs - before.endMs) / MIN).toInt()
            return EpgChange(
                s, fate, next.takeIf { overlap > 0 }, overlap, if (wait > plan.gap) wait else 0,
                s.contentId?.let { id -> all.filter { it.contentId == id && it.startMs > maxOf(plan.untilMs, now) }.minByOrNull { it.startMs } },
            )
        }
        return null
    }

    /** The line-up with the moved one in it, and without what it runs into; or without it. Both are only to be looked at. */
    fun repaired(plan: EpgPlan, change: EpgChange, keepMoved: Boolean, all: List<Airing>): List<Airing> {
        val to = (change.fate as? EpgFate.Moved)?.to
        return plan.slots.mapNotNull { s ->
            when {
                s.key == change.slot.key -> to.takeIf { keepMoved }
                keepMoved && to != null && s.startMs < to.endMs && s.endMs > to.startMs -> null
                else -> all.firstOrNull { same(s, it) } ?: Airing(s.title, s.channelKey, s.channel, s.startMs, s.endMs, contentId = s.contentId, episode = s.episode)
            }
        }.sortedBy { it.startMs }
    }

    /**
     * What saving [slots] does: which reminders to add (each only an alert) and which of the line-up's own to take away. A reminder that is there
     * already stays exactly as it is, whoever made it.
     */
    class Saving(val plan: EpgPlan, val add: List<IptvReminder>, val remove: List<String>, val said: List<Pair<Airing, EpgSaved>>)

    fun save(slots: List<Airing>, old: EpgPlan?, all: List<Airing>, reminders: List<IptvReminder>, playlistId: String, untilMs: Long, gap: Int, now: Long): Saving {
        val here = reminders.filter { it.playlistId == playlistId }
        val add = ArrayList<IptvReminder>()
        val said = slots.map { a ->
            val known = all.any { it.key == a.key && it.endMs == a.endMs && it.name == a.name }
            val keys = a.programme?.channel?.sources?.mapTo(HashSet()) { it.key } ?: setOf(a.channelKey)
            a to when {
                a.startMs <= now -> EpgSaved.Begun
                here.any { it.startMs == a.startMs && it.channelKey in keys } -> EpgSaved.There
                !known -> EpgSaved.Gone
                else -> EpgSaved.Added.also { add += IptvReminder(playlistId, a.channelKey, a.channel, a.title, a.startMs, a.endMs, autoSwitch = false) }
            }
        }
        val were = old?.slots.orEmpty().filter { it.ours }
        val kept = said.filter { it.second != EpgSaved.Gone }.map { (a, how) -> slot(a, ours = how == EpgSaved.Added || were.any { it.key == a.key }) }
        val stay = kept.mapTo(HashSet()) { it.key }
        return Saving(EpgPlan(now, untilMs, gap, kept), add, were.filter { it.key !in stay }.mapNotNull { own(it, here) }, said)
    }

    /** Taking the line-up away takes its own reminders with it, and no other. */
    fun drop(plan: EpgPlan, reminders: List<IptvReminder>, playlistId: String): List<String> =
        plan.slots.filter { it.ours }.mapNotNull { own(it, reminders.filter { r -> r.playlistId == playlistId }) }

    /** Its reminder's id, unless somebody has made something else of it since. */
    private fun own(s: EpgSlot, here: List<IptvReminder>): String? =
        here.firstOrNull { it.channelKey == s.channelKey && it.startMs == s.startMs && !it.autoSwitch && it.title == s.title }?.id
}
