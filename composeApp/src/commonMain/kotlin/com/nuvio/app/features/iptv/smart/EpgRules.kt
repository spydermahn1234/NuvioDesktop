// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Why a programme is here. Only the first that is true is said. */
internal enum class EpgWhy { Watchlist, Followed, Interest, Favourite, Usual, Soon, Nothing }

/** What the choice is made from besides the programmes. [until]: the end of the evening. */
internal class EpgAsk(val now: Long, val until: Long, val prefs: EpgPrefs, val watchlist: Set<String> = emptySet())

/** One day of the week ahead. [best] is null where the guide has nothing for that day. */
internal class EpgDay(val date: LocalDate, val best: Airing?, val all: List<Airing>)

/** fork:smart-guide - what is shown on each page and why. Pure; tested in EpgRulesTest. */
internal object EpgRules {
    private const val LEFT = 25
    private const val SOON = 30 * MIN
    const val AHEAD = 60 * MIN
    /** One that has just begun keeps its place under Starting soon. */
    private const val BEGUN = 10 * MIN

    private fun mine(a: Airing, ask: EpgAsk): Boolean = ask.prefs.scope != EpgScope.Only || a.favourite

    fun listed(a: Airing, ask: EpgAsk): Boolean = a.contentId != null && a.contentId in ask.watchlist

    /** 50 on the watchlist, 40 followed, 25 an interest, 15 a favourite, 10 a usual channel, 5 when it starts soon: each once. */
    fun score(a: Airing, ask: EpgAsk): Int {
        var s = 0
        if (listed(a, ask)) s += 50
        if (a.followed) s += 40
        if (a.topics.any { it in ask.prefs.interests }) s += 25
        if (a.favourite && ask.prefs.scope == EpgScope.First) s += 15
        if (a.usual) s += 10
        if (a.startMs > ask.now && a.startMs - ask.now <= SOON) s += 5
        return s
    }

    fun why(a: Airing, ask: EpgAsk): EpgWhy = when {
        listed(a, ask) -> EpgWhy.Watchlist
        a.followed -> EpgWhy.Followed
        a.topics.any { it in ask.prefs.interests } -> EpgWhy.Interest
        a.favourite -> EpgWhy.Favourite
        a.usual -> EpgWhy.Usual
        a.startMs > ask.now && a.startMs - ask.now <= SOON -> EpgWhy.Soon
        else -> EpgWhy.Nothing
    }

    /** One true reason, in words. */
    fun reason(a: Airing, ask: EpgAsk): String = when (why(a, ask)) {
        EpgWhy.Watchlist -> "On your watchlist"
        EpgWhy.Followed -> if (a.kind == EpgKind.Sport) "A team you follow" else "You follow it"
        EpgWhy.Interest -> "From your interest in ${EpgTopic.label(a.topics.filter { it in ask.prefs.interests }.sorted().first()).lowercase()}"
        EpgWhy.Favourite -> "On one of your favourite channels"
        EpgWhy.Usual -> "On a channel you often watch"
        EpgWhy.Soon -> "Starts soon"
        EpgWhy.Nothing -> ""
    }

    val best = compareBy<Airing> { it.startMs }.thenBy { it.key }
    private fun ranked(ask: EpgAsk) = compareByDescending<Airing> { score(it, ask) }.then(best)

    /** The same programme at the same time on several channels is one line, on the channel that is the viewer's own if there is one. */
    fun once(all: List<Airing>): List<Airing> = all.groupBy { Triple(it.name, it.startMs, it.endMs) }.values
        .map { same -> same.minWith(compareBy<Airing> { !it.favourite }.thenBy { !it.usual }.thenBy { it.key }) }

    fun name(title: String): String = title.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()

    /** On with 25 minutes to go, or still to begin this evening. */
    private fun offered(a: Airing, ask: EpgAsk): Boolean =
        mine(a, ask) && if (a.startMs <= ask.now) a.endMs - ask.now >= LEFT * MIN else a.startMs < ask.until

    /** Three, in the order they are on. The second is false when nothing is known of the viewer: then they are only what starts first. */
    fun forYou(all: List<Airing>, ask: EpgAsk, most: Int = 3): Pair<List<Airing>, Boolean> {
        val open = once(all.filter { offered(it, ask) })
        val known = open.filter { why(it, ask) < EpgWhy.Soon }
        if (known.isEmpty()) return open.filter { it.startMs > ask.now }.sortedWith(best).distinctBy { it.name }.take(most) to false
        return known.sortedWith(ranked(ask)).distinctBy { it.name }.take(most).sortedWith(best) to true
    }

    /** The next hour, the first to begin first. Where every channel counts, the viewer's own and what suits them come before the rest is cut off. */
    fun soon(all: List<Airing>, ask: EpgAsk, most: Int = 40): List<Airing> =
        once(all.filter { mine(it, ask) && it.startMs > ask.now - BEGUN && it.startMs <= ask.now + AHEAD && it.endMs > ask.now })
            .sortedWith(compareBy<Airing> { why(it, ask) >= EpgWhy.Soon }.then(best)).take(most).sortedWith(best)

    /** After the evening's end, until five in the morning. */
    fun later(all: List<Airing>, ask: EpgAsk, most: Int = 40): List<Airing> =
        once(all.filter { mine(it, ask) && it.startMs >= ask.until && it.startMs < ask.until + 6 * 60 * MIN && it.minutes >= LEFT }).sortedWith(ranked(ask)).take(most).sortedWith(best)

