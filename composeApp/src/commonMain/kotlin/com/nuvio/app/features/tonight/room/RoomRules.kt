// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight.room

import com.nuvio.app.features.tonight.TonightKind
import com.nuvio.app.features.tonight.TonightOrigin
import com.nuvio.app.features.tonight.TonightTaste
import com.nuvio.app.features.tonight.TonightTitle
import com.nuvio.app.features.tonight.genreKey
import com.nuvio.app.features.tonight.isCosy
import com.nuvio.app.features.tonight.isEdgy
import com.nuvio.app.features.tonight.minutesTonight
import com.nuvio.app.features.tonight.tonightDraw
import com.nuvio.app.features.tonight.tonightLightness
import com.nuvio.app.features.tonight.tonightNovelty
import com.nuvio.app.features.tonight.tonightOnce
import kotlin.math.abs
import kotlin.random.Random

/** Everything a choice is made from. */
internal data class RoomWish(
    val pool: List<TonightTitle>,
    /** Whole minutes there are; null: the viewer took the finish time away. */
    val minutes: Int?,
    val choices: RoomChoices = RoomChoices(),
    val rejected: Set<String> = emptySet(),
    val taste: TonightTaste = TonightTaste.Empty,
    /** Titles that Byte suggested and that are in the pool. */
    val byte: Set<String> = emptySet(),
    /** The approved preference: films shorter than this on a work night. */
    val shortFilms: Int? = null,
    val shorterThan: Int? = null,
    val lighter: Boolean = false,
    val newer: Boolean = false,
    val notLike: Set<String> = emptySet(),
)

/** fork:read-the-room - which titles qualify, and which of them are shown. Pure; tested in RoomRulesTest. */
internal object RoomRules {
    private const val UNKNOWN = 0.5f

    /**
     * The pool as somebody who shared no history may see it: nothing in it says what was watched or started, and a title that is only
     * there because of that is left out.
     */
    fun neutral(pool: List<TonightTitle>, history: Boolean): List<TonightTitle> = if (history) pool else pool.mapNotNull { t ->
        val origins = t.origins - TonightOrigin.ContinueWatching - TonightOrigin.Recommended
        if (origins.isEmpty()) null
        else t.copy(origins = origins, started = false, watched = false, nextEpisodeLabel = null, resumeMinutesLeft = null, recommendedBy = null)
    }

    /** Whole titles that end in time. An unknown length only counts where there is no finish time. */
    fun eligible(wish: RoomWish): List<TonightTitle> = tonightOnce(wish.pool.distinctBy { it.key })
        .distinctBy { "${it.kind}|${it.name.trim().lowercase()}|${it.year}" }
        .filter { t ->
            val m = t.minutesTonight()?.takeIf { it > 0 }
            t.key !in wish.rejected &&
                (wish.minutes == null || m != null && m <= wish.minutes) &&
                (wish.shorterThan == null || m != null && m < wish.shorterThan)
        }
        .sortedBy { it.key }

    private fun light(t: TonightTitle): Float = (tonightLightness(t) + 1f) / 2f
    private fun novel(t: TonightTitle): Float = (tonightNovelty(t) + 1f) / 2f
    private fun TonightTitle.has(vararg names: String): Boolean = genres.any { it.genreKey() in names }

    /** How well a title suits what was said, 0..1; [UNKNOWN] when nothing was. */
    fun intent(t: TonightTitle, choices: RoomChoices): Float {
        val minutes = t.minutesTonight()
        val said = listOfNotNull(
            when (choices.intent) {
                RoomIntent.Easy -> light(t) * 0.7f + if (t.isCosy()) 0.3f else 0f
                RoomIntent.Gentle -> light(t) * 0.5f + (if (t.isCosy()) 0.25f else 0f) + if (t.isEdgy()) 0f else 0.25f
                RoomIntent.Focus -> (1f - light(t)) * 0.6f + if (t.kind == TonightKind.Film && (minutes ?: 0) >= 90) 0.4f else 0.1f
                RoomIntent.Quick -> minutes?.let { 1f - it / 120f } ?: 0f
                RoomIntent.Curious -> if (t.has("documentary", "history")) 1f else novel(t) * 0.7f
                // Nothing in the catalogue says that a title may run in the background, so only music is known to.
                RoomIntent.Background -> if (t.has("music", "musical")) 1f else UNKNOWN
                RoomIntent.DateNight -> if (t.has("romance", "comedy")) 0.9f else if (t.has("horror", "war")) 0.2f else UNKNOWN
                RoomIntent.Surprise -> novel(t)
                null -> null
            },
            when (choices.energy) {
                RoomEnergy.Low -> light(t)
                RoomEnergy.Plenty -> 1f - light(t) * 0.6f
                RoomEnergy.Some -> UNKNOWN
                null -> null
            },
            when (choices.mood) {
                RoomMood.Quiet -> if (t.isEdgy()) 0.2f else 0.8f
                RoomMood.Lively -> if (t.has("action", "adventure", "action & adventure", "comedy", "music")) 0.9f else 0.4f
                RoomMood.Okay -> UNKNOWN
                null -> null
            },
        )
        return if (said.isEmpty()) UNKNOWN else said.average().toFloat().coerceIn(0f, 1f)
    }

    private fun suits(t: TonightTitle, slot: RoomSlot?, taste: Float): Float = when (slot) {
        RoomSlot.SwitchOff -> light(t) * 0.6f + (1f - novel(t)) * 0.4f
        RoomSlot.Absorbed -> taste * 0.6f + (1f - light(t)) * 0.4f
        RoomSlot.Discover -> novel(t) * 0.6f + taste * 0.4f
        null -> UNKNOWN
    }

    /** 40% taste, 25% what was said, 20% the place it would fill, 10% how well it fills the time, 5% its rating. */
    fun score(t: TonightTitle, slot: RoomSlot?, wish: RoomWish): Float {
        val taste = wish.taste.score(t)
        val minutes = t.minutesTonight()
        val time = if (minutes == null || wish.minutes == null || wish.minutes <= 0) UNKNOWN else (minutes / wish.minutes.toFloat()).coerceAtMost(1f)
        val quality = t.rating?.takeIf { it in 0.0..10.0 }?.let { (it / 10.0).toFloat() } ?: UNKNOWN
        var score = taste * 0.4f + intent(t, wish.choices) * 0.25f + suits(t, slot, taste) * 0.2f + time * 0.1f + quality * 0.05f
        if (wish.lighter) score += light(t) * 0.4f
        if (wish.newer) score += novel(t) * 0.4f
        if (wish.notLike.isNotEmpty() && t.genres.none { it.genreKey() in wish.notLike }) score += 0.4f
        if (t.key in wish.byte) score += 0.1f
        if (wish.shortFilms != null && t.kind == TonightKind.Film && minutes != null && minutes < wish.shortFilms) score += 0.1f
        return score
    }

    /** Three at the most, in the order of the slots. What is in [keep] stays as it is. The same wish and seed give the same three. */
    fun deal(wish: RoomWish, seed: String, pickFrom: Int, keep: List<RoomPick> = emptyList(), slots: List<RoomSlot> = RoomSlot.entries): List<RoomPick> {
        val random = Random(seed.hashCode().toLong())
        val taken = keep.mapTo(HashSet()) { it.title.key }
        val names = keep.mapTo(HashSet()) { it.title.name.trim().lowercase() }
        val genres = keep.mapNotNullTo(HashSet()) { it.title.genres.firstOrNull()?.genreKey() }
        val all = eligible(wish)
        val fresh = slots.filter { s -> keep.none { it.slot == s } }.mapNotNull { slot ->
            val open = all.filter { it.key !in taken && it.name.trim().lowercase() !in names }
            tonightDraw(open, genres, random, pickFrom.coerceAtLeast(1)) { score(it, slot, wish) }?.let { t ->
                taken += t.key
                names += t.name.trim().lowercase()
                t.genres.firstOrNull()?.let { genres += it.genreKey() }
                RoomPick(slot, t)
            }
        }
        return (keep + fresh).sortedBy { it.slot.ordinal }
    }

    /** The best of all, the title's own key deciding between equals. */
    fun one(wish: RoomWish): TonightTitle? = eligible(wish).maxWithOrNull(compareBy<TonightTitle> { score(it, null, wish) }.thenByDescending { it.key })

    /** The wish for what comes in place of [of], turned down for [reason]; null: without saying why. */
    fun after(wish: RoomWish, of: TonightTitle, reason: RoomReason?): RoomWish {
        val next = wish.copy(rejected = wish.rejected + of.key)
        return when (reason) {
            RoomReason.TooLong -> of.minutesTonight()?.let { next.copy(shorterThan = it) } ?: next
            RoomReason.TooSerious -> next.copy(lighter = true)
            RoomReason.TooFamiliar -> next.copy(newer = true)
            RoomReason.Different -> next.copy(notLike = of.genres.mapTo(HashSet()) { it.genreKey() })
            RoomReason.AlreadySeen, RoomReason.DontFancy, RoomReason.DifferentMood, null -> next
        }
    }

    // ---- Two people. ----

    /** What one person would make of a title; null: they do not want this kind at all. */
    fun fits(t: TonightTitle, person: RoomPerson): Float? {
        val genres = t.genres.map { it.genreKey() }
        if (person.avoid != null && person.avoid.genreKey() in genres) return null
        if (!person.valid) return UNKNOWN
        val hits = person.likes.count { it.genreKey() in genres }
        return if (hits == 0) 0.2f else 0.6f + 0.4f * hits / person.likes.size
    }

    /** Only what both could watch; the rules of the evening come before any score. */
    fun shared(wish: RoomWish, a: RoomPerson, b: RoomPerson): List<RoomShared<TonightTitle>> = eligible(wish).mapNotNull { t ->
        val x = fits(t, a) ?: return@mapNotNull null
        val y = fits(t, b) ?: return@mapNotNull null
        RoomShared(t, t.key, x, y, novel(t))
    }

    /** Each person on a scale of their own, so that one who likes everything does not outvote the other. */
    fun <T> levelled(all: List<RoomShared<T>>): List<RoomShared<T>> {
        val a = all.maxOfOrNull { it.a }?.takeIf { it > 0f } ?: 1f
        val b = all.maxOfOrNull { it.b }?.takeIf { it > 0f } ?: 1f
        return all.map { it.copy(a = it.a / a, b = it.b / b) }
    }

    fun <T> joint(all: List<RoomShared<T>>): List<Pair<RoomWay, RoomShared<T>>> {
        val left = levelled(all).sortedBy { it.key }.toMutableList()
        return RoomWay.entries.mapNotNull { way ->
            left.maxByOrNull { s ->
                when (way) {
                    RoomWay.Both -> minOf(s.a, s.b)
                    RoomWay.Halfway -> (s.a + s.b) / 2f - 0.25f * abs(s.a - s.b)
                    RoomWay.Chance -> s.novelty + minOf(s.a, s.b) * 0.1f
                }
            }?.let { left -= it; way to it }
        }
    }

    /** The kinds to choose from: those there are most of. */
    fun genres(pool: List<TonightTitle>): List<String> = pool.flatMap { t -> t.genres.map { it.trim() }.filter { it.isNotEmpty() } }
        .groupBy { it.genreKey() }.values.sortedWith(compareByDescending<List<String>> { it.size }.thenBy { it.first() }).take(16).map { it.first() }.sorted()
}