    /** On channels that are no favourites, best first. */
    fun beyond(all: List<Airing>, ask: EpgAsk, like: (Airing) -> Boolean, most: Int = 40): List<Airing> =
        once(all.filter { !it.favourite && like(it) && (it.startMs > ask.now || it.endMs - ask.now >= LEFT * MIN) && it.startMs < ask.until })
            .sortedWith(ranked(ask)).distinctBy { it.name }.take(most)

    /** Every showing still to come of what is on the watchlist, a title's own together. */
    fun watchlist(all: List<Airing>, ask: EpgAsk): List<Airing> {
        val open = all.filter { listed(it, ask) && it.endMs > ask.now }.distinctBy { it.key }.sortedWith(best)
        val first = open.groupBy { it.contentId }.mapValues { it.value.first().startMs }
        return open.sortedWith(compareBy<Airing> { first[it.contentId] }.thenBy { it.contentId }.then(best))
    }

    fun date(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    /** Seven days of the calendar from today, as far as the guide goes. A day it knows nothing of is there, and says so. */
    fun week(all: List<Airing>, ask: EpgAsk, zone: ZoneId, like: (Airing) -> Boolean = { true }): List<EpgDay> {
        val today = date(ask.now, zone)
        val open = once(all.filter { mine(it, ask) && it.endMs > ask.now && like(it) }).groupBy { date(maxOf(it.startMs, ask.now), zone) }
        val last = open.keys.maxOrNull() ?: return emptyList()
        return (0L..6L).map { today.plusDays(it) }.filter { it <= last }.map { day ->
            val list = open[day].orEmpty().sortedWith(best)
            // The evening speaks for the day, unless only its daytime has something for the viewer.
            val evening = list.filter { Instant.ofEpochMilli(it.startMs).atZone(zone).hour >= 17 }
            val pick = listOf(evening.filter { why(it, ask) < EpgWhy.Soon }, list.filter { why(it, ask) < EpgWhy.Soon }, evening, list).firstOrNull { it.isNotEmpty() }
            EpgDay(day, pick?.minWithOrNull(ranked(ask)), list)
        }
    }

    /** What is over, and can still be seen: as a recording, or because it is certainly on again. */
    fun missed(past: List<Airing>, all: List<Airing>, ask: EpgAsk, most: Int = 40): List<Airing> {
        // Looked up, not looked for: a day of a large list is tens of thousands of programmes.
        val last = HashMap<String, Long>()
        for (a in all) a.contentId?.let { last.merge(it, a.startMs, ::maxOf) }
        return once(past.filter { a -> a.endMs <= ask.now && a.minutes >= 10 && mine(a, ask) && (a.replay || a.contentId?.let { last[it] }?.let { it > ask.now } == true) })
            .sortedWith(compareByDescending<Airing> { score(it, ask) }.thenByDescending { it.startMs }.thenBy { it.key })
            .distinctBy { it.contentId ?: it.name }.take(most)
    }

    /** The next showing of the very same thing, or null. */
    fun again(a: Airing, all: List<Airing>, now: Long): Airing? =
        a.contentId?.let { id -> all.filter { it.contentId == id && it.startMs > now && it.key != a.key }.minWithOrNull(best) }

    /** Certainly shown before: the same thing is earlier in the guide. */
    fun repeat(a: Airing, all: List<Airing>): Boolean = a.contentId != null && all.any { it.contentId == a.contentId && it.startMs < a.startMs }

    /** Other showings of a programme by its name; they may be the same episode, so nothing is claimed of them. */
    fun others(a: Airing, all: List<Airing>, now: Long): List<Airing> =
        once(all.filter { it.key != a.key && it.endMs > now && it.name == a.name }).sortedWith(best).take(40)

    private val highlights = Regex("""\b(highlights|classic|replay|rewind|best of|match of the day)\b""", RegexOption.IGNORE_CASE)
    private val otherSide = Regex("""\b(women|women's|ladies|wsl|u-?\d{2}s?|under[- ]?\d{2}s?|youth|academy|legends|reserves)\b""", RegexOption.IGNORE_CASE)

    fun isHighlights(title: String): Boolean = highlights.containsMatchIn(title)

    /** "Man Utd Women", "United U21": another side of the club than the match is of, unless the match says so itself. */
    fun otherTeam(title: String, match: String): Boolean = otherSide.containsMatchIn(title) && !otherSide.containsMatchIn(match)

    private val result = Regex("""\b\d{1,2}\s?[-–]\s?\d{1,2}\b""")

    /** A result in a title becomes "v"; words with a result in them are not shown. Only for sport: "9-1-1" is a series. */
    fun title(a: Airing, hide: Boolean): String = if (hide && a.kind == EpgKind.Sport) result.replace(a.title, "v") else a.title
    fun desc(a: Airing, hide: Boolean): String = a.desc.orEmpty().let { if (hide && a.kind == EpgKind.Sport && (result.containsMatchIn(it) || isHighlights(a.title))) "" else it }

    /** What makes two showings one thing: a film's name and year, or a series' name and episode. */
    fun contentId(title: String, film: Boolean, year: Int?, episode: String?): String? = when {
        name(title).isEmpty() -> null
        film -> year?.let { "film|${name(title)}|$it" }
        episode != null && Regex("""(?i)s\d+ ?e\d+""").containsMatchIn(episode) -> "episode|${name(title)}|${episode.uppercase().replace(" ", "")}"
        else -> null
    }
}
